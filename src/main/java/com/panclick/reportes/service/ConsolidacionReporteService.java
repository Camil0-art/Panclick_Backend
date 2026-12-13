package com.panclick.reportes.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.function.Function;

import org.springframework.stereotype.Service;

import com.panclick.reportes.dto.DatosReporte.*;
import com.panclick.ventas.model.Venta;
import com.panclick.ventas.model.Pago;
import com.panclick.ventas.model.Devolucion;
import com.panclick.ventas.model.TipoVenta;

// Transforma los resultados comerciales en datos
// adecuados para los reportes administrativos.
@Service
public class ConsolidacionReporteService {

    // TRANSFORMACION DE VENTAS

    // Convierte una venta persistente en un DTO,
    // sin exponer información personal del cliente.
    public VentaReportada convertirVenta(Venta venta) {

        return new VentaReportada(
                venta.getIdVenta(),

                venta.getPedido() != null
                        ? venta.getPedido().getIdPedido()
                        : null,

                venta.getTipoVenta().name(),
                venta.getEstadoActual().name(),
                venta.getFechaVenta(),
                venta.getSubtotalProductos(),
                venta.getTotalDescuentos(),
                venta.getTarifaEntrega(),
                venta.getTotalVenta()
        );
    }

    // TRANSFORMACION DE PAGOS

    // Conserva el nombre histórico del método
    // utilizado para confirmar el pago.
    public PagoReportado convertirPago(Pago pago) {

        return new PagoReportado(
                pago.getIdPago(),

                pago.getPedido() != null
                        ? pago.getPedido().getIdPedido()
                        : null,

                pago.getVenta() != null
                        ? pago.getVenta().getIdVenta()
                        : null,

                pago.getNombreMetodoPago(),
                pago.getFechaConfirmacion(),
                pago.getValorPago()
        );
    }

    // TRANSFORMACION DE DEVOLUCIONES

    // Conserva la relación con el pago original
    // y el método utilizado para devolver el dinero.
    public DevolucionReportada convertirDevolucion(
            Devolucion devolucion) {

        return new DevolucionReportada(
                devolucion.getIdDevolucion(),

                devolucion.getPagoOriginal().getIdPago(),

                devolucion.getPedido() != null
                        ? devolucion.getPedido().getIdPedido()
                        : null,

                devolucion.getVenta() != null
                        ? devolucion.getVenta().getIdVenta()
                        : null,

                devolucion.getNombreMetodoPago(),
                devolucion.getFechaRealizacion(),
                devolucion.getValorDevolucion()
        );
    }

    // TRANSFORMACION DE ANULACIONES

    // Conserva la información comercial necesaria
    // para identificar una venta anulada.
    public AnulacionReportada convertirAnulacion(
            Venta venta) {

        return new AnulacionReportada(
                venta.getIdVenta(),

                venta.getPedido() != null
                        ? venta.getPedido().getIdPedido()
                        : null,

                venta.getFechaAnulacion(),
                venta.getMotivoAnulacion(),
                venta.getTotalVenta()
        );
    }

    // CONSOLIDACION COMERCIAL

    // Calcula los indicadores generales del reporte.
    public ResumenComercial consolidar(
            List<VentaReportada> ventas,
            List<PagoReportado> pagos,
            List<DevolucionReportada> devoluciones,
            List<AnulacionReportada> anulaciones) {

        // Cantidad de ventas comerciales válidas.
        long cantidadVentas = ventas.size();

        // Ventas realizadas en el establecimiento.
        long cantidadPresenciales = ventas.stream()
                .filter(venta ->
                        TipoVenta.PRESENCIAL.name()
                                .equals(venta.tipoVenta()))
                .count();

        // Ventas originadas por pedidos en línea.
        long cantidadPorPedido = ventas.stream()
                .filter(venta ->
                        TipoVenta.EN_LINEA.name()
                                .equals(venta.tipoVenta()))
                .count();

        // Cantidad de anulaciones del periodo.
        long cantidadAnuladas = anulaciones.size();

        // Valor de los productos antes de descuentos.
        BigDecimal subtotalProductos = sumar(
                ventas,
                VentaReportada::subtotal
        );

        // Descuentos aplicados a las ventas válidas.
        BigDecimal totalDescuentos = sumar(
                ventas,
                VentaReportada::descuentos
        );

        // Tarifas de domicilio cobradas.
        BigDecimal totalDomicilios = sumar(
                ventas,
                VentaReportada::tarifaEntrega
        );

        // Valor comercial de las ventas válidas.
        BigDecimal totalVentas = sumar(
                ventas,
                VentaReportada::totalVenta
        );

        // Dinero confirmado durante el periodo.
        BigDecimal totalPagos = sumar(
                pagos,
                PagoReportado::valorConfirmado
        );

        // Dinero efectivamente devuelto.
        BigDecimal totalDevoluciones = sumar(
                devoluciones,
                DevolucionReportada::valorDevuelto
        );

        // El recaudo neto representa el movimiento
        // efectivo de dinero durante el periodo.
        //
        // Puede ser negativo cuando las devoluciones
        // superan los pagos confirmados.
        BigDecimal recaudoNeto =
                totalPagos.subtract(totalDevoluciones);

        // Verifica la consistencia de los importes
        // comerciales obtenidos de las ventas.
        BigDecimal totalEsperado = subtotalProductos
                .subtract(totalDescuentos)
                .add(totalDomicilios);

        if (totalEsperado.compareTo(totalVentas) != 0) {

            throw new IllegalStateException(
                    "Los importes comerciales del reporte "
                    + "no coinciden con las ventas registradas"
            );
        }

        return new ResumenComercial(
                cantidadVentas,
                cantidadPresenciales,
                cantidadPorPedido,
                cantidadAnuladas,
                subtotalProductos,
                totalDescuentos,
                totalDomicilios,
                totalVentas,
                totalPagos,
                totalDevoluciones,
                recaudoNeto
        );
    }

    // SUMA DE IMPORTES

    // Método genérico para sumar valores monetarios
    // de diferentes contratos de datos.
    //
    // Una lista vacía produce un importe de cero.
    private <T> BigDecimal sumar(
            List<T> registros,
            Function<T, BigDecimal> obtenerValor) {

        return registros.stream()
                .map(obtenerValor)
                .reduce(
                        BigDecimal.ZERO,
                        BigDecimal::add
                );
    }
}