package com.panclick.ventas.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.EntityNotFoundException;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.catalogo.service.ActorCatalogo;
import com.panclick.configuracion.service.ReglasConfiguracion;

import com.panclick.pedidos.model.Pedido;
import com.panclick.pedidos.model.EstadoPedido;
import com.panclick.pedidos.model.ModalidadEntrega;
import com.panclick.pedidos.repository.PedidoRepository;

import com.panclick.usuarios.model.Usuario;

import com.panclick.ventas.dto.DatosPago;
import com.panclick.ventas.model.*;
import com.panclick.ventas.repository.*;

// Gestiona el registro, confirmación y consulta
// de los pagos asociados con pedidos de Panclick.
@Service
@Transactional(
    readOnly = true,
    isolation = Isolation.READ_COMMITTED
)
public class PagoPedidoService {

    // DEPENDENCIAS

    private final ActorCatalogo actores;
    private final PedidoRepository pedidos;
    private final PagoRepository pagos;
    private final MetodoPagoRepository metodos;
    private final HistorialEstadoPagoRepository historiales;
    private final SaldoPedidoService saldos;
    private final DevolucionPedidoService devoluciones;
    private final EntityManager entidades;
    private final Clock reloj;

    private static final ZoneId ZONA =
        ZoneId.of("America/Bogota");

    // CONSTRUCTOR

    // Inyecta los componentes necesarios para gestionar
    // los registros financieros y su trazabilidad.
    public PagoPedidoService(
            ActorCatalogo actores,
            PedidoRepository pedidos,
            PagoRepository pagos,
            MetodoPagoRepository metodos,
            HistorialEstadoPagoRepository historiales,
            SaldoPedidoService saldos,
            DevolucionPedidoService devoluciones,
            EntityManager entidades,
            Clock reloj) {

        this.actores = actores;
        this.pedidos = pedidos;
        this.pagos = pagos;
        this.metodos = metodos;
        this.historiales = historiales;
        this.saldos = saldos;
        this.devoluciones = devoluciones;
        this.entidades = entidades;
        this.reloj = reloj;
    }

    // REGISTRO DE PAGOS

    // Registra un pago pendiente de confirmación.
    // El registro no incrementa el dinero confirmado.
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR')")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DatosPago.Resultado registrar(
            Long idPedido,
            DatosPago.Registro datos) {

        if (datos == null) {
            throw new IllegalArgumentException(
                "Los datos del pago son obligatorios"
            );
        }

        Usuario responsable =
            actores.participantePedidos(true);

        Pedido pedido = bloquearPedido(idPedido);

        verificarAcceso(responsable, pedido);
        verificarPedidoOperable(pedido);

        Long idMetodo = ReglasConfiguracion.identificador(
            datos.idMetodoPago(),
            "Método de pago"
        );

        // Bloquea el método mientras se comprueba
        // su disponibilidad y se conservan sus datos.
        MetodoPago metodo = entidades.find(
            MetodoPago.class,
            idMetodo,
            LockModeType.PESSIMISTIC_READ
        );

        if (metodo == null) {
            throw new EntityNotFoundException(
                "Método de pago no encontrado"
            );
        }

        verificarMetodo(metodo, pedido.getModalidadEntrega());

        BigDecimal valor = ReglasConfiguracion.importe(
            datos.valorPago(),
            false,
            "Valor del pago"
        );

        // P-10 conserva el importe comunicado. Solo la confirmación acredita dinero.
        Pago pago = new Pago();

        pago.setPedido(pedido);
        pago.setMetodoPago(metodo);
        pago.setUsuarioQueRegistra(responsable);

        // Conserva los datos históricos del método.
        pago.setNombreMetodoPago(metodo.getNombre());
        pago.setTipoMetodoPago(metodo.getTipoMetodo());

        pago.setValorPago(valor);

        pago.setEstadoActual(
            EstadoRegistroPago.PENDIENTE_CONFIRMACION
        );

        pago.setObservaciones(
            ReglasConfiguracion.textoOpcional(
                datos.observaciones(),
                1000,
                "Observaciones"
            )
        );

        // Valida los datos económicos proporcionados,
        // sin considerar todavía el dinero confirmado.
        aplicarDatosPago(
            pago,
            datos.valorEfectivoEntregado(),
            datos.valorCambioEntregado(),
            datos.referenciaTransaccion(),
            datos.fechaRecepcionPago(),
            false
        );

        pago = pagos.saveAndFlush(pago);

        entidades.refresh(pago);

        registrarHistorial(
            pago,
            responsable,
            null,
            EstadoRegistroPago.PENDIENTE_CONFIRMACION,
            TipoCambioEstadoPago.REGISTRO_INICIAL
        );

        return new DatosPago.Resultado(
            convertir(pago),
            saldos.actualizarEstado(pedido)
        );
    }

    // CONFIRMACIÓN DE PAGOS

    // Confirma que el negocio recibió efectivamente
    // el dinero asociado con un registro pendiente.
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR')")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DatosPago.Resultado confirmar(
            Long idPedido,
            Long idPago,
            DatosPago.Confirmacion datos) {

        return confirmarInternamente(idPedido, idPago, datos, null);
    }

    // La excepción administrativa conserva la evidencia privada en el pago original.
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DatosPago.Resultado confirmarSinReferencia(Long idPedido, Long idPago, DatosPago.ConfirmacionSinReferencia datos) {
        if (datos == null) throw new IllegalArgumentException("Falta la confirmación");
        return confirmarInternamente(idPedido, idPago,
            new DatosPago.Confirmacion(datos.confirmaRecepcion(), datos.fechaRecepcionPago(), null, null, null), datos);
    }

    private DatosPago.Resultado confirmarInternamente(Long idPedido, Long idPago, DatosPago.Confirmacion datos,
            DatosPago.ConfirmacionSinReferencia excepcion) {
        if (datos == null
                || !Boolean.TRUE.equals(datos.confirmaRecepcion())) {

            throw new IllegalArgumentException(
                "Debe confirmar la recepción efectiva del dinero"
            );
        }

        Usuario responsable =
            actores.participantePedidos(true);

        // Conserva el orden de bloqueo:
        // usuario responsable, pedido y registro de pago.
        Pedido pedido = bloquearPedido(idPedido);

        verificarAcceso(responsable, pedido);
        verificarPedidoOperable(pedido);

        Pago pago = bloquearPago(idPago, pedido);

        if (pago.getEstadoActual()
                != EstadoRegistroPago.PENDIENTE_CONFIRMACION) {

            throw new IllegalStateException(
                "El pago no está pendiente de confirmación"
            );
        }

        BigDecimal saldoPrevio = saldos.calcular(pedido).saldoPendiente();
        if (excepcion != null) {
            if (!"ADMINISTRADOR".equals(responsable.getRol().getNombre())
                    || pago.getTipoMetodoPago() != TipoMetodoPago.ELECTRONICO
                    || pago.getReferenciaTransaccion() != null) {
                throw new IllegalArgumentException("El pago no admite la excepción de referencia");
            }
            pago.setMotivoSinReferencia(ReglasConfiguracion.texto(excepcion.motivoSinReferencia(), 1, 500, "Motivo"));
            pago.setEvidenciaExterna(ReglasConfiguracion.texto(excepcion.evidenciaExterna(), 1, 500, "Evidencia externa"));
            pago.setUsuarioAutorizaSinReferencia(responsable);
        }

        // Conserva los datos registrados anteriormente
        // cuando la confirmación no aporta nuevos valores.
        BigDecimal efectivo =
            datos.valorEfectivoEntregado() != null
                ? datos.valorEfectivoEntregado()
                : pago.getValorEfectivoEntregado();

        BigDecimal cambio =
            datos.valorCambioEntregado() != null
                ? datos.valorCambioEntregado()
                : pago.getValorCambioEntregado();

        String referencia =
            datos.referenciaTransaccion() != null
                ? datos.referenciaTransaccion()
                : pago.getReferenciaTransaccion();

        LocalDateTime recepcion =
            datos.fechaRecepcionPago() != null
                ? datos.fechaRecepcionPago()
                : pago.getFechaRecepcionPago();

        aplicarDatosPago(
            pago,
            efectivo,
            cambio,
            referencia,
            recepcion,
            true
        );

        // Verifica que la referencia electrónica
        // no corresponda a otro pago confirmado.
        if (pago.getTipoMetodoPago() == TipoMetodoPago.ELECTRONICO
                && pago.getReferenciaTransaccion() != null
                && pagos.existsByMetodoPago_IdMetodoPagoAndReferenciaConfirmada(
                    pago.getMetodoPago().getIdMetodoPago(),
                    pago.getReferenciaTransaccion()
                )) {

            throw new IllegalStateException(
                "La referencia electrónica ya fue utilizada"
            );
        }

        pago.setUsuarioQueConfirma(responsable);
        pago.setFechaConfirmacion(ahora());

        pago.setEstadoActual(
            EstadoRegistroPago.CONFIRMADO
        );

        // MySQL también protege las referencias confirmadas
        // mediante su restricción de unicidad.
        pagos.saveAndFlush(pago);

        registrarHistorial(
            pago,
            responsable,
            EstadoRegistroPago.PENDIENTE_CONFIRMACION,
            EstadoRegistroPago.CONFIRMADO,
            TipoCambioEstadoPago.CONFIRMACION
        );

        // Solo el exceso de este ingreso genera una obligación adicional contra este pago.
        BigDecimal exceso = pago.getValorPago().subtract(saldoPrevio);
        if (exceso.signum() > 0) {
            devoluciones.registrar(idPedido, new com.panclick.ventas.dto.DatosDevolucion.Registro(
                idPago, exceso, OrigenDevolucion.EXCEDENTE_PAGO, "Excedente del pago confirmado"));
        }
        DatosPago.Saldo saldoActualizado = saldos.actualizarEstado(pedido);

        entidades.flush();

        return new DatosPago.Resultado(
            convertir(pago),
            saldoActualizado
        );
    }

    // CONSULTA FINANCIERA

    // Permite consultar los pagos y el saldo
    // de un pedido autorizado.
    @PreAuthorize(
        "hasAnyRole('ADMINISTRADOR','VENDEDOR','CLIENTE')"
    )
    public DatosPago.Consulta consultar(Long idPedido) {

        Usuario responsable =
            actores.participantePedidos(false);

        Long id = ReglasConfiguracion.identificador(
            idPedido,
            "Pedido"
        );

        // El bloqueo compartido mantiene una lectura
        // consistente frente a escrituras financieras
        // que utilizan el bloqueo exclusivo del pedido.
        Pedido pedido = entidades.find(
            Pedido.class,
            id,
            LockModeType.PESSIMISTIC_READ
        );

        if (pedido == null) {
            throw new EntityNotFoundException(
                "Pedido no encontrado"
            );
        }

        verificarAcceso(responsable, pedido);

        List<DatosPago.PagoRegistrado> registros =
            pagos.findByPedido_IdPedido(id)
                .stream()
                .sorted(
                    Comparator.comparing(Pago::getIdPago)
                )
                .map(this::convertir)
                .toList();

        return new DatosPago.Consulta(
            registros,
            saldos.calcular(pedido)
        );
    }

    // MÉTODOS DE PAGO DISPONIBLES

    // Consulta los métodos habilitados para
    // la modalidad de entrega seleccionada.
    @PreAuthorize(
        "hasAnyRole('ADMINISTRADOR','VENDEDOR','CLIENTE')"
    )
    public List<DatosPago.MetodoDisponible> consultarMetodos(
            ModalidadEntrega modalidad) {

        actores.participantePedidos(false);

        if (modalidad == null) {
            throw new IllegalArgumentException(
                "La modalidad de entrega es obligatoria"
            );
        }

        List<MetodoPago> disponibles =
            modalidad == ModalidadEntrega.RECOGIDA
                ? metodos.findByEstaActivoTrueAndDisponibleRecogidaTrue()
                : metodos.findByEstaActivoTrueAndDisponibleDomicilioTrue();

        return disponibles.stream()
            .sorted(
                Comparator.comparing(MetodoPago::getIdMetodoPago)
            )
            .map(metodo -> new DatosPago.MetodoDisponible(
                metodo.getIdMetodoPago(),
                metodo.getNombre(),
                metodo.getTipoMetodo(),
                metodo.getNombreTitular(),
                metodo.getIdentificadorReceptor(),
                metodo.getInstruccionesPago()
            ))
            .toList();
    }

    // VALIDACIÓN DE DATOS FINANCIEROS

    // Comprueba los campos específicos de los pagos
    // realizados en efectivo o mediante medios electrónicos.
    private void aplicarDatosPago(
            Pago pago,
            BigDecimal efectivo,
            BigDecimal cambio,
            String referencia,
            LocalDateTime recepcion,
            boolean confirmar) {

        referencia = ReglasConfiguracion.textoOpcional(
            referencia,
            150,
            "Referencia de transacción"
        );

        if (pago.getTipoMetodoPago() == TipoMetodoPago.EFECTIVO) {

            if (referencia != null) {
                throw new IllegalArgumentException(
                    "El efectivo no utiliza referencia electrónica"
                );
            }

            if (confirmar || efectivo != null || cambio != null) {

                efectivo = ReglasConfiguracion.importe(
                    efectivo,
                    false,
                    "Efectivo entregado"
                );

                cambio = ReglasConfiguracion.importe(
                    cambio,
                    true,
                    "Cambio entregado"
                );

                // El dinero recibido menos el cambio
                // debe coincidir exactamente con el abono.
                if (efectivo.subtract(cambio)
                        .compareTo(pago.getValorPago()) != 0) {

                    throw new IllegalArgumentException(
                        "El efectivo y el cambio no coinciden "
                        + "con el valor del pago"
                    );
                }
            }

        } else if (
                pago.getTipoMetodoPago() == TipoMetodoPago.ELECTRONICO) {

            if (efectivo != null || cambio != null) {
                throw new IllegalArgumentException(
                    "Un pago electrónico no admite efectivo ni cambio"
                );
            }

            // La confirmación ordinaria exige referencia.
            if (confirmar && referencia == null && pago.getUsuarioAutorizaSinReferencia() == null) {
                throw new IllegalArgumentException(
                    "La referencia electrónica es obligatoria"
                );
            }

        } else {

            throw new IllegalStateException(
                "Tipo de método de pago no reconocido"
            );
        }

        if (confirmar && recepcion == null) {
            throw new IllegalArgumentException(
                "La fecha de recepción del dinero es obligatoria"
            );
        }

        if (recepcion != null) {

            if (recepcion.isAfter(ahora())
                    || recepcion.getYear() < 1000
                    || recepcion.getNano() != 0) {

                throw new IllegalArgumentException(
                    "La fecha de recepción no es válida"
                );
            }
        }

        pago.setValorEfectivoEntregado(efectivo);
        pago.setValorCambioEntregado(cambio);
        pago.setReferenciaTransaccion(referencia);
        pago.setFechaRecepcionPago(recepcion);
    }

    // BLOQUEOS TRANSACCIONALES

    // Recupera el pedido con bloqueo exclusivo.
    private Pedido bloquearPedido(Long idPedido) {

        Long id = ReglasConfiguracion.identificador(
            idPedido,
            "Pedido"
        );

        return pedidos.buscarPorIdConBloqueo(id)
            .orElseThrow(() -> new EntityNotFoundException(
                "Pedido no encontrado"
            ));
    }

    // Bloquea el registro financiero y verifica
    // que pertenece al pedido solicitado.
    private Pago bloquearPago(Long idPago, Pedido pedido) {

        Long id = ReglasConfiguracion.identificador(
            idPago,
            "Pago"
        );

        Pago pago = entidades.find(
            Pago.class,
            id,
            LockModeType.PESSIMISTIC_WRITE
        );

        if (pago == null
                || pago.getPedido() == null
                || !Objects.equals(
                    pago.getPedido().getIdPedido(),
                    pedido.getIdPedido()
                )) {

            throw new EntityNotFoundException(
                "Pago no encontrado"
            );
        }

        return pago;
    }

    // CONTROL DE ACCESO

    // El administrador puede gestionar todos los pedidos.
    // El vendedor únicamente los que tiene asignados.
    // El cliente solamente puede consultar los propios.
    private void verificarAcceso(
            Usuario responsable,
            Pedido pedido) {

        String rol = responsable.getRol().getNombre();

        Long idUsuario = responsable.getIdUsuario();

        switch (rol) {

            case "ADMINISTRADOR" -> {
                return;
            }

            case "VENDEDOR" -> {

                if (pedido.getUsuarioResponsable() != null
                        && Objects.equals(
                            pedido.getUsuarioResponsable()
                                .getIdUsuario(),
                            idUsuario
                        )) {

                    return;
                }
            }

            case "CLIENTE" -> {

                if (Objects.equals(
                        pedido.getUsuario().getIdUsuario(),
                        idUsuario
                    )) {

                    return;
                }
            }

            default -> {
                throw new AccessDeniedException(
                    "Acceso denegado"
                );
            }
        }

        throw new AccessDeniedException(
            "Acceso denegado"
        );
    }

    // VALIDACIONES DEL PEDIDO

    // Impide registrar cobros ordinarios sobre
    // pedidos cancelados o entregados.
    private void verificarPedidoOperable(Pedido pedido) {

        if (pedido.getEstadoActual() == EstadoPedido.CANCELADO
                || pedido.getEstadoActual() == EstadoPedido.ENTREGADO) {

            throw new IllegalStateException(
                "El estado del pedido no permite registrar "
                + "o confirmar pagos ordinarios"
            );
        }
    }

    // DISPONIBILIDAD DEL MÉTODO

    // Comprueba que el método se encuentra habilitado
    // para la modalidad del pedido.
    private void verificarMetodo(
            MetodoPago metodo,
            ModalidadEntrega modalidad) {

        boolean disponible =
            modalidad == ModalidadEntrega.RECOGIDA
                ? Boolean.TRUE.equals(metodo.getDisponibleRecogida())
                : Boolean.TRUE.equals(metodo.getDisponibleDomicilio());

        if (!Boolean.TRUE.equals(metodo.getEstaActivo())
                || !disponible) {

            throw new IllegalStateException(
                "El método de pago no está disponible"
            );
        }
    }

    // HISTORIAL FINANCIERO

    // Conserva el responsable y la naturaleza
    // de cada cambio realizado sobre el pago.
    private void registrarHistorial(
            Pago pago,
            Usuario responsable,
            EstadoRegistroPago anterior,
            EstadoRegistroPago nuevo,
            TipoCambioEstadoPago tipo) {

        HistorialEstadoPago historial =
            new HistorialEstadoPago();

        historial.setPago(pago);
        historial.setUsuarioResponsable(responsable);
        historial.setEstadoAnterior(anterior);
        historial.setEstadoNuevo(nuevo);
        historial.setTipoCambio(tipo);

        historial.setRolResponsable(
            RolResponsableComercial.valueOf(
                responsable.getRol().getNombre()
            )
        );

        historiales.save(historial);
    }

    // CONVERSIÓN A DTO

    // Devuelve únicamente la información financiera
    // necesaria para la consulta autorizada.
    private DatosPago.PagoRegistrado convertir(Pago pago) {

        return new DatosPago.PagoRegistrado(
            pago.getIdPago(),
            pago.getPedido().getIdPedido(),
            pago.getMetodoPago().getIdMetodoPago(),
            pago.getNombreMetodoPago(),
            pago.getTipoMetodoPago(),
            pago.getEstadoActual(),
            pago.getValorPago(),
            pago.getValorEfectivoEntregado(),
            pago.getValorCambioEntregado(),
            pago.getFechaRecepcionPago(),
            pago.getFechaRegistro(),
            pago.getFechaConfirmacion()
        );
    }

    // RELOJ DEL SISTEMA

    // Obtiene la fecha comercial de Colombia
    // con precisión de segundos.
    private LocalDateTime ahora() {

        return LocalDateTime.ofInstant(
            reloj.instant(),
            ZONA
        ).truncatedTo(ChronoUnit.SECONDS);
    }
}
