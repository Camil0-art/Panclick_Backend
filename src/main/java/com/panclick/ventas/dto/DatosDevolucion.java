package com.panclick.ventas.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.panclick.ventas.model.EstadoDevolucion;
import com.panclick.ventas.model.OrigenDevolucion;
import com.panclick.ventas.model.TipoMetodoPago;

// Agrupa los datos utilizados para registrar,
// confirmar y consultar devoluciones económicas.
public final class DatosDevolucion {

    // Impide crear instancias de la clase contenedora.
    private DatosDevolucion() {
    }

    // REGISTRO DE DEVOLUCIONES

    // Identifica el pago original y el importe
    // que debe devolverse al cliente.
    public record Registro(
        Long idPagoOriginal,
        BigDecimal valorDevolucion,
        OrigenDevolucion origenDevolucion,
        String motivo
    ) {
    }

    // CONFIRMACIÓN DE DEVOLUCIONES

    // Contiene la información necesaria para confirmar
    // que el dinero fue efectivamente devuelto.
    public record Confirmacion(
        Boolean confirmaDevolucion,
        Long idMetodoPago,
        String referenciaTransaccion,
        String evidenciaDevolucion,
        String motivoMetodoAlternativo,
        LocalDateTime fechaAceptacionMetodoAlternativo
    ) {
    }

    // CONSULTA DE DEVOLUCIONES

    // Representa la información económica de una
    // devolución sin exponer directamente entidades JPA.
    public record DevolucionRegistrada(
        Long idDevolucion,
        Long idPedido,
        Long idPagoOriginal,
        Long idMetodoPago,
        EstadoDevolucion estadoActual,
        OrigenDevolucion origenDevolucion,
        BigDecimal valorDevolucion,
        String motivo,
        String nombreMetodoPago,
        TipoMetodoPago tipoMetodoPago,
        LocalDateTime fechaRegistro,
        LocalDateTime fechaRealizacion
    ) {
    }

    // DISPONIBILIDAD POR PAGO ORIGINAL

    // Identifica cuánto dinero de un pago confirmado
    // todavía puede utilizarse para nuevas devoluciones.
    public record DisponiblePorPago(
        Long idPago,
        BigDecimal valorPago,
        BigDecimal devolucionesRealizadas,
        BigDecimal devolucionesPendientes,
        BigDecimal disponibleParaDevolver
    ) {
    }

    // RESULTADO DE UNA OPERACIÓN

    // Devuelve la devolución y el saldo actualizado
    // después de completar una operación financiera.
    public record Resultado(
        DevolucionRegistrada devolucion,
        DatosPago.Saldo saldo
    ) {
    }

    // CONSULTA GENERAL

    // Agrupa las devoluciones del pedido y la
    // situación económica correspondiente.
    public record Consulta(
        List<DevolucionRegistrada> devoluciones,
        List<DisponiblePorPago> pagosConfirmados,
        DatosPago.Saldo saldo
    ) {

        // Protege las colecciones contra modificaciones.
        public Consulta {

            devoluciones = List.copyOf(devoluciones);

            pagosConfirmados =
                List.copyOf(pagosConfirmados);
        }
    }
}