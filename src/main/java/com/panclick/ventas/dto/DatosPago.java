package com.panclick.ventas.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.panclick.ventas.model.EstadoPago;
import com.panclick.ventas.model.EstadoRegistroPago;
import com.panclick.ventas.model.TipoMetodoPago;

// Agrupa los datos utilizados durante el registro,
// confirmación y consulta de pagos de Panclick.
public final class DatosPago {

    // Impide crear instancias de la clase contenedora.
    private DatosPago() {
    }

    // REGISTRO DE PAGOS

    // Datos necesarios para registrar un pago
    // pendiente de confirmación.
    public record Registro(
        Long idMetodoPago,
        BigDecimal valorPago,
        BigDecimal valorEfectivoEntregado,
        BigDecimal valorCambioEntregado,
        String referenciaTransaccion,
        LocalDateTime fechaRecepcionPago,
        String observaciones
    ) {
    }

    // CONFIRMACIÓN DE PAGOS

    // Información necesaria para confirmar
    // la recepción efectiva del dinero.
    public record Confirmacion(
        Boolean confirmaRecepcion,
        LocalDateTime fechaRecepcionPago,
        BigDecimal valorEfectivoEntregado,
        BigDecimal valorCambioEntregado,
        String referenciaTransaccion
    ) {
    }

    // AUTORIZACIÓN EXCEPCIONAL

    // Información utilizada cuando un pago electrónico
    // no dispone de una referencia de transacción.
    // Su autorización deberá ser validada por el backend.
    public record ConfirmacionSinReferencia(
        Boolean confirmaRecepcion,
        LocalDateTime fechaRecepcionPago,
        String motivoSinReferencia,
        String evidenciaExterna
    ) {
    }

    // CONSULTA DE PAGOS

    // Información financiera de un pago registrado.
    // No expone entidades JPA ni observaciones internas.
    public record PagoRegistrado(
        Long idPago,
        Long idPedido,
        Long idMetodoPago,
        String nombreMetodoPago,
        TipoMetodoPago tipoMetodoPago,
        EstadoRegistroPago estadoActual,
        BigDecimal valorPago,
        BigDecimal valorEfectivoEntregado,
        BigDecimal valorCambioEntregado,
        LocalDateTime fechaRecepcionPago,
        LocalDateTime fechaRegistro,
        LocalDateTime fechaConfirmacion
    ) {
    }

    // SALDOS DEL PEDIDO

    // Representa la situación financiera actual
    // de un pedido según sus pagos y devoluciones.
    public record Saldo(
        Long idPedido,
        BigDecimal totalPedido,
        BigDecimal totalPagosPendientes,
        BigDecimal totalPagosConfirmados,
        BigDecimal totalDevolucionesRealizadas,
        BigDecimal totalDevolucionesPendientes,
        BigDecimal valorNetoRecibido,
        BigDecimal saldoPendiente,
        BigDecimal excedentePorDevolver,
        EstadoPago estadoPago
    ) {
    }

    // RESULTADO FINANCIERO

    // Devuelve el pago registrado o confirmado
    // junto con la situación financiera actualizada.
    public record Resultado(
        PagoRegistrado pago,
        Saldo saldo
    ) {
    }

    // CONSULTA FINANCIERA DEL PEDIDO

    // Agrupa los pagos registrados y el saldo
    // correspondiente al pedido autorizado.
    public record Consulta(
        List<PagoRegistrado> pagos,
        Saldo saldo
    ) {

        // Protege la colección contra modificaciones
        // posteriores a la construcción de la respuesta.
        public Consulta {

            pagos = List.copyOf(pagos);
        }
    }

    // MÉTODOS DE PAGO DISPONIBLES

    // Información necesaria para seleccionar
    // un método de pago habilitado.
    public record MetodoDisponible(
        Long idMetodoPago,
        String nombre,
        TipoMetodoPago tipoMetodoPago,
        String nombreTitular,
        String identificadorReceptor,
        String instruccionesPago
    ) {
    }

    // ERRORES FINANCIEROS

    // Representa los errores controlados
    // durante las operaciones de pago.
    public record ErrorPago(
        String codigo,
        String mensaje
    ) {
    }
}