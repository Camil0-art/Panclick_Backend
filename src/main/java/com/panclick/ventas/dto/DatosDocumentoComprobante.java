package com.panclick.ventas.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.panclick.configuracion.model.ClasificacionTributaria;
import com.panclick.ventas.model.TipoVenta;
import com.panclick.ventas.model.TipoMetodoPago;

// Define la información histórica necesaria
// para construir el PDF de un comprobante comercial.
//
// Conserva los productos, precios, promociones,
// impuestos, pagos y devoluciones de la operación.
//
// No expone entidades JPA ni información financiera
// privada, como referencias bancarias o evidencias.
public final class DatosDocumentoComprobante {

    // Impide crear instancias de la clase contenedora.
    private DatosDocumentoComprobante() {
    }

    // DETALLE DE PRODUCTOS

    // Conserva los valores originales de cada
    // producto incluido en la venta.
    public record ProductoVendido(

        String nombreProducto,

        String nombreCategoria,

        Integer cantidad,

        BigDecimal precioUnitario,

        BigDecimal subtotal,

        BigDecimal descuento,

        ClasificacionTributaria clasificacionTributaria,

        BigDecimal porcentajeImpuesto,

        BigDecimal baseTributaria,

        BigDecimal valorImpuesto,

        BigDecimal total

    ) {
    }

    // INFORMACIÓN DE PAGOS

    // Conserva los métodos y valores confirmados
    // sin exponer referencias bancarias privadas.
    //
    // El valor del pago representa el importe
    // originalmente confirmado por el negocio.
    public record PagoConfirmado(

        String nombreMetodoPago,

        TipoMetodoPago tipoMetodoPago,

        BigDecimal valorPago,

        BigDecimal valorEfectivoEntregado,

        BigDecimal valorCambioEntregado

    ) {
    }

    // INFORMACIÓN DE DEVOLUCIONES

    // Representa las devoluciones efectivamente
    // realizadas durante la operación comercial.
    //
    // Las devoluciones pendientes no se incluyen
    // como dinero efectivamente devuelto.
    //
    // No contiene referencias bancarias, evidencias
    // ni datos personales de los responsables.
    public record DevolucionRealizada(

        BigDecimal valorDevolucion

    ) {

        // Comprueba que el importe devuelto sea válido.
        public DevolucionRealizada {

            if (valorDevolucion == null
                    || valorDevolucion.signum() <= 0) {

                throw new IllegalArgumentException(
                    "El valor de la devolución debe "
                    + "ser mayor que cero"
                );
            }
        }
    }

    // CONCILIACIÓN FINANCIERA

    // Agrupa los importes económicos definitivos
    // utilizados para construir el comprobante.
    //
    // El valor neto recibido corresponde al total
    // confirmado menos las devoluciones realizadas.
    public record ConciliacionFinanciera(

        BigDecimal totalPagosConfirmados,

        BigDecimal totalDevolucionesRealizadas,

        BigDecimal valorNetoRecibido

    ) {

        // Comprueba la consistencia matemática
        // de los valores financieros.
        public ConciliacionFinanciera {

            if (totalPagosConfirmados == null
                    || totalDevolucionesRealizadas == null
                    || valorNetoRecibido == null) {

                throw new IllegalArgumentException(
                    "Los importes financieros son obligatorios"
                );
            }

            if (totalPagosConfirmados.signum() < 0
                    || totalDevolucionesRealizadas.signum() < 0
                    || valorNetoRecibido.signum() < 0) {

                throw new IllegalArgumentException(
                    "Los importes financieros "
                    + "no pueden ser negativos"
                );
            }

            if (totalDevolucionesRealizadas.compareTo(
                    totalPagosConfirmados) > 0) {

                throw new IllegalArgumentException(
                    "Las devoluciones superan "
                    + "los pagos confirmados"
                );
            }

            BigDecimal valorCalculado =
                totalPagosConfirmados.subtract(
                    totalDevolucionesRealizadas
                );

            if (valorCalculado.compareTo(
                    valorNetoRecibido) != 0) {

                throw new IllegalArgumentException(
                    "El valor neto recibido "
                    + "presenta inconsistencias"
                );
            }
        }
    }

    // INFORMACIÓN TRIBUTARIA

    // Agrupa los valores tributarios históricos
    // registrados durante la operación comercial.
    //
    // Permite identificar documentos de prueba
    // con clasificaciones pendientes de validación.
    public record Tributacion(

        BigDecimal totalBaseGravada,

        BigDecimal totalBaseExenta,

        BigDecimal totalBaseExcluida,

        BigDecimal totalImpuestos,

        boolean pendienteValidacion

    ) {
    }

    // DOCUMENTO COMERCIAL

    // Contiene toda la información necesaria para
    // generar el comprobante sin consultar nuevamente
    // los precios actuales del catálogo.
    //
    // Incluye los pagos originales, las devoluciones
    // realizadas y la conciliación financiera definitiva.
    public record Documento(

        Long idComprobante,

        Long idVenta,

        Long idPedido,

        String numeroComprobante,

        TipoVenta tipoVenta,

        LocalDateTime fechaVenta,

        List<ProductoVendido> productos,

        List<PagoConfirmado> pagos,

        List<DevolucionRealizada> devoluciones,

        BigDecimal subtotalProductos,

        BigDecimal totalDescuentos,

        BigDecimal tarifaEntrega,

        Tributacion tributacion,

        ConciliacionFinanciera conciliacionFinanciera,

        BigDecimal totalVenta

    ) {

        // Protege las colecciones frente a cambios
        // posteriores durante la generación del PDF.
        //
        // Comprueba que los valores financieros
        // coincidan con los registros suministrados.
        public Documento {

            if (productos == null || productos.isEmpty()) {

                throw new IllegalArgumentException(
                    "El comprobante debe contener productos"
                );
            }

            if (pagos == null || pagos.isEmpty()) {

                throw new IllegalArgumentException(
                    "El comprobante debe contener "
                    + "pagos confirmados"
                );
            }

            if (devoluciones == null) {

                throw new IllegalArgumentException(
                    "La colección de devoluciones "
                    + "es obligatoria"
                );
            }

            if (tributacion == null) {

                throw new IllegalArgumentException(
                    "La información tributaria es obligatoria"
                );
            }

            if (conciliacionFinanciera == null) {

                throw new IllegalArgumentException(
                    "La conciliación financiera es obligatoria"
                );
            }

            if (totalVenta == null
                    || totalVenta.signum() <= 0) {

                throw new IllegalArgumentException(
                    "El total de la venta no es válido"
                );
            }

            // Crea copias inmutables de las colecciones.
            productos = List.copyOf(productos);

            pagos = List.copyOf(pagos);

            devoluciones = List.copyOf(devoluciones);

            // Calcula los pagos incluidos en el documento.
            BigDecimal totalPagos = BigDecimal.ZERO;

            for (PagoConfirmado pago : pagos) {

                if (pago.valorPago() == null
                        || pago.valorPago().signum() <= 0) {

                    throw new IllegalArgumentException(
                        "Existe un pago confirmado "
                        + "con un importe inválido"
                    );
                }

                totalPagos = totalPagos.add(
                    pago.valorPago()
                );
            }

            // Calcula las devoluciones realizadas.
            BigDecimal totalDevoluciones =
                devoluciones.stream()
                    .map(
                        DevolucionRealizada::valorDevolucion
                    )
                    .reduce(
                        BigDecimal.ZERO,
                        BigDecimal::add
                    );

            // Comprueba que los pagos detallados coincidan
            // con el total de pagos confirmados.
            if (totalPagos.compareTo(
                    conciliacionFinanciera
                        .totalPagosConfirmados()) != 0) {

                throw new IllegalArgumentException(
                    "Los pagos del documento no coinciden "
                    + "con la conciliación financiera"
                );
            }

            // Comprueba que las devoluciones detalladas
            // coincidan con el importe total devuelto.
            if (totalDevoluciones.compareTo(
                    conciliacionFinanciera
                        .totalDevolucionesRealizadas()) != 0) {

                throw new IllegalArgumentException(
                    "Las devoluciones del documento "
                    + "no coinciden con la conciliación"
                );
            }

            // El dinero neto recibido debe coincidir
            // exactamente con el total comercial.
            if (conciliacionFinanciera
                    .valorNetoRecibido()
                    .compareTo(totalVenta) != 0) {

                throw new IllegalArgumentException(
                    "El valor neto recibido no coincide "
                    + "con el total de la venta"
                );
            }
        }
    }
}