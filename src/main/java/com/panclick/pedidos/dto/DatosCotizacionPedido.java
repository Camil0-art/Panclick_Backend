package com.panclick.pedidos.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import com.panclick.pedidos.model.ModalidadEntrega;
import com.panclick.pedidos.model.TipoCotizacionPedido;

import com.panclick.pedidos.dto.DatosComercialesPedido.ResultadoComercial;

// Agrupa las estructuras utilizadas para generar,
// consultar y aceptar cotizaciones de pedidos.
public final class DatosCotizacionPedido {

    // Impide crear instancias de la clase contenedora.
    private DatosCotizacionPedido() {
    }

    // Datos de entrega proporcionados por el cliente.
    // No incluye tarifas, descuentos ni precios.
    public record SolicitudEntrega(
        ModalidadEntrega modalidadEntrega,
        Long idFranjaEntrega,
        LocalDate fechaEntrega,
        String nombreReceptor,
        String telefonoReceptor,
        String municipio,
        String barrio,
        String direccion,
        String referenciasEntrega,
        Long idMetodoPago
    ) {
    }

    // Condiciones de entrega recuperadas y validadas
    // por el backend durante la cotización.
    public record CondicionesEntrega(
        Long idConfiguracionEntrega,
        Long idFranjaEntrega,
        Long idHorario,
        ModalidadEntrega modalidadEntrega,
        LocalDate fechaEntrega,
        LocalTime horaInicio,
        LocalTime horaFin,
        String nombreReceptor,
        String telefonoReceptor,
        String municipio,
        String barrio,
        String direccion,
        String referenciasEntrega,
        Long idMetodoPago,
        String nombreMetodoPago
    ) {
    }

    // Conserva la información comercial calculada
    // exclusivamente por el servidor.
    public record ContenidoCotizacion(
        TipoCotizacionPedido tipo,
        Long idUsuario,
        Long idCarrito,
        Long idPedido,
        Map<Long, Integer> cantidades,
        CondicionesEntrega entrega,
        ResultadoComercial resultadoComercial,
        List<Long> identificadoresDetallesHistoricos
    ) {

        // Evita modificaciones posteriores de las
        // colecciones utilizadas en la cotización.
        public ContenidoCotizacion {

            cantidades = Map.copyOf(cantidades);

            identificadoresDetallesHistoricos =
                List.copyOf(
                    identificadoresDetallesHistoricos
                );
        }
    }

    // Representa una cotización temporal generada
    // y almacenada por el servidor.
    public record CotizacionEmitida(
        String identificador,
        Instant fechaEmision,
        Instant fechaExpiracion,
        ContenidoCotizacion contenido
    ) {
    }

    // Datos enviados por el cliente cuando acepta
    // una cotización previamente presentada.
    public record SolicitudConfirmacion(
        String identificadorCotizacion,
        Boolean aceptaCondiciones
    ) {
    }

    // Identifica una cotización reservada temporalmente
    // por una operación de confirmación en curso.
    public record ReservaCotizacion(
        String identificadorCotizacion,
        String identificadorReserva,
        ContenidoCotizacion contenido
    ) {
    }
}