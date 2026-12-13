package com.panclick.ventas.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.LockModeType;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.catalogo.service.ActorCatalogo;
import com.panclick.configuracion.service.ReglasConfiguracion;
import com.panclick.usuarios.model.Usuario;
import com.panclick.ventas.dto.DatosDevolucionVenta;
import com.panclick.ventas.model.*;
import com.panclick.ventas.repository.*;

// Gestiona la confirmación efectiva de devoluciones
// correspondientes a ventas presenciales anuladas.
//
// Conserva los pagos originales y evita confirmar
// dos veces una misma obligación económica.
//
// DT04: utiliza el enum específico de responsables
// de devoluciones, sin permitir realizaciones por clientes.
@Service
@PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR')")
@Transactional(
    readOnly = true,
    isolation = Isolation.REPEATABLE_READ
)
public class ConfirmacionDevolucionVentaService {

    // CONSTANTES

    private static final BigDecimal CERO =
        new BigDecimal("0.00");

    private static final ZoneId ZONA_COLOMBIA =
        ZoneId.of("America/Bogota");

    // DEPENDENCIAS

    private final ActorCatalogo actores;
    private final VentaRepository ventas;
    private final PagoRepository pagos;
    private final DevolucionRepository devoluciones;
    private final HistorialEstadoDevolucionRepository historiales;
    private final EntityManager entidades;
    private final Clock reloj;

    // CONSTRUCTOR

    // Inyecta los componentes necesarios para controlar
    // las devoluciones y conservar su trazabilidad.
    public ConfirmacionDevolucionVentaService(
            ActorCatalogo actores,
            VentaRepository ventas,
            PagoRepository pagos,
            DevolucionRepository devoluciones,
            HistorialEstadoDevolucionRepository historiales,
            EntityManager entidades,
            Clock reloj) {

        this.actores = actores;
        this.ventas = ventas;
        this.pagos = pagos;
        this.devoluciones = devoluciones;
        this.historiales = historiales;
        this.entidades = entidades;
        this.reloj = reloj;
    }

    // CONFIRMACIÓN EFECTIVA

    // Confirma una obligación pendiente mediante
    // una transacción que bloquea la venta, la devolución
    // y el pago original.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DatosDevolucionVenta.Resultado confirmar(
            Long idVenta,
            Long idDevolucion,
            DatosDevolucionVenta.Confirmacion datos) {

        if (datos == null
                || !Boolean.TRUE.equals(
                    datos.confirmaDevolucion())) {

            throw new IllegalArgumentException(
                "Debe confirmar que el dinero "
                + "fue devuelto efectivamente"
            );
        }

        Usuario responsable =
            actores.participantePedidos(true);

        Venta venta = bloquearVenta(idVenta);

        verificarAcceso(responsable, venta);

        validarVentaPresencial(venta);

        if (venta.getEstadoActual()
                != EstadoVenta.ANULADA) {

            throw new IllegalStateException(
                "La venta debe encontrarse anulada"
            );
        }

        Devolucion devolucion =
            bloquearDevolucion(idDevolucion, venta);

        if (devolucion.getEstadoActual()
                != EstadoDevolucion.PENDIENTE) {

            throw new IllegalStateException(
                "La devolución no se encuentra pendiente"
            );
        }

        if (devolucion.getOrigenDevolucion()
                != OrigenDevolucion.ANULACION_COMERCIAL_VENTA) {

            throw new IllegalStateException(
                "El origen de la devolución no corresponde "
                + "a una anulación comercial"
            );
        }

        Pago pagoOriginal =
            bloquearPagoOriginal(devolucion, venta);

        verificarRespaldoEconomico(
            venta,
            devolucion,
            pagoOriginal
        );

        MetodoPago metodo =
            bloquearMetodoPago(datos.idMetodoPago());

        LocalDateTime fechaRealizacion = ahora();

        validarFechaRealizacion(
            devolucion,
            fechaRealizacion
        );

        aplicarMetodoDevolucion(
            devolucion,
            pagoOriginal,
            metodo,
            datos,
            fechaRealizacion
        );

        // Registra la realización sin modificar
        // el estado del pago original.
        devolucion.setUsuarioQueRealiza(responsable);

        devolucion.setFechaRealizacion(fechaRealizacion);

        devolucion.setEstadoActual(
            EstadoDevolucion.REALIZADA
        );

        // MySQL controla las referencias electrónicas
        // realizadas mediante su restricción de unicidad.
        devoluciones.saveAndFlush(devolucion);

        registrarHistorial(devolucion, responsable);

        entidades.flush();

        return new DatosDevolucionVenta.Resultado(
            convertir(devolucion),
            calcularSaldo(venta)
        );
    }

    // CONSULTA DE DEVOLUCIONES

    // Recupera las obligaciones económicas y el
    // resumen financiero de una venta autorizada.
    public DatosDevolucionVenta.Consulta consultar(
            Long idVenta) {

        Usuario responsable =
            actores.participantePedidos(false);

        Long identificador =
            ReglasConfiguracion.identificador(
                idVenta,
                "Venta"
            );

        Venta venta =
            ventas.findById(identificador)
                .orElseThrow(() ->
                    new EntityNotFoundException(
                        "Venta no encontrada"
                    )
                );

        verificarAcceso(responsable, venta);

        validarVentaPresencial(venta);

        List<DatosDevolucionVenta.Detalle> registros =
            devoluciones
                .findByVenta_IdVentaOrderByFechaRegistroDesc(
                    venta.getIdVenta()
                )
                .stream()
                .map(this::convertir)
                .toList();

        return new DatosDevolucionVenta.Consulta(
            calcularSaldo(venta),
            registros
        );
    }

    // BLOQUEO DE VENTA

    // Serializa las operaciones financieras
    // correspondientes a una misma venta.
    private Venta bloquearVenta(Long idVenta) {

        Long identificador =
            ReglasConfiguracion.identificador(
                idVenta,
                "Venta"
            );

        return ventas.buscarPorIdConBloqueo(identificador)
            .orElseThrow(() ->
                new EntityNotFoundException(
                    "Venta no encontrada"
                )
            );
    }

    // BLOQUEO DE DEVOLUCIÓN

    // Impide confirmar simultáneamente una devolución
    // y verifica su pertenencia a la venta solicitada.
    private Devolucion bloquearDevolucion(
            Long idDevolucion,
            Venta venta) {

        Long identificador =
            ReglasConfiguracion.identificador(
                idDevolucion,
                "Devolución"
            );

        Devolucion devolucion =
            devoluciones.buscarPorIdConBloqueo(identificador)
                .orElseThrow(() ->
                    new EntityNotFoundException(
                        "Devolución no encontrada"
                    )
                );

        if (devolucion.getVenta() == null
                || devolucion.getPedido() != null
                || !Objects.equals(
                    devolucion.getVenta().getIdVenta(),
                    venta.getIdVenta())) {

            throw new EntityNotFoundException(
                "Devolución no encontrada"
            );
        }

        return devolucion;
    }

    // BLOQUEO DEL PAGO ORIGINAL

    // Comprueba que la obligación esté respaldada
    // por un pago confirmado de la misma venta.
    private Pago bloquearPagoOriginal(
            Devolucion devolucion,
            Venta venta) {

        if (devolucion.getPagoOriginal() == null) {

            throw new IllegalStateException(
                "La devolución no tiene un pago original"
            );
        }

        Pago pago = entidades.find(
            Pago.class,
            devolucion.getPagoOriginal().getIdPago(),
            LockModeType.PESSIMISTIC_WRITE
        );

        if (pago == null
                || pago.getVenta() == null
                || pago.getPedido() != null
                || !Objects.equals(
                    pago.getVenta().getIdVenta(),
                    venta.getIdVenta())
                || pago.getEstadoActual()
                    != EstadoRegistroPago.CONFIRMADO) {

            throw new IllegalStateException(
                "El pago original no respalda "
                + "la devolución solicitada"
            );
        }

        return pago;
    }

    // BLOQUEO DEL MÉTODO DE PAGO

    // Protege la información del método frente
    // a modificaciones administrativas simultáneas.
    private MetodoPago bloquearMetodoPago(
            Long idMetodoPago) {

        Long identificador =
            ReglasConfiguracion.identificador(
                idMetodoPago,
                "Método de devolución"
            );

        MetodoPago metodo = entidades.find(
            MetodoPago.class,
            identificador,
            LockModeType.PESSIMISTIC_READ
        );

        if (metodo == null) {

            throw new EntityNotFoundException(
                "Método de pago no encontrado"
            );
        }

        return metodo;
    }

    // VALIDACIÓN DEL RESPALDO ECONÓMICO

    // Comprueba que las devoluciones pendientes
    // y realizadas no superen el dinero confirmado.
    private void verificarRespaldoEconomico(
            Venta venta,
            Devolucion devolucion,
            Pago pagoOriginal) {

        BigDecimal valor =
            devolucion.getValorDevolucion();

        if (valor == null || valor.signum() <= 0) {

            throw new IllegalStateException(
                "El valor de la devolución no es válido"
            );
        }

        BigDecimal pendientesPago =
            devoluciones.sumarPorPagoOriginalYEstado(
                pagoOriginal.getIdPago(),
                EstadoDevolucion.PENDIENTE
            );

        BigDecimal realizadasPago =
            devoluciones.sumarPorPagoOriginalYEstado(
                pagoOriginal.getIdPago(),
                EstadoDevolucion.REALIZADA
            );

        BigDecimal comprometido =
            pendientesPago.add(realizadasPago);

        if (comprometido.compareTo(
                pagoOriginal.getValorPago()) > 0) {

            throw new IllegalStateException(
                "Las devoluciones superan "
                + "el valor del pago original"
            );
        }

        DatosDevolucionVenta.Saldo saldo =
            calcularSaldo(venta);

        if (saldo.totalPagosConfirmados()
                .compareTo(venta.getTotalVenta()) != 0) {

            throw new IllegalStateException(
                "Los pagos confirmados de la venta "
                + "requieren revisión"
            );
        }

        if (saldo.totalDevolucionesPendientes()
                .compareTo(saldo.valorNetoRecibido()) > 0
                || valor.compareTo(
                    saldo.valorNetoRecibido()) > 0) {

            throw new IllegalStateException(
                "Las obligaciones superan "
                + "el dinero disponible para devolver"
            );
        }
    }

    // MÉTODO DE DEVOLUCIÓN

    // Conserva el método original cuando corresponde
    // y exige aceptación para utilizar uno alternativo.
    private void aplicarMetodoDevolucion(
            Devolucion devolucion,
            Pago pagoOriginal,
            MetodoPago metodo,
            DatosDevolucionVenta.Confirmacion datos,
            LocalDateTime fechaRealizacion) {

        if (pagoOriginal.getMetodoPago() == null) {

            throw new IllegalStateException(
                "El pago original no tiene método asociado"
            );
        }

        boolean alternativo =
            !Objects.equals(
                pagoOriginal.getMetodoPago()
                    .getIdMetodoPago(),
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

        if (alternativo) {

            if (!Boolean.TRUE.equals(
                    metodo.getEstaActivo())) {

                throw new IllegalArgumentException(
                    "El método alternativo no está activo"
                );
            }

            if (motivoAlternativo == null
                    || fechaAceptacion == null) {

                throw new IllegalArgumentException(
                    "El método alternativo requiere "
                    + "justificación y aceptación"
                );
            }

            if (fechaAceptacion.isAfter(fechaRealizacion)
                    || fechaAceptacion.isBefore(
                        devolucion.getFechaRegistro())) {

                throw new IllegalArgumentException(
                    "La fecha de aceptación "
                    + "del método alternativo no es válida"
                );
            }

        } else {

            if (motivoAlternativo != null
                    || fechaAceptacion != null) {

                throw new IllegalArgumentException(
                    "No corresponde registrar "
                    + "un método alternativo"
                );
            }
        }

        // Para el método original se conservan
        // su nombre y clasificación históricos.
        String nombreMetodo = alternativo
            ? metodo.getNombre()
            : pagoOriginal.getNombreMetodoPago();

        TipoMetodoPago tipoMetodo = alternativo
            ? metodo.getTipoMetodo()
            : pagoOriginal.getTipoMetodoPago();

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

        // Las devoluciones electrónicas requieren
        // una referencia que identifique la transacción.
        if (tipoMetodo == TipoMetodoPago.ELECTRONICO) {

            if (referencia == null) {

                throw new IllegalArgumentException(
                    "La devolución electrónica "
                    + "requiere una referencia"
                );
            }

        } else if (tipoMetodo == TipoMetodoPago.EFECTIVO) {

            if (referencia != null) {

                throw new IllegalArgumentException(
                    "La devolución en efectivo "
                    + "no utiliza referencia electrónica"
                );
            }

        } else {

            throw new IllegalStateException(
                "El tipo de método no es válido"
            );
        }

        devolucion.setMetodoPago(metodo);

        devolucion.setNombreMetodoPago(nombreMetodo);

        devolucion.setTipoMetodoPago(tipoMetodo);

        devolucion.setReferenciaTransaccion(referencia);

        devolucion.setEvidenciaDevolucion(evidencia);

        devolucion.setMotivoMetodoAlternativo(
            motivoAlternativo
        );

        devolucion.setFechaAceptacionMetodoAlternativo(
            fechaAceptacion == null
                ? null
                : fechaAceptacion.withNano(0)
        );
    }

    // RESUMEN FINANCIERO

    // Calcula el dinero neto recibido sin modificar
    // los pagos históricos de la venta.
    private DatosDevolucionVenta.Saldo calcularSaldo(
            Venta venta) {

        BigDecimal confirmados =
            pagos.findByVenta_IdVenta(venta.getIdVenta())
                .stream()
                .filter(pago ->
                    pago.getEstadoActual()
                        == EstadoRegistroPago.CONFIRMADO
                )
                .map(Pago::getValorPago)
                .reduce(CERO, BigDecimal::add);

        BigDecimal pendientes =
            devoluciones.sumarPorVentaYEstado(
                venta.getIdVenta(),
                EstadoDevolucion.PENDIENTE
            );

        BigDecimal realizadas =
            devoluciones.sumarPorVentaYEstado(
                venta.getIdVenta(),
                EstadoDevolucion.REALIZADA
            );

        BigDecimal neto =
            confirmados.subtract(realizadas);

        if (neto.signum() < 0
                || pendientes.compareTo(neto) > 0) {

            throw new IllegalStateException(
                "El saldo financiero de la venta "
                + "presenta inconsistencias"
            );
        }

        BigDecimal sinObligacion =
            venta.getEstadoActual() == EstadoVenta.ANULADA
                ? neto.subtract(pendientes)
                : CERO;

        boolean completa =
            venta.getEstadoActual() == EstadoVenta.ANULADA
                && confirmados.signum() > 0
                && neto.signum() == 0
                && pendientes.signum() == 0;

        return new DatosDevolucionVenta.Saldo(
            venta.getIdVenta(),
            venta.getTotalVenta(),
            confirmados,
            pendientes,
            realizadas,
            neto,
            sinObligacion,
            completa
        );
    }

    // HISTORIAL DE DEVOLUCIÓN

    // Conserva la transición de PENDIENTE a REALIZADA
    // y el rol del responsable de confirmarla.
    private void registrarHistorial(
            Devolucion devolucion,
            Usuario responsable) {

        // DT04: utiliza el enum específico de devoluciones.
        RolResponsableDevolucion rol =
            RolResponsableDevolucion.valueOf(
                responsable.getRol().getNombre()
            );

        // Refuerza la restricción de operaciones financieras.
        // El cliente nunca puede confirmar una devolución.
        if (rol != RolResponsableDevolucion.ADMINISTRADOR
                && rol != RolResponsableDevolucion.VENDEDOR) {

            throw new IllegalStateException(
                "El responsable no puede confirmar devoluciones"
            );
        }

        HistorialEstadoDevolucion historial =
            new HistorialEstadoDevolucion();

        historial.setDevolucion(devolucion);

        historial.setUsuarioResponsable(responsable);

        historial.setEstadoAnterior(
            EstadoDevolucion.PENDIENTE
        );

        historial.setEstadoNuevo(
            EstadoDevolucion.REALIZADA
        );

        historial.setTipoCambio(
            TipoCambioEstadoDevolucion.REALIZACION
        );

        historial.setRolResponsable(rol);

        historial.setValorDevolucion(
            devolucion.getValorDevolucion()
        );

        historial.setMotivo(
            "Confirmación del dinero devuelto al cliente"
        );

        historiales.save(historial);
    }

    // CONTROL DE ACCESO

    // El administrador puede gestionar todas las ventas.
    // El vendedor únicamente las que están bajo
    // su responsabilidad comercial.
    private void verificarAcceso(
            Usuario responsable,
            Venta venta) {

        String rol =
            responsable.getRol().getNombre();

        if ("ADMINISTRADOR".equals(rol)) {

            return;
        }

        if ("VENDEDOR".equals(rol)
                && venta.getUsuarioResponsable() != null
                && Objects.equals(
                    venta.getUsuarioResponsable()
                        .getIdUsuario(),
                    responsable.getIdUsuario())) {

            return;
        }

        throw new EntityNotFoundException(
            "Venta no encontrada"
        );
    }

    // VALIDACIÓN DEL CANAL COMERCIAL

    // Las devoluciones de ventas en línea deben
    // gestionarse mediante el pedido correspondiente.
    private void validarVentaPresencial(Venta venta) {

        if (venta.getTipoVenta() != TipoVenta.PRESENCIAL
                || venta.getPedido() != null) {

            throw new IllegalStateException(
                "La operación requiere una venta presencial"
            );
        }
    }

    // VALIDACIÓN TEMPORAL

    // Impide registrar una realización anterior
    // a la creación de la obligación económica.
    private void validarFechaRealizacion(
            Devolucion devolucion,
            LocalDateTime fechaRealizacion) {

        if (devolucion.getFechaRegistro() == null
                || fechaRealizacion.isBefore(
                    devolucion.getFechaRegistro())) {

            throw new IllegalStateException(
                "La fecha de realización no es válida"
            );
        }
    }

    // CONVERSIÓN A DTO

    // Transforma la devolución en una respuesta
    // controlada para la API REST.
    private DatosDevolucionVenta.Detalle convertir(
            Devolucion devolucion) {

        return new DatosDevolucionVenta.Detalle(
            devolucion.getIdDevolucion(),

            devolucion.getVenta().getIdVenta(),

            devolucion.getPagoOriginal() == null
                ? null
                : devolucion.getPagoOriginal().getIdPago(),

            devolucion.getEstadoActual(),

            devolucion.getOrigenDevolucion(),

            devolucion.getValorDevolucion(),

            devolucion.getMotivo(),

            devolucion.getMetodoPago() == null
                ? null
                : devolucion.getMetodoPago()
                    .getIdMetodoPago(),

            devolucion.getNombreMetodoPago(),

            devolucion.getTipoMetodoPago(),

            devolucion.getReferenciaTransaccion(),

            devolucion.getFechaRegistro(),

            devolucion.getFechaRealizacion()
        );
    }

    // FECHA Y HORA

    // Utiliza el reloj centralizado y la zona
    // horaria oficial del proyecto.
    private LocalDateTime ahora() {

        return LocalDateTime.ofInstant(
            reloj.instant(),
            ZONA_COLOMBIA
        ).withNano(0);
    }
}