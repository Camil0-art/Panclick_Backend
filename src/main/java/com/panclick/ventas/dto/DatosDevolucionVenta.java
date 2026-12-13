package com.panclick.ventas.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import com.panclick.ventas.model.EstadoDevolucion;
import com.panclick.ventas.model.OrigenDevolucion;
import com.panclick.ventas.model.TipoMetodoPago;

// Define los datos utilizados durante la consulta
// y confirmación de devoluciones de ventas presenciales.
public final class DatosDevolucionVenta {

    // Impide crear instancias de la clase contenedora.
    private DatosDevolucionVenta() {
    }

    // CONFIRMACIÓN DE DEVOLUCIÓN

    // Recibe la confirmación del dinero efectivamente
    // devuelto y la información del método utilizado.
    public record Confirmacion(

        @NotNull
        Boolean confirmaDevolucion,

        @NotNull
        @Positive
        Long idMetodoPago,

        @Size(max = 150)
        String referenciaTransaccion,

        @Size(max = 500)
        String evidenciaDevolucion,

        @Size(max = 500)
        String motivoMetodoAlternativo,

        LocalDateTime fechaAceptacionMetodoAlternativo

    ) {
    }

    // DETALLE DE DEVOLUCIÓN

    // Representa una obligación económica registrada
    // sin exponer directamente las entidades JPA.
    public record Detalle(

        Long idDevolucion,

        Long idVenta,

        Long idPagoOriginal,

        EstadoDevolucion estadoActual,

        OrigenDevolucion origenDevolucion,

        BigDecimal valorDevolucion,

        String motivo,

        Long idMetodoPago,

        String nombreMetodoPago,

        TipoMetodoPago tipoMetodoPago,

        String referenciaTransaccion,

        LocalDateTime fechaRegistro,

        LocalDateTime fechaRealizacion

    ) {
    }

    // RESUMEN FINANCIERO

    // Diferencia el dinero recibido, las obligaciones
    // pendientes y las devoluciones efectivamente realizadas.
    public record Saldo(

        Long idVenta,

        BigDecimal totalVenta,

        BigDecimal totalPagosConfirmados,

        BigDecimal totalDevolucionesPendientes,

        BigDecimal totalDevolucionesRealizadas,

        BigDecimal valorNetoRecibido,

        BigDecimal importeSinObligacionRegistrada,

        boolean devolucionCompleta

    ) {
    }

    // RESULTADO DE CONFIRMACIÓN

    // Devuelve la devolución actualizada junto
    // con el nuevo resumen financiero de la venta.
    public record Resultado(

        Detalle devolucion,

        Saldo saldo

    ) {
    }

    // CONSULTA DE DEVOLUCIONES

    // Agrupa las devoluciones históricas y el saldo
    // financiero correspondiente a una venta.
    public record Consulta(

        Saldo saldo,

        List<Detalle> devoluciones

    ) {

        // Protege la colección de modificaciones externas.
        public Consulta {

            devoluciones = List.copyOf(devoluciones);
        }
    }
}