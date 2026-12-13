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
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.LockModeType;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.catalogo.service.ActorCatalogo;
import com.panclick.configuracion.service.ReglasConfiguracion;

import com.panclick.pedidos.model.Pedido;
import com.panclick.pedidos.model.EstadoPedido;
import com.panclick.pedidos.repository.PedidoRepository;

import com.panclick.usuarios.model.Usuario;

import com.panclick.ventas.dto.DatosPago;
import com.panclick.ventas.dto.DatosDevolucion;
import com.panclick.ventas.model.*;
import com.panclick.ventas.repository.*;

// Gestiona las obligaciones económicas de devolución
// y la confirmación del dinero devuelto al cliente.
//
// Las operaciones financieras utilizan el bloqueo
// exclusivo del pedido para evitar devoluciones duplicadas.
//
// DC14: permite generar automáticamente devoluciones
// pendientes cuando un cliente cancela su propio pedido.
//
// DT04: conserva el rol real del responsable mediante
// el enum RolResponsableDevolucion.
@Service
@Transactional(
    readOnly = true,
    isolation = Isolation.READ_COMMITTED
)
public class DevolucionPedidoService {

    // CONSTANTES

    private static final BigDecimal CERO =
        new BigDecimal("0.00");

    private static final ZoneId ZONA =
        ZoneId.of("America/Bogota");

    // DEPENDENCIAS

    private final ActorCatalogo actores;
    private final PedidoRepository pedidos;
    private final PagoRepository pagos;
    private final DevolucionRepository devoluciones;
    private final HistorialEstadoDevolucionRepository historiales;
    private final SaldoPedidoService saldos;
    private final EntityManager entidades;
    private final Clock reloj;

    // CONSTRUCTOR

    // Inyecta los componentes utilizados para controlar
    // las devoluciones y su trazabilidad financiera.
    public DevolucionPedidoService(
            ActorCatalogo actores,
            PedidoRepository pedidos,
            PagoRepository pagos,
            DevolucionRepository devoluciones,
            HistorialEstadoDevolucionRepository historiales,
            SaldoPedidoService saldos,
            EntityManager entidades,
            Clock reloj) {

        this.actores = actores;
        this.pedidos = pedidos;
        this.pagos = pagos;
        this.devoluciones = devoluciones;
        this.historiales = historiales;
        this.saldos = saldos;
        this.entidades = entidades;
        this.reloj = reloj;
    }

    // REGISTRO MANUAL DE DEVOLUCIONES

    // Registra una obligación económica pendiente.
    // Solamente el personal autorizado puede registrar
    // manualmente una devolución.
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR')")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DatosDevolucion.Resultado registrar(
            Long idPedido,
            DatosDevolucion.Registro datos) {

        if (datos == null) {
            throw new IllegalArgumentException(
                "Los datos de la devolución son obligatorios"
            );
        }

        Usuario responsable =
            actores.participantePedidos(true);

        Pedido pedido = bloquearPedido(idPedido);

        verificarAcceso(responsable, pedido);

        return registrarObligacion(
            pedido,
            responsable,
            datos
        );
    }

    // REGISTRO INTERNO DE OBLIGACIONES

    // Centraliza las validaciones financieras utilizadas
    // por el registro manual y la cancelación automática.
    //
    // Este método privado no constituye un punto de acceso
    // independiente para los clientes.
    private DatosDevolucion.Resultado registrarObligacion(
            Pedido pedido,
            Usuario responsable,
            DatosDevolucion.Registro datos) {

        verificarAcceso(responsable, pedido);

        // El cliente solamente puede originar obligaciones
        // automáticas asociadas con la cancelación de su pedido.
        if ("CLIENTE".equals(responsable.getRol().getNombre())
                && !((datos.origenDevolucion() == OrigenDevolucion.CANCELACION_PEDIDO
                        && pedido.getEstadoActual() == EstadoPedido.CANCELADO)
                    || (datos.origenDevolucion() == OrigenDevolucion.MODIFICACION_PEDIDO
                        && pedido.getEstadoActual() == EstadoPedido.PENDIENTE))) {

            throw new AccessDeniedException(
                "El cliente no puede registrar "
                + "esta obligación de devolución"
            );
        }

        Pago pago = bloquearPagoOriginal(
            datos.idPagoOriginal(),
            pedido
        );

        verificarOrigen(
            pedido,
            datos.origenDevolucion()
        );

        BigDecimal valor = ReglasConfiguracion.importe(
            datos.valorDevolucion(),
            false,
            "Valor de la devolución"
        );

        String motivo = ReglasConfiguracion.texto(
            datos.motivo(),
            1,
            500,
            "Motivo de la devolución"
        );

        // Consulta la situación económica actual
        // antes de generar una nueva obligación.
        DatosPago.Saldo saldo = saldos.calcular(pedido);

        BigDecimal excedenteDisponible =
            saldo.excedentePorDevolver()
                .subtract(
                    saldo.totalDevolucionesPendientes()
                )
                .max(CERO);

        // Impide registrar devoluciones superiores
        // al excedente económico real del pedido.
        if (valor.compareTo(excedenteDisponible) > 0) {

            throw new IllegalStateException(
                "La devolución supera el excedente disponible"
            );
        }

        // Comprueba el dinero disponible dentro
        // del pago original seleccionado.
        DatosDevolucion.DisponiblePorPago disponible =
            calcularDisponiblePorPago(pago);

        if (valor.compareTo(
                disponible.disponibleParaDevolver()) > 0) {

            throw new IllegalStateException(
                "La devolución supera el dinero disponible "
                + "del pago original"
            );
        }

        Devolucion devolucion = new Devolucion();

        devolucion.setPedido(pedido);
        devolucion.setPagoOriginal(pago);
        devolucion.setUsuarioQueRegistra(responsable);

        devolucion.setEstadoActual(
            EstadoDevolucion.PENDIENTE
        );

        devolucion.setOrigenDevolucion(
            datos.origenDevolucion()
        );

        devolucion.setValorDevolucion(valor);
        devolucion.setMotivo(motivo);

        // El método utilizado para devolver el dinero
        // se establecerá al confirmar la realización.
        devolucion = devoluciones.saveAndFlush(devolucion);

        entidades.refresh(devolucion);

        registrarHistorial(
            devolucion,
            responsable,
            null,
            EstadoDevolucion.PENDIENTE,
            TipoCambioEstadoDevolucion.REGISTRO_INICIAL,
            motivo
        );

        DatosPago.Saldo saldoActualizado =
            saldos.actualizarEstado(pedido);

        entidades.flush();

        return new DatosDevolucion.Resultado(
            convertir(devolucion),
            saldoActualizado
        );
    }

    // CONCILIACIÓN DE MODIFICACIONES ACEPTADAS

    // Registra la obligación asociada con el excedente generado
    // por una modificación que el cliente aceptó en su sesión.
    @PreAuthorize("hasRole('CLIENTE')")
    @Transactional(propagation = Propagation.MANDATORY)
    public void conciliarModificacion(Pedido pedido, String motivo) {
        if (pedido == null || pedido.getIdPedido() == null
                || pedido.getEstadoActual() != EstadoPedido.PENDIENTE)
            throw new IllegalArgumentException("El pedido pendiente es obligatorio");
        Usuario responsable = actores.participantePedidos(true);
        Pedido bloqueado = bloquearPedido(pedido.getIdPedido());
        verificarAcceso(responsable, bloqueado);
        String justificacion = ReglasConfiguracion.texto(motivo, 1, 500, "Motivo de modificación");
        DatosPago.Saldo saldo = saldos.calcular(bloqueado);
        if (saldo.totalPagosPendientes().signum() != 0)
            throw new IllegalStateException("Existen pagos pendientes de confirmación");
        BigDecimal pendiente = saldo.excedentePorDevolver()
            .subtract(saldo.totalDevolucionesPendientes()).max(CERO);
        if (pendiente.signum() == 0) return;
        List<Pago> confirmados = pagos.findByPedido_IdPedidoAndEstadoActual(
            bloqueado.getIdPedido(), EstadoRegistroPago.CONFIRMADO)
            .stream().sorted(Comparator.comparing(Pago::getIdPago)).toList();
        for (Pago registro : confirmados) {
            if (pendiente.signum() == 0) break;
            Pago pago = bloquearPagoOriginal(registro.getIdPago(), bloqueado);
            BigDecimal disponible = calcularDisponiblePorPago(pago)
                .disponibleParaDevolver();
            BigDecimal importe = pendiente.min(disponible);
            if (importe.signum() > 0) {
                registrarObligacion(bloqueado, responsable,
                    new DatosDevolucion.Registro(pago.getIdPago(), importe,
                        OrigenDevolucion.MODIFICACION_PEDIDO, justificacion));
                pendiente = pendiente.subtract(importe);
            }
        }
        if (pendiente.signum() > 0)
            throw new IllegalStateException("No fue posible respaldar el excedente con pagos confirmados");
    }

    // CONCILIACIÓN AUTOMÁTICA POR CANCELACIÓN

    // DC14: permite que una cancelación autorizada
    // genere las obligaciones económicas correspondientes.
    //
    // Participa obligatoriamente en la transacción
    // que está realizando la cancelación del pedido.
    //
    // No permite al cliente seleccionar el importe
    // que debe devolverse ni confirmar su realización.
    @PreAuthorize(
        "hasAnyRole('ADMINISTRADOR','VENDEDOR','CLIENTE')"
    )
    @Transactional(propagation = Propagation.MANDATORY)
    public void conciliarCancelacion(
            Pedido pedido,
            String motivo) {

        if (pedido == null || pedido.getIdPedido() == null) {

            throw new IllegalArgumentException(
                "El pedido es obligatorio"
            );
        }

        Usuario responsable =
            actores.participantePedidos(true);

        Pedido pedidoBloqueado =
            bloquearPedido(pedido.getIdPedido());

        verificarAcceso(
            responsable,
            pedidoBloqueado
        );

        // Solamente los pedidos cancelados pueden
        // generar obligaciones por cancelación.
        if (pedidoBloqueado.getEstadoActual()
                != EstadoPedido.CANCELADO) {

            throw new IllegalStateException(
                "El pedido debe estar cancelado"
            );
        }

        String justificacion = ReglasConfiguracion.texto(
            motivo,
            1,
            500,
            "Motivo de cancelación"
        );

        DatosPago.Saldo saldo =
            saldos.calcular(pedidoBloqueado);

        if (saldo.totalPagosPendientes().signum() != 0) {

            throw new IllegalStateException(
                "Existen pagos pendientes de confirmación"
            );
        }

        // Recupera los pagos confirmados en orden ascendente
        // para mantener un orden estable de procesamiento.
        List<Pago> confirmados =
            pagos.findByPedido_IdPedidoAndEstadoActual(
                pedidoBloqueado.getIdPedido(),
                EstadoRegistroPago.CONFIRMADO
            )
            .stream()
            .sorted(
                Comparator.comparing(Pago::getIdPago)
            )
            .toList();

        for (Pago registro : confirmados) {

            Pago pago = bloquearPagoOriginal(
                registro.getIdPago(),
                pedidoBloqueado
            );

            // Descuenta las devoluciones ya realizadas
            // y las obligaciones previamente registradas.
            BigDecimal restante =
                calcularDisponiblePorPago(pago)
                    .disponibleParaDevolver();

            if (restante.signum() > 0) {

                registrarObligacion(
                    pedidoBloqueado,
                    responsable,
                    new DatosDevolucion.Registro(
                        pago.getIdPago(),
                        restante,
                        OrigenDevolucion.CANCELACION_PEDIDO,
                        justificacion
                    )
                );
            }
        }

        // Verifica que todo el dinero neto recibido
        // esté respaldado por obligaciones pendientes.
        DatosPago.Saldo saldoFinal =
            saldos.actualizarEstado(pedidoBloqueado);

        if (saldoFinal.valorNetoRecibido().compareTo(
                saldoFinal.totalDevolucionesPendientes()) != 0) {

            throw new IllegalStateException(
                "No fue posible conciliar completamente "
                + "las devoluciones de la cancelación"
            );
        }

        entidades.flush();
    }

    // CONFIRMACIÓN DE DEVOLUCIONES

    // Confirma que el dinero fue efectivamente
    // devuelto al cliente por el personal autorizado.
    //
    // El cliente no tiene permiso para ejecutar
    // esta operación financiera.
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR')")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DatosDevolucion.Resultado confirmar(
            Long idPedido,
            Long idDevolucion,
            DatosDevolucion.Confirmacion datos) {

        if (datos == null
                || !Boolean.TRUE.equals(
                    datos.confirmaDevolucion())) {

            throw new IllegalArgumentException(
                "Debe confirmar que el dinero fue devuelto"
            );
        }

        Usuario responsable =
            actores.participantePedidos(true);

        Pedido pedido = bloquearPedido(idPedido);

        verificarAcceso(responsable, pedido);

        // Recupera la devolución después de bloquear
        // el pedido al cual pertenece.
        Devolucion devolucion = bloquearDevolucion(
            idDevolucion,
            pedido
        );

        if (devolucion.getEstadoActual()
                != EstadoDevolucion.PENDIENTE) {

            throw new IllegalStateException(
                "La devolución no se encuentra pendiente"
            );
        }

        if (devolucion.getPagoOriginal() == null) {

            throw new IllegalStateException(
                "La devolución no tiene un pago original"
            );
        }

        Pago pagoOriginal = bloquearPagoOriginal(
            devolucion.getPagoOriginal().getIdPago(),
            pedido
        );

        DatosPago.Saldo saldo = saldos.calcular(pedido);

        BigDecimal valor =
            devolucion.getValorDevolucion();

        // Verifica que el dinero permanezca disponible
        // antes de confirmar su devolución.
        if (valor.compareTo(
                saldo.valorNetoRecibido()) > 0
                || valor.compareTo(
                    saldo.excedentePorDevolver()) > 0) {

            throw new IllegalStateException(
                "El importe ya no corresponde "
                + "al excedente disponible del pedido"
            );
        }

        // Las obligaciones pendientes deben continuar
        // respaldadas por el excedente económico real.
        if (saldo.totalDevolucionesPendientes()
                .compareTo(
                    saldo.excedentePorDevolver()) > 0) {

            throw new IllegalStateException(
                "Las obligaciones de devolución requieren revisión"
            );
        }

        verificarRespaldoPagoOriginal(pagoOriginal);

        Long idMetodo = ReglasConfiguracion.identificador(
            datos.idMetodoPago(),
            "Método de devolución"
        );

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

        LocalDateTime fechaRealizacion = ahora();

        // Evita registrar una realización anterior
        // a la creación de la obligación económica.
        if (devolucion.getFechaRegistro() == null
                || fechaRealizacion.isBefore(
                    devolucion.getFechaRegistro())) {

            throw new IllegalStateException(
                "La fecha de realización no es válida"
            );
        }

        aplicarMetodoDevolucion(
            devolucion,
            pagoOriginal,
            metodo,
            datos,
            fechaRealizacion
        );

        devolucion.setUsuarioQueRealiza(responsable);

        devolucion.setFechaRealizacion(
            fechaRealizacion
        );

        devolucion.setEstadoActual(
            EstadoDevolucion.REALIZADA
        );

        // MySQL protege las referencias electrónicas
        // realizadas mediante una restricción UNIQUE.
        devoluciones.saveAndFlush(devolucion);

        registrarHistorial(
            devolucion,
            responsable,
            EstadoDevolucion.PENDIENTE,
            EstadoDevolucion.REALIZADA,
            TipoCambioEstadoDevolucion.REALIZACION,
            "Confirmación del dinero devuelto al cliente"
        );

        // El importe realizado se descuenta ahora
        // del dinero neto recibido por el negocio.
        DatosPago.Saldo saldoActualizado =
            saldos.actualizarEstado(pedido);

        entidades.flush();

        return new DatosDevolucion.Resultado(
            convertir(devolucion),
            saldoActualizado
        );
    }

    // CONSULTA DE DEVOLUCIONES

    // Permite consultar las devoluciones asociadas
    // con un pedido autorizado.
    @PreAuthorize(
        "hasAnyRole('ADMINISTRADOR','VENDEDOR','CLIENTE')"
    )
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DatosDevolucion.Consulta consultar(
            Long idPedido) {

        Usuario responsable =
            actores.participantePedidos(false);

        Long id = ReglasConfiguracion.identificador(
            idPedido,
            "Pedido"
        );

        // El bloqueo compartido evita obtener resultados
        // inconsistentes durante una devolución concurrente.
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

        List<DatosDevolucion.DevolucionRegistrada> registros =
            devoluciones
                .findByPedido_IdPedidoOrderByFechaRegistroDesc(id)
                .stream()
                .map(this::convertir)
                .toList();

        List<DatosDevolucion.DisponiblePorPago> disponibles =
            pagos.findByPedido_IdPedidoAndEstadoActual(
                    id,
                    EstadoRegistroPago.CONFIRMADO
                )
                .stream()
                .sorted(
                    Comparator.comparing(Pago::getIdPago)
                )
                .map(this::calcularDisponiblePorPago)
                .toList();

        return new DatosDevolucion.Consulta(
            registros,
            disponibles,
            saldos.calcular(pedido)
        );
    }

    // CONTROL DEL DINERO POR PAGO ORIGINAL

    // Calcula el dinero que todavía puede devolverse
    // sin utilizar importes comprometidos previamente.
    private DatosDevolucion.DisponiblePorPago
            calcularDisponiblePorPago(Pago pago) {

        if (pago.getEstadoActual()
                != EstadoRegistroPago.CONFIRMADO) {

            throw new IllegalStateException(
                "El pago original debe estar confirmado"
            );
        }

        BigDecimal realizadas = normalizar(
            devoluciones.sumarPorPagoOriginalYEstado(
                pago.getIdPago(),
                EstadoDevolucion.REALIZADA
            )
        );

        BigDecimal pendientes = normalizar(
            devoluciones.sumarPorPagoOriginalYEstado(
                pago.getIdPago(),
                EstadoDevolucion.PENDIENTE
            )
        );

        BigDecimal disponible =
            pago.getValorPago()
                .subtract(realizadas)
                .subtract(pendientes);

        if (disponible.signum() < 0) {

            throw new IllegalStateException(
                "Las devoluciones superan "
                + "el importe del pago original"
            );
        }

        return new DatosDevolucion.DisponiblePorPago(
            pago.getIdPago(),
            pago.getValorPago(),
            realizadas,
            pendientes,
            disponible
        );
    }

    // Comprueba que todas las devoluciones realizadas
    // y pendientes estén respaldadas por el pago original.
    private void verificarRespaldoPagoOriginal(Pago pago) {

        calcularDisponiblePorPago(pago);
    }

    // VALIDACIÓN DEL MÉTODO DE DEVOLUCIÓN

    // Conserva los datos históricos del método utilizado
    // y comprueba la evidencia de las operaciones electrónicas.
    private void aplicarMetodoDevolucion(
            Devolucion devolucion,
            Pago pagoOriginal,
            MetodoPago metodo,
            DatosDevolucion.Confirmacion datos,
            LocalDateTime fechaRealizacion) {

        boolean metodoAlternativo =
            !Objects.equals(
                pagoOriginal.getMetodoPago().getIdMetodoPago(),
                metodo.getIdMetodoPago()
            );

        String motivoAlternativo =
            ReglasConfiguracion.textoOpcional(
                datos.motivoMetodoAlternativo(),
                500,
                "Motivo del método alternativo"
            );

        LocalDateTime fechaAceptacion =
            datos.fechaAceptacionMetodoAlternativo();

        if (metodoAlternativo) {

            // Un método alternativo requiere justificación
            // y aceptación documentada del cliente.
            if (!Boolean.TRUE.equals(metodo.getEstaActivo())) {

                throw new IllegalStateException(
                    "El método alternativo no está activo"
                );
            }

            if (motivoAlternativo == null
                    || fechaAceptacion == null
                    || fechaAceptacion.getYear() < 1000
                    || fechaAceptacion.getNano() != 0
                    || fechaAceptacion.isAfter(fechaRealizacion)) {

                throw new IllegalArgumentException(
                    "El método alternativo requiere "
                    + "justificación y aceptación válida"
                );
            }

            devolucion.setNombreMetodoPago(
                metodo.getNombre()
            );

            devolucion.setTipoMetodoPago(
                metodo.getTipoMetodo()
            );

        } else {

            // Conserva el nombre y tipo originales,
            // aunque el método haya sido deshabilitado.
            if (motivoAlternativo != null
                    || fechaAceptacion != null) {

                throw new IllegalArgumentException(
                    "No corresponde registrar un método alternativo"
                );
            }

            devolucion.setNombreMetodoPago(
                pagoOriginal.getNombreMetodoPago()
            );

            devolucion.setTipoMetodoPago(
                pagoOriginal.getTipoMetodoPago()
            );
        }

        String referencia =
            ReglasConfiguracion.textoOpcional(
                datos.referenciaTransaccion(),
                150,
                "Referencia de devolución"
            );

        String evidencia =
            ReglasConfiguracion.textoOpcional(
                datos.evidenciaDevolucion(),
                500,
                "Evidencia de devolución"
            );

        TipoMetodoPago tipo =
            devolucion.getTipoMetodoPago();

        if (tipo == TipoMetodoPago.EFECTIVO) {

            if (referencia != null) {

                throw new IllegalArgumentException(
                    "Una devolución en efectivo "
                    + "no admite referencia electrónica"
                );
            }

        } else if (tipo == TipoMetodoPago.ELECTRONICO) {

            // La devolución electrónica debe conservar
            // una referencia o evidencia verificable.
            if (referencia == null && evidencia == null) {

                throw new IllegalArgumentException(
                    "La devolución electrónica requiere "
                    + "referencia o evidencia"
                );
            }

        } else {

            throw new IllegalStateException(
                "El tipo de método de devolución no es válido"
            );
        }

        devolucion.setMetodoPago(metodo);

        devolucion.setReferenciaTransaccion(referencia);

        devolucion.setEvidenciaDevolucion(evidencia);

        devolucion.setMotivoMetodoAlternativo(
            motivoAlternativo
        );

        devolucion.setFechaAceptacionMetodoAlternativo(
            fechaAceptacion
        );
    }

    // VALIDACIÓN DEL ORIGEN

    // Comprueba que la obligación económica
    // corresponda con una operación válida del pedido.
    private void verificarOrigen(
            Pedido pedido,
            OrigenDevolucion origen) {

        if (origen == null) {

            throw new IllegalArgumentException(
                "El origen de la devolución es obligatorio"
            );
        }

        switch (origen) {

            case CANCELACION_PEDIDO -> {

                if (pedido.getEstadoActual()
                        != EstadoPedido.CANCELADO) {

                    throw new IllegalStateException(
                        "El pedido no se encuentra cancelado"
                    );
                }
            }

            case MODIFICACION_PEDIDO -> {

                if (pedido.getEstadoActual()
                        != EstadoPedido.PENDIENTE) {

                    throw new IllegalStateException(
                        "El pedido no admite modificaciones ordinarias"
                    );
                }
            }

            case EXCEDENTE_PAGO -> {

                if (pedido.getEstadoActual()
                        == EstadoPedido.CANCELADO) {

                    throw new IllegalStateException(
                        "Debe utilizar el origen de cancelación"
                    );
                }
            }

            case ANULACION_COMERCIAL_VENTA -> {

                throw new IllegalArgumentException(
                    "Este origen corresponde al módulo de ventas"
                );
            }
        }
    }

    // BLOQUEOS TRANSACCIONALES

    // Recupera el pedido con bloqueo exclusivo
    // antes de realizar operaciones económicas.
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

    // Recupera el pago original y comprueba que
    // pertenezca al pedido y esté confirmado.
    private Pago bloquearPagoOriginal(
            Long idPago,
            Pedido pedido) {

        Long id = ReglasConfiguracion.identificador(
            idPago,
            "Pago original"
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
                "Pago original no encontrado"
            );
        }

        if (pago.getEstadoActual()
                != EstadoRegistroPago.CONFIRMADO) {

            throw new IllegalStateException(
                "El pago original no está confirmado"
            );
        }

        return pago;
    }

    // Recupera una devolución con bloqueo exclusivo
    // y comprueba su pertenencia al pedido.
    private Devolucion bloquearDevolucion(
            Long idDevolucion,
            Pedido pedido) {

        Long id = ReglasConfiguracion.identificador(
            idDevolucion,
            "Devolución"
        );

        Devolucion devolucion =
            devoluciones.buscarPorIdConBloqueo(id)
                .orElseThrow(() ->
                    new EntityNotFoundException(
                        "Devolución no encontrada"
                    )
                );

        if (devolucion.getPedido() == null
                || !Objects.equals(
                    devolucion.getPedido().getIdPedido(),
                    pedido.getIdPedido()
                )) {

            throw new EntityNotFoundException(
                "Devolución no encontrada"
            );
        }

        return devolucion;
    }

    // CONTROL DE ACCESO

    // Aplica las restricciones de propiedad
    // y responsabilidad sobre los pedidos.
    private void verificarAcceso(
            Usuario responsable,
            Pedido pedido) {

        String rol =
            responsable.getRol().getNombre();

        Long idUsuario =
            responsable.getIdUsuario();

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

    // HISTORIAL DE DEVOLUCIONES

    // Conserva la evidencia histórica del registro
    // y de la realización de cada devolución.
    //
    // DT04: utiliza el enum específico de devoluciones
    // para identificar correctamente al responsable.
    private void registrarHistorial(
            Devolucion devolucion,
            Usuario responsable,
            EstadoDevolucion anterior,
            EstadoDevolucion nuevo,
            TipoCambioEstadoDevolucion tipo,
            String motivo) {

        RolResponsableDevolucion rol =
            RolResponsableDevolucion.valueOf(
                responsable.getRol().getNombre()
            );

        // El cliente solamente puede figurar como responsable
        // del registro inicial de una obligación pendiente.
        if (rol == RolResponsableDevolucion.CLIENTE
                && (tipo
                    != TipoCambioEstadoDevolucion.REGISTRO_INICIAL
                    || anterior != null
                    || nuevo != EstadoDevolucion.PENDIENTE)) {

            throw new AccessDeniedException(
                "El cliente no puede realizar "
                + "transiciones financieras de devoluciones"
            );
        }

        HistorialEstadoDevolucion historial =
            new HistorialEstadoDevolucion();

        historial.setDevolucion(devolucion);

        historial.setUsuarioResponsable(responsable);

        historial.setEstadoAnterior(anterior);

        historial.setEstadoNuevo(nuevo);

        historial.setTipoCambio(tipo);

        historial.setRolResponsable(rol);

        historial.setValorDevolucion(
            devolucion.getValorDevolucion()
        );

        historial.setMotivo(motivo);

        historiales.save(historial);
    }

    // CONVERSIÓN A DTO

    // Transforma una devolución persistida en una
    // respuesta que no expone información interna.
    private DatosDevolucion.DevolucionRegistrada convertir(
            Devolucion devolucion) {

        return new DatosDevolucion.DevolucionRegistrada(
            devolucion.getIdDevolucion(),

            devolucion.getPedido().getIdPedido(),

            devolucion.getPagoOriginal() == null
                ? null
                : devolucion.getPagoOriginal().getIdPago(),

            devolucion.getMetodoPago() == null
                ? null
                : devolucion.getMetodoPago().getIdMetodoPago(),

            devolucion.getEstadoActual(),
            devolucion.getOrigenDevolucion(),
            devolucion.getValorDevolucion(),
            devolucion.getMotivo(),
            devolucion.getNombreMetodoPago(),
            devolucion.getTipoMetodoPago(),
            devolucion.getFechaRegistro(),
            devolucion.getFechaRealizacion()
        );
    }

    // MÉTODOS AUXILIARES

    // Normaliza los resultados de consultas agregadas.
    private BigDecimal normalizar(BigDecimal valor) {

        return valor == null ? CERO : valor;
    }

    // Obtiene la fecha comercial de Colombia
    // con precisión de segundos.
    private LocalDateTime ahora() {

        return LocalDateTime.ofInstant(
            reloj.instant(),
            ZONA
        ).truncatedTo(ChronoUnit.SECONDS);
    }
}
