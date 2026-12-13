package com.panclick.reportes.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

// Contratos de datos utilizados por los reportes administrativos.
public final class DatosReporte {

    // Impide crear instancias de la clase contenedora.
    private DatosReporte() {
    }

    // FORMATOS DE EXPORTACION

    public enum Formato {
        PDF,
        XLSX
    }

    // TIPOS DE PERIODO

    public enum TipoPeriodo {
        DIARIO,
        SEMANAL,
        MENSUAL,
        PERSONALIZADO
    }

    // Periodo solicitado para generar el reporte.
    public record Periodo(
            TipoPeriodo tipo,
            LocalDate fechaInicial,
            LocalDate fechaFinal
    ) {
    }

    // Información comercial de una venta.
    public record VentaReportada(
            Long idVenta,
            Long idPedido,
            String tipoVenta,
            String estadoVenta,
            LocalDateTime fechaVenta,
            BigDecimal subtotal,
            BigDecimal descuentos,
            BigDecimal tarifaEntrega,
            BigDecimal totalVenta
    ) {
    }

    // Información de los pagos confirmados.
    public record PagoReportado(
            Long idPago,
            Long idPedido,
            Long idVenta,
            String metodoPago,
            LocalDateTime fechaConfirmacion,
            BigDecimal valorConfirmado
    ) {
    }

    // Información de las devoluciones realizadas.
    public record DevolucionReportada(
            Long idDevolucion,
            Long idPagoOriginal,
            Long idPedido,
            Long idVenta,
            String metodoDevolucion,
            LocalDateTime fechaRealizacion,
            BigDecimal valorDevuelto
    ) {
    }

    // Información de las anulaciones comerciales.
    public record AnulacionReportada(
            Long idVenta,
            Long idPedido,
            LocalDateTime fechaAnulacion,
            String motivo,
            BigDecimal valorAnulado
    ) {
    }

    // Resumen de ventas, recaudos y devoluciones.
    // Los ingresos comerciales y los movimientos
    // de dinero se presentan por separado.
    public record ResumenComercial(
            long cantidadVentasValidas,
            long cantidadVentasPresenciales,
            long cantidadVentasPorPedido,
            long cantidadVentasAnuladas,
            BigDecimal subtotalProductos,
            BigDecimal totalDescuentos,
            BigDecimal totalDomicilios,
            BigDecimal totalVentasValidas,
            BigDecimal totalPagosConfirmados,
            BigDecimal totalDevolucionesRealizadas,
            BigDecimal recaudoNeto
    ) {
    }

    // Resultado completo de la consulta administrativa.
    public record Reporte(
            Periodo periodo,
            LocalDateTime fechaGeneracion,
            String moneda,
            String zonaHoraria,
            ResumenComercial resumen,
            List<VentaReportada> ventas,
            List<PagoReportado> pagos,
            List<DevolucionReportada> devoluciones,
            List<AnulacionReportada> anulaciones
    ) {
    }
}