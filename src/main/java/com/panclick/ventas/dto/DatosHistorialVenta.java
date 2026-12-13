package com.panclick.ventas.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.panclick.ventas.model.EstadoVenta;
import com.panclick.ventas.model.TipoVenta;
import com.panclick.ventas.model.TipoCambioEstadoVenta;
import com.panclick.ventas.model.RolResponsableComercial;

// Define los datos utilizados para consultar
// la trazabilidad histórica de las ventas.
public final class DatosHistorialVenta {

    // Impide crear instancias de la clase contenedora.
    private DatosHistorialVenta() {
    }

    // CAMBIO HISTÓRICO

    // Representa una operación realizada durante
    // el ciclo de vida comercial de una venta.
    public record Cambio(

        Long idHistorialEstadoVenta,

        EstadoVenta estadoAnterior,

        EstadoVenta estadoNuevo,

        TipoCambioEstadoVenta tipoCambio,

        Long idUsuarioResponsable,

        RolResponsableComercial rolResponsable,

        Long idVentaAnterior,

        String motivo,

        String observacionesInternas,

        LocalDateTime fechaCambio

    ) {
    }

    // CONSULTA DEL HISTORIAL

    // Agrupa la información general de la venta
    // y sus cambios históricos ordenados.
    public record Consulta(

        Long idVenta,

        Long idPedido,

        TipoVenta tipoVenta,

        EstadoVenta estadoActual,

        Long idVentaAnterior,

        LocalDateTime fechaVenta,

        LocalDateTime fechaAnulacion,

        List<Cambio> cambios

    ) {

        // Protege la colección de cambios históricos.
        public Consulta {

            cambios = List.copyOf(cambios);
        }
    }
}