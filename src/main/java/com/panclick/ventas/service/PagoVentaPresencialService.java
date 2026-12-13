package com.panclick.ventas.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;

import jakarta.persistence.EntityManager;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.panclick.catalogo.service.ActorCatalogo;
import com.panclick.usuarios.model.Usuario;

import com.panclick.ventas.dto.DatosVentaPresencial;

import com.panclick.ventas.model.EstadoRegistroPago;
import com.panclick.ventas.model.EstadoVenta;
import com.panclick.ventas.model.HistorialEstadoPago;
import com.panclick.ventas.model.MetodoPago;
import com.panclick.ventas.model.Pago;
import com.panclick.ventas.model.RolResponsableComercial;
import com.panclick.ventas.model.TipoCambioEstadoPago;
import com.panclick.ventas.model.TipoVenta;
import com.panclick.ventas.model.Venta;

import com.panclick.ventas.repository.PagoRepository;
import com.panclick.ventas.repository.HistorialEstadoPagoRepository;

import com.panclick.ventas.service.ValidacionPagoPresencialService.PagoValidado;

// Registra y confirma los pagos correspondientes
// a una venta presencial.
//
// Los pagos deben almacenarse dentro de la misma
// transacción que registra la venta y su inventario.
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class PagoVentaPresencialService {

    // CONSTANTES

    private static final BigDecimal CERO =
        new BigDecimal("0.00");

    private static final ZoneId ZONA_COLOMBIA =
        ZoneId.of("America/Bogota");

    // DEPENDENCIAS

    private final ActorCatalogo actores;
    private final PagoRepository pagos;
    private final HistorialEstadoPagoRepository historiales;
    private final ValidacionPagoPresencialService validacion;
    private final EntityManager entidades;
    private final Clock reloj;

    // CONSTRUCTOR

    // Inyecta los componentes necesarios para validar,
    // almacenar y confirmar los pagos presenciales.
    public PagoVentaPresencialService(
            ActorCatalogo actores,
            PagoRepository pagos,
            HistorialEstadoPagoRepository historiales,
            ValidacionPagoPresencialService validacion,
            EntityManager entidades,
            Clock reloj) {

        this.actores = actores;
        this.pagos = pagos;
        this.historiales = historiales;
        this.validacion = validacion;
        this.entidades = entidades;
        this.reloj = reloj;
    }

    // REGISTRO DE PAGOS

    // Valida los pagos recibidos y registra su confirmación
    // dentro de la transacción de la venta presencial.
    public BigDecimal registrar(
            Venta venta,
            List<DatosVentaPresencial.PagoRecibido> solicitudes) {

        verificarTransaccion();

        Usuario responsable =
            actores.participantePedidos(true);

        RolResponsableComercial rol =
            obtenerRol(responsable);

        verificarVenta(
            venta,
            responsable
        );

        // Impide registrar nuevamente los pagos
        // correspondientes a una venta existente.
        if (!pagos.findByVenta_IdVenta(
                venta.getIdVenta()).isEmpty()) {

            throw new IllegalStateException(
                "La venta ya tiene pagos registrados"
            );
        }

        List<PagoValidado> pagosValidados =
            validacion.validar(
                solicitudes,
                venta.getTotalVenta()
            );

        BigDecimal totalPagado = CERO;

        for (PagoValidado datos : pagosValidados) {

            verificarReferencia(datos);

            Pago pago = crearPago(
                venta,
                responsable,
                datos
            );

            // Registra inicialmente el pago como pendiente.
            pago = pagos.saveAndFlush(pago);

            entidades.refresh(pago);

            registrarHistorial(
                pago,
                responsable,
                rol,
                null,
                EstadoRegistroPago.PENDIENTE_CONFIRMACION,
                TipoCambioEstadoPago.REGISTRO_INICIAL
            );

            // Confirma el dinero recibido durante la venta.
            confirmarPago(
                pago,
                responsable,
                rol
            );

            totalPagado =
                totalPagado.add(
                    pago.getValorPago()
                );
        }

        // Comprueba nuevamente la integridad financiera
        // antes de finalizar la operación.
        if (totalPagado.compareTo(
                venta.getTotalVenta()) != 0) {

            throw new IllegalStateException(
                "Los pagos registrados no coinciden "
                + "con el total de la venta"
            );
        }

        entidades.flush();

        return totalPagado;
    }

    // CREACIÓN DEL PAGO

    // Construye el registro financiero conservando
    // los datos históricos del método utilizado.
    private Pago crearPago(
            Venta venta,
            Usuario responsable,
            PagoValidado datos) {

        MetodoPago metodo =
            datos.metodoPago();

        Pago pago = new Pago();

        // El pago presencial pertenece exclusivamente
        // a la venta y no a un pedido.
        pago.setPedido(null);

        pago.setVenta(venta);

        pago.setMetodoPago(metodo);

        pago.setUsuarioQueRegistra(
            responsable
        );

        pago.setNombreMetodoPago(
            metodo.getNombre()
        );

        pago.setTipoMetodoPago(
            metodo.getTipoMetodo()
        );

        pago.setEstadoActual(
            EstadoRegistroPago.PENDIENTE_CONFIRMACION
        );

        pago.setValorPago(
            datos.valorPago()
        );

        pago.setValorEfectivoEntregado(
            datos.valorEfectivoEntregado()
        );

        pago.setValorCambioEntregado(
            datos.valorCambioEntregado()
        );

        pago.setReferenciaTransaccion(
            datos.referenciaTransaccion()
        );

        pago.setFechaRecepcionPago(
            ahora()
        );

        return pago;
    }

    // CONFIRMACIÓN DEL PAGO

    // Actualiza el estado del pago y conserva
    // el responsable de confirmar la recepción.
    private void confirmarPago(
            Pago pago,
            Usuario responsable,
            RolResponsableComercial rol) {

        if (pago.getEstadoActual()
                != EstadoRegistroPago.PENDIENTE_CONFIRMACION) {

            throw new IllegalStateException(
                "El pago no está pendiente de confirmación"
            );
        }

        LocalDateTime fechaConfirmacion =
            ahora();

        // Evita registrar fechas inconsistentes entre
        // el reloj de la aplicación y el de MySQL.
        if (pago.getFechaRegistro() == null
                || fechaConfirmacion.isBefore(
                    pago.getFechaRegistro())
                || fechaConfirmacion.isBefore(
                    pago.getFechaRecepcionPago())) {

            throw new IllegalStateException(
                "Las fechas del pago no son consistentes"
            );
        }

        pago.setUsuarioQueConfirma(
            responsable
        );

        pago.setFechaConfirmacion(
            fechaConfirmacion
        );

        pago.setEstadoActual(
            EstadoRegistroPago.CONFIRMADO
        );

        pagos.saveAndFlush(pago);

        registrarHistorial(
            pago,
            responsable,
            rol,
            EstadoRegistroPago.PENDIENTE_CONFIRMACION,
            EstadoRegistroPago.CONFIRMADO,
            TipoCambioEstadoPago.CONFIRMACION
        );
    }

    // CONTROL DE REFERENCIAS

    // Comprueba que la referencia electrónica no haya
    // sido utilizada previamente en otro pago confirmado.
    private void verificarReferencia(
            PagoValidado datos) {

        String referencia =
            datos.referenciaTransaccion();

        if (referencia == null) {

            return;
        }

        boolean existe =
            pagos.existsByMetodoPago_IdMetodoPagoAndReferenciaConfirmada(
                datos.metodoPago().getIdMetodoPago(),
                referencia
            );

        if (existe) {

            throw new IllegalStateException(
                "La referencia de pago ya fue utilizada"
            );
        }
    }

    // HISTORIAL FINANCIERO

    // Conserva cada transición del pago junto con
    // el usuario y el rol responsable de realizarla.
    private void registrarHistorial(
            Pago pago,
            Usuario responsable,
            RolResponsableComercial rol,
            EstadoRegistroPago estadoAnterior,
            EstadoRegistroPago estadoNuevo,
            TipoCambioEstadoPago tipoCambio) {

        HistorialEstadoPago historial =
            new HistorialEstadoPago();

        historial.setPago(pago);

        historial.setUsuarioResponsable(
            responsable
        );

        historial.setEstadoAnterior(
            estadoAnterior
        );

        historial.setEstadoNuevo(
            estadoNuevo
        );

        historial.setTipoCambio(
            tipoCambio
        );

        historial.setRolResponsable(
            rol
        );

        historiales.saveAndFlush(historial);
    }

    // VALIDACIÓN DE LA VENTA

    // Comprueba que la operación corresponda a una
    // venta presencial registrada por el responsable.
    private void verificarVenta(
            Venta venta,
            Usuario responsable) {

        if (venta == null
                || venta.getIdVenta() == null
                || !entidades.contains(venta)
                || venta.getTipoVenta()
                    != TipoVenta.PRESENCIAL
                || venta.getEstadoActual()
                    != EstadoVenta.REGISTRADA
                || venta.getPedido() != null) {

            throw new IllegalStateException(
                "La venta presencial no es válida"
            );
        }

        if (venta.getUsuarioResponsable() == null
                || !Objects.equals(
                    venta.getUsuarioResponsable()
                        .getIdUsuario(),
                    responsable.getIdUsuario())) {

            throw new IllegalStateException(
                "El responsable no corresponde a la venta"
            );
        }
    }

    // VALIDACIÓN DEL RESPONSABLE

    // Permite registrar pagos únicamente a usuarios
    // con un rol comercial autorizado.
    private RolResponsableComercial obtenerRol(
            Usuario responsable) {

        return switch (
                responsable.getRol().getNombre()) {

            case "ADMINISTRADOR" ->
                RolResponsableComercial.ADMINISTRADOR;

            case "VENDEDOR" ->
                RolResponsableComercial.VENDEDOR;

            default -> throw new IllegalStateException(
                "El usuario no tiene autorización comercial"
            );
        };
    }

    // VALIDACIÓN TRANSACCIONAL

    // Exige que el registro financiero forme parte
    // de una transacción activa de escritura.
    private void verificarTransaccion() {

        if (!TransactionSynchronizationManager
                    .isActualTransactionActive()

                || TransactionSynchronizationManager
                    .isCurrentTransactionReadOnly()

                || !Objects.equals(
                    TransactionSynchronizationManager
                        .getCurrentTransactionIsolationLevel(),
                    java.sql.Connection
                        .TRANSACTION_READ_COMMITTED)) {

            throw new IllegalStateException(
                "Los pagos presenciales requieren una "
                + "transacción de escritura READ_COMMITTED"
            );
        }
    }

    // FECHA Y HORA

    // Obtiene la fecha de Colombia utilizando
    // el reloj centralizado de la aplicación.
    private LocalDateTime ahora() {

        return LocalDateTime.ofInstant(
            reloj.instant(),
            ZONA_COLOMBIA
        ).withNano(0);
    }
}