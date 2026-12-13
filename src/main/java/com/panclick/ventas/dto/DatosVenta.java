package com.panclick.ventas.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.panclick.ventas.model.EstadoVenta;
import com.panclick.ventas.model.TipoVenta;
import com.panclick.configuracion.model.ClasificacionTributaria;

// Agrupa los datos utilizados para representar
// las ventas realizadas en Panclick.
public final class DatosVenta {

    // Impide crear instancias de la clase contenedora.
    private DatosVenta() {
    }

    // RESUMEN DE VENTA

    // Representa los valores comerciales históricos
    // de una venta registrada.
    public record Resumen(
        Long idVenta,
        Long idPedido,
        Long idUsuarioCliente,
        Long idUsuarioResponsable,
        Long idVentaAnterior,
        TipoVenta tipoVenta,
        EstadoVenta estadoActual,
        BigDecimal subtotalProductos,
        BigDecimal totalDescuentos,
        BigDecimal tarifaEntrega,
        BigDecimal totalBaseGravada,
        BigDecimal totalBaseExenta,
        BigDecimal totalBaseExcluida,
        BigDecimal totalImpuestos,
        BigDecimal totalVenta,
        LocalDateTime fechaVenta
    ) {
    }

    // DETALLE DE PRODUCTOS

    // Conserva las condiciones comerciales y tributarias
    // aplicadas a cada producto vendido.
    public record Detalle(
        Long idDetalleVenta,
        Long idProducto,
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

    // DETALLE DE GRUPOS PROMOCIONALES

    // Identifica las unidades que participaron
    // en un grupo específico de una promoción.
    public record GrupoPromocional(
        Integer numeroGrupo,
        Long idDetalleVenta,
        Integer cantidadUnidades,
        BigDecimal precioUnitarioOriginal,
        BigDecimal subtotalOriginal,
        BigDecimal descuentoAsignado,
        BigDecimal totalConDescuento
    ) {
    }

    // PROMOCIONES APLICADAS

    // Representa las condiciones históricas
    // de una promoción utilizada durante la venta.
    public record PromocionAplicada(
        Long idPromocionAplicadaVenta,
        Long idPromocion,
        String nombrePromocion,
        Integer cantidadRequerida,
        Integer cantidadGrupos,
        Integer cantidadUnidadesBeneficiadas,
        BigDecimal precioUnitarioOriginal,
        BigDecimal precioPromocional,
        BigDecimal subtotalSinPromocion,
        BigDecimal totalConPromocion,
        BigDecimal descuentoTotal,
        List<GrupoPromocional> grupos
    ) {

        // Protege los grupos contra modificaciones.
        public PromocionAplicada {

            grupos = List.copyOf(grupos);
        }
    }

    // INFORMACIÓN COMPLETA DE LA VENTA

    // Agrupa el encabezado, los productos vendidos
    // y las promociones aplicadas.
    public record Consulta(
        Resumen venta,
        List<Detalle> detalles,
        List<PromocionAplicada> promociones
    ) {

        // Protege las colecciones de la respuesta.
        public Consulta {

            detalles = List.copyOf(detalles);

            promociones = List.copyOf(promociones);
        }
    }
}