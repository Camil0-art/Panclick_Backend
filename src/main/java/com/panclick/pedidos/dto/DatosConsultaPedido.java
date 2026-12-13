package com.panclick.pedidos.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.LocalDateTime;
import java.util.List;

import com.panclick.pedidos.model.EstadoPedido;
import com.panclick.pedidos.model.ModalidadEntrega;
import com.panclick.pedidos.model.TipoCambioEstadoPedido;

import com.panclick.ventas.model.EstadoPago;

import com.panclick.configuracion.model.ClasificacionTributaria;

// Agrupa los datos enviados al frontend durante
// las consultas de pedidos.
public final class DatosConsultaPedido {

    // Impide crear instancias de la clase contenedora.
    private DatosConsultaPedido() {
    }

    // Información resumida de un pedido.
    // Se utiliza en los listados de pedidos.
    public record Resumen(
        Long idPedido,
        EstadoPedido estadoPedido,
        EstadoPago estadoPago,
        ModalidadEntrega modalidadEntrega,
        LocalDate fechaEntrega,
        LocalTime horaInicioEntrega,
        LocalTime horaFinEntrega,
        BigDecimal totalPedido,
        LocalDateTime fechaCreacion
    ) {
    }

    // Información necesaria para entregar el pedido.
    public record Entrega(
        ModalidadEntrega modalidad,
        LocalDate fechaEntrega,
        LocalTime horaInicio,
        LocalTime horaFin,
        String nombreReceptor,
        String telefonoReceptor,
        String municipio,
        String barrio,
        String direccion,
        String referenciasEntrega
    ) {
    }

    // Identificación del método de pago seleccionado.
    // No representa una confirmación de pago.
    public record MetodoSeleccionado(
        Long idMetodoPago,
        String nombre
    ) {
    }

    // Información comercial histórica de un producto.
    // El identificador y el nombre de la categoría corresponden
    // a la línea registrada, no a la categoría actual del catálogo.
    public record ProductoPedido(
        Long idDetallePedido,
        Long idProducto,
        Long idCategoria,
        String nombreProducto,
        String nombreCategoria,
        Integer cantidad,
        BigDecimal precioUnitario,
        BigDecimal subtotal,
        BigDecimal descuentoAplicado,
        ClasificacionTributaria clasificacionTributaria,
        BigDecimal porcentajeImpuesto,
        BigDecimal baseTributaria,
        BigDecimal valorImpuesto,
        BigDecimal totalDetalle
    ) {
    }

    // Información histórica de una promoción aplicada.
    public record PromocionPedido(
        Long idPromocionAplicada,
        Long idPromocion,
        String nombrePromocion,
        Integer cantidadRequerida,
        Integer cantidadGrupos,
        Integer cantidadUnidadesBeneficiadas,
        BigDecimal precioUnitarioOriginal,
        BigDecimal precioPromocional,
        BigDecimal subtotalSinPromocion,
        BigDecimal descuentoTotal,
        BigDecimal totalConPromocion
    ) {
    }

    // Consolidación de los importes históricos del pedido.
    public record Importes(
        BigDecimal subtotalProductos,
        BigDecimal totalDescuentos,
        BigDecimal subtotalConDescuentos,
        BigDecimal tarifaEntrega,
        BigDecimal totalBaseGravada,
        BigDecimal totalBaseExenta,
        BigDecimal totalBaseExcluida,
        BigDecimal totalImpuestos,
        BigDecimal totalPedido
    ) {
    }

    // Información completa de un pedido autorizado.
    // Incluye las líneas y promociones de su composición vigente.
    public record Detalle(
        Resumen resumen,
        Entrega entrega,
        MetodoSeleccionado metodoPago,
        Importes importes,
        List<ProductoPedido> productos,
        List<PromocionPedido> promociones,
        LocalDateTime fechaInicioPreparacion,
        LocalDateTime fechaEntregaReal,
        LocalDateTime fechaCancelacion
    ) {

        // Protege las colecciones contra modificaciones
        // posteriores a la construcción de la respuesta.
        public Detalle {

            productos = List.copyOf(productos);

            promociones = List.copyOf(promociones);
        }
    }

    // Información de una transición del pedido.
    // No expone observaciones internas del personal.
    public record CambioEstado(
        Long idHistorialEstado,
        EstadoPedido estadoAnterior,
        EstadoPedido estadoNuevo,
        TipoCambioEstadoPedido tipoCambio,
        LocalDateTime fechaCambio
    ) {
    }

    // Respuesta paginada de los listados de pedidos.
    public record PaginaPedidos(
        List<Resumen> pedidos,
        Integer pagina,
        Integer limite,
        Long totalElementos,
        Integer totalPaginas,
        Boolean tieneSiguiente
    ) {

        // Conserva una copia inmutable de los resultados.
        public PaginaPedidos {

            pedidos = List.copyOf(pedidos);
        }
    }

    // Respuesta enviada después de confirmar
    // correctamente una cotización.
    public record Confirmacion(
        Long idPedido,
        EstadoPedido estadoPedido
    ) {
    }

    // Estructura utilizada para informar errores
    // sin revelar información interna del backend.
    public record ErrorPedido(
        String codigo,
        String mensaje
    ) {
    }
}