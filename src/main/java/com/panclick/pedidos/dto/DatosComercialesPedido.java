package com.panclick.pedidos.dto;

import java.math.BigDecimal;
import java.util.List;

import com.panclick.configuracion.dto.DatosTributarios;
import com.panclick.configuracion.model.ClasificacionTributaria;

// Agrupa las estructuras internas utilizadas para calcular
// los importes comerciales de pedidos y ventas.
public final class DatosComercialesPedido {

    // Impide crear instancias de la clase contenedora.
    private DatosComercialesPedido() {
    }

    // Identifica el origen del precio de las unidades.
    public enum OrigenPrecio {

        HISTORICO,
        VIGENTE
    }

    // Representa una línea comercial antes de aplicar descuentos.
    // Conserva la identidad y el nombre de la categoría
    // correspondiente a las condiciones comerciales de la línea.
    public record LineaBase(
        Long idLinea,
        Long idDetalleHistorico,
        Long idProducto,
        Long idCategoria,
        Long idConfiguracionTributaria,
        String nombreProducto,
        String nombreCategoria,
        Integer cantidad,
        BigDecimal precioUnitario,
        OrigenPrecio origenPrecio,
        ClasificacionTributaria clasificacionHistorica,
        BigDecimal porcentajeHistorico
    ) {
    }

    // Representa las unidades beneficiadas de una línea
    // dentro de un grupo promocional específico.
    public record AsignacionGrupo(
        Long idLinea,
        Long idProducto,
        Integer cantidadUnidades,
        BigDecimal precioUnitarioOriginal,
        BigDecimal subtotalOriginal,
        BigDecimal descuentoAsignado,
        BigDecimal totalConDescuento
    ) {
    }

    // Conserva individualmente la composición de cada grupo.
    public record GrupoPromocional(
        Integer numeroGrupo,
        Integer cantidadUnidades,
        BigDecimal subtotalOriginal,
        BigDecimal descuento,
        BigDecimal totalConDescuento,
        List<AsignacionGrupo> asignaciones
    ) {

        // Protege las asignaciones contra modificaciones posteriores.
        public GrupoPromocional {
            asignaciones = List.copyOf(asignaciones);
        }
    }

    // Conserva las condiciones y los grupos de una promoción.
    public record PromocionCalculada(
        Long idPromocion,
        String nombrePromocion,
        Integer prioridad,
        Integer cantidadRequerida,
        BigDecimal precioUnitarioOriginal,
        BigDecimal precioPromocional,
        Integer cantidadGrupos,
        Integer cantidadUnidadesBeneficiadas,
        BigDecimal subtotalSinPromocion,
        BigDecimal descuentoTotal,
        BigDecimal totalConPromocion,
        List<GrupoPromocional> grupos
    ) {

        // Conserva una copia inmutable de los grupos promocionales.
        public PromocionCalculada {
            grupos = List.copyOf(grupos);
        }
    }

    // Representa el resultado de aplicar las promociones
    // a las líneas comerciales de una operación.
    public record ResultadoPromociones(
        BigDecimal subtotalProductos,
        BigDecimal totalDescuentos,
        BigDecimal subtotalConDescuentos,
        List<PromocionCalculada> promociones
    ) {

        // Protege las promociones calculadas.
        public ResultadoPromociones {
            promociones = List.copyOf(promociones);
        }
    }

    // Representa una línea con sus importes definitivos
    // y su correspondiente desglose tributario.
    public record LineaCalculada(
        LineaBase linea,
        BigDecimal subtotal,
        BigDecimal descuentoAplicado,
        BigDecimal totalDetalle,
        DatosTributarios.Desglose tributacion
    ) {
    }

    // Representa los importes completos de una operación.
    // Se utiliza como resultado interno para las cotizaciones.
    public record ResultadoComercial(
        List<LineaCalculada> lineas,
        List<PromocionCalculada> promociones,
        BigDecimal subtotalProductos,
        BigDecimal totalDescuentos,
        BigDecimal subtotalConDescuentos,
        BigDecimal tarifaEntrega,
        DatosTributarios.Desglose tributacionEntrega,
        DatosTributarios.Totales totalesTributarios,
        BigDecimal totalOperacion
    ) {

        // Evita modificaciones posteriores de las condiciones
        // comerciales almacenadas en una cotización.
        public ResultadoComercial {
            lineas = List.copyOf(lineas);
            promociones = List.copyOf(promociones);
        }
    }
}