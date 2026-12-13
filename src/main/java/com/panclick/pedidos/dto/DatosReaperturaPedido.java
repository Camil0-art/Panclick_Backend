package com.panclick.pedidos.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.validation.constraints.*;

import com.panclick.catalogo.dto.DatosCatalogo.Entrada;
import com.panclick.pedidos.model.EstadoPedido;
import com.panclick.ventas.model.EstadoPago;

// Define los contratos utilizados durante
// la reapertura administrativa de pedidos cancelados.
//
// La reapertura requiere revalidar inventario,
// disponibilidad de entrega y situación financiera.
public final class DatosReaperturaPedido {

    // Impide crear instancias de la clase contenedora.
    private DatosReaperturaPedido() {
    }

    // SOLICITUD DE REAPERTURA

    // Exige una justificación administrativa
    // y una confirmación expresa de la operación.
    //
    // El frontend no puede establecer directamente
    // los importes, las existencias ni el estado financiero.
    public record Solicitud(

        @NotBlank
        @Size(max = 500)
        String motivo,

        @NotNull
        @AssertTrue
        Boolean confirmaReapertura

    ) implements Entrada {
    }

    // RESULTADO DE LA REAPERTURA

    // Informa el estado operativo y financiero
    // obtenido después de completar la transacción.
    public record Resultado(

        Long idPedido,

        EstadoPedido estadoAnterior,

        EstadoPedido estadoActual,

        EstadoPago estadoPago,

        BigDecimal totalPedido,

        BigDecimal valorNetoRecibido,

        BigDecimal saldoPendiente,

        BigDecimal devolucionesPendientes,

        LocalDateTime fechaReapertura

    ) {
    }
}