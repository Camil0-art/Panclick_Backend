package com.panclick.ventas.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import com.panclick.ventas.model.EstadoVenta;
import com.panclick.ventas.model.TipoAnulacionVenta;

// Define los datos necesarios para solicitar
// y consultar una anulación comercial.
public final class DatosAnulacionVenta {

    // Impide crear instancias de la clase contenedora.
    private DatosAnulacionVenta() {
    }

    // PRODUCTOS RECUPERABLES

    // Identifica las unidades físicamente recuperadas
    // que pueden reincorporarse al inventario.
    public record ProductoRecuperable(

        @NotNull
        @Positive
        Long idProducto,

        @NotNull
        @Positive
        Integer cantidad

    ) {
    }

    // SOLICITUD DE ANULACIÓN

    // Recibe la justificación administrativa y las
    // cantidades aptas para regresar al inventario.
    public record Solicitud(

        @NotNull
        TipoAnulacionVenta tipoAnulacion,

        @NotBlank
        @Size(max = 500)
        String motivo,

        @NotNull
        List<@NotNull @Valid ProductoRecuperable>
            productosRecuperables

    ) {
    }

    // RESULTADO DE LA ANULACIÓN

    // Devuelve el resultado comercial y las obligaciones
    // económicas pendientes, sin afirmar que el dinero
    // ya fue devuelto al cliente.
    public record Resultado(

        Long idVenta,

        EstadoVenta estadoActual,

        TipoAnulacionVenta tipoAnulacion,

        String motivo,

        Long idUsuarioQueAnula,

        LocalDateTime fechaAnulacion,

        BigDecimal totalVenta,

        BigDecimal totalDevolucionesPendientes,

        BigDecimal totalDevolucionesRealizadas,

        boolean comprobanteAnulado,

        List<ProductoRecuperable>
            productosRestituidos

    ) {

        // Protege la colección incluida en la respuesta.
        public Resultado {

            productosRestituidos =
                List.copyOf(productosRestituidos);
        }
    }
}