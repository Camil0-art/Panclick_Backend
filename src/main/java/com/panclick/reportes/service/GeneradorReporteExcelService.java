package com.panclick.reportes.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import org.springframework.stereotype.Service;

import com.panclick.reportes.dto.DatosReporte.*;

// Genera reportes comerciales en formato Excel XLSX.
//
// El documento se construye en memoria y no se
// almacena permanentemente en el servidor.
@Service
public class GeneradorReporteExcelService {

    // CONFIGURACION DEL DOCUMENTO

    private static final int ANCHO_MAXIMO_COLUMNA = 60;

    private static final int MAXIMO_FILAS = 1_048_576;

    // Excel admite aproximadamente 15 dígitos
    // significativos de precisión numérica.
    private static final int PRECISION_MAXIMA_EXCEL = 15;

    // ESTILOS DEL DOCUMENTO

    // Agrupa los estilos reutilizados en las hojas
    // para evitar crear estilos por cada celda.
    private record Estilos(
            CellStyle encabezado,
            CellStyle texto,
            CellStyle entero,
            CellStyle moneda,
            CellStyle fecha,
            CellStyle destacado
    ) {
    }

    // GENERACION DEL ARCHIVO

    // Recibe el reporte previamente consolidado
    // y construye el documento Excel.
    public byte[] generar(Reporte reporte) {

        Objects.requireNonNull(
                reporte,
                "El reporte es obligatorio"
        );

        validarCantidadFilas(reporte.ventas().size());

        validarCantidadFilas(reporte.pagos().size());

        validarCantidadFilas(reporte.devoluciones().size());

        validarCantidadFilas(reporte.anulaciones().size());

        try (
                Workbook libro = new XSSFWorkbook();

                ByteArrayOutputStream salida =
                        new ByteArrayOutputStream()
        ) {

            // Crea los estilos compartidos.
            Estilos estilos = crearEstilos(libro);

            // Genera las hojas del documento.
            crearResumen(libro, reporte, estilos);

            crearVentas(libro, reporte, estilos);

            crearPagos(libro, reporte, estilos);

            crearDevoluciones(libro, reporte, estilos);

            crearAnulaciones(libro, reporte, estilos);

            // Selecciona el resumen como hoja inicial.
            libro.setActiveSheet(0);

            // Escribe el archivo XLSX en memoria.
            libro.write(salida);

            return salida.toByteArray();

        } catch (IOException excepcion) {

            throw new IllegalStateException(
                    "No fue posible generar el reporte Excel",
                    excepcion
            );
        }
    }

    // CREACION DE ESTILOS

    private Estilos crearEstilos(Workbook libro) {

        DataFormat formato = libro.createDataFormat();

        // Fuente utilizada en los encabezados.
        Font fuenteEncabezado = libro.createFont();

        fuenteEncabezado.setBold(true);

        fuenteEncabezado.setColor(
                IndexedColors.WHITE.getIndex()
        );

        // Fuente utilizada para destacar totales.
        Font fuenteDestacada = libro.createFont();

        fuenteDestacada.setBold(true);

        // Estilo de encabezados.
        CellStyle encabezado = libro.createCellStyle();

        encabezado.setFont(fuenteEncabezado);

        encabezado.setFillForegroundColor(
                IndexedColors.DARK_BLUE.getIndex()
        );

        encabezado.setFillPattern(
                FillPatternType.SOLID_FOREGROUND
        );

        encabezado.setAlignment(
                HorizontalAlignment.CENTER
        );

        encabezado.setVerticalAlignment(
                VerticalAlignment.CENTER
        );

        encabezado.setWrapText(true);

        // Estilo general de texto.
        CellStyle texto = libro.createCellStyle();

        texto.setVerticalAlignment(
                VerticalAlignment.CENTER
        );

        // Estilo para cantidades enteras.
        CellStyle entero = libro.createCellStyle();

        entero.cloneStyleFrom(texto);

        entero.setDataFormat(
                formato.getFormat("#,##0")
        );

        // Estilo para importes monetarios en COP.
        CellStyle moneda = libro.createCellStyle();

        moneda.cloneStyleFrom(texto);

        moneda.setDataFormat(
                formato.getFormat(
                        "\"$\" #,##0.##;[Red]-\"$\" #,##0.##"
                )
        );

        // Estilo para fechas y horas.
        CellStyle fecha = libro.createCellStyle();

        fecha.cloneStyleFrom(texto);

        fecha.setDataFormat(
                formato.getFormat(
                        "dd/mm/yyyy hh:mm:ss"
                )
        );

        // Estilo para los totales principales.
        CellStyle destacado = libro.createCellStyle();

        destacado.cloneStyleFrom(moneda);

        destacado.setFont(fuenteDestacada);

        destacado.setFillForegroundColor(
                IndexedColors.LIGHT_CORNFLOWER_BLUE
                        .getIndex()
        );

        destacado.setFillPattern(
                FillPatternType.SOLID_FOREGROUND
        );

        return new Estilos(
                encabezado,
                texto,
                entero,
                moneda,
                fecha,
                destacado
        );
    }

    // HOJA DE RESUMEN COMERCIAL

    private void crearResumen(
            Workbook libro,
            Reporte reporte,
            Estilos estilos) {

        Sheet hoja = libro.createSheet("Resumen comercial");

        crearEncabezado(
                hoja,
                estilos,
                "Indicador",
                "Resultado"
        );

        int indice = 1;

        ResumenComercial resumen = reporte.resumen();

        filaTexto(
                hoja,
                indice++,
                "Sistema",
                "Panclick",
                estilos
        );

        filaTexto(
                hoja,
                indice++,
                "Tipo de periodo",
                reporte.periodo().tipo().name(),
                estilos
        );

        filaTexto(
                hoja,
                indice++,
                "Fecha inicial",
                reporte.periodo().fechaInicial().toString(),
                estilos
        );

        filaTexto(
                hoja,
                indice++,
                "Fecha final",
                reporte.periodo().fechaFinal().toString(),
                estilos
        );

        Row filaGeneracion = hoja.createRow(indice++);

        escribirTexto(
                filaGeneracion,
                0,
                "Fecha de generación",
                estilos.texto()
        );

        escribirFecha(
                filaGeneracion,
                1,
                reporte.fechaGeneracion(),
                estilos.fecha()
        );

        filaTexto(
                hoja,
                indice++,
                "Zona horaria",
                reporte.zonaHoraria(),
                estilos
        );

        filaTexto(
                hoja,
                indice++,
                "Moneda",
                reporte.moneda(),
                estilos
        );

        filaEntero(
                hoja,
                indice++,
                "Ventas válidas",
                resumen.cantidadVentasValidas(),
                estilos
        );

        filaEntero(
                hoja,
                indice++,
                "Ventas presenciales",
                resumen.cantidadVentasPresenciales(),
                estilos
        );

        filaEntero(
                hoja,
                indice++,
                "Ventas por pedido",
                resumen.cantidadVentasPorPedido(),
                estilos
        );

        filaEntero(
                hoja,
                indice++,
                "Ventas anuladas",
                resumen.cantidadVentasAnuladas(),
                estilos
        );

        filaMoneda(
                hoja,
                indice++,
                "Subtotal de productos",
                resumen.subtotalProductos(),
                estilos,
                false
        );

        filaMoneda(
                hoja,
                indice++,
                "Descuentos aplicados",
                resumen.totalDescuentos(),
                estilos,
                false
        );

        filaMoneda(
                hoja,
                indice++,
                "Tarifas de domicilio",
                resumen.totalDomicilios(),
                estilos,
                false
        );

        filaMoneda(
                hoja,
                indice++,
                "Total de ventas válidas",
                resumen.totalVentasValidas(),
                estilos,
                true
        );

        filaMoneda(
                hoja,
                indice++,
                "Pagos confirmados",
                resumen.totalPagosConfirmados(),
                estilos,
                false
        );

        filaMoneda(
                hoja,
                indice++,
                "Devoluciones realizadas",
                resumen.totalDevolucionesRealizadas(),
                estilos,
                false
        );

        filaMoneda(
                hoja,
                indice++,
                "Recaudo neto",
                resumen.recaudoNeto(),
                estilos,
                true
        );

        filaTexto(
                hoja,
                indice++,
                "Observación",
                "Las ventas y los recaudos se presentan por separado.",
                estilos
        );

        filaTexto(
                hoja,
                indice,
                "Uso del documento",
                "Reporte administrativo interno.",
                estilos
        );

        configurarHoja(hoja, 2, false);
    }

    // HOJA DE VENTAS VALIDAS

    private void crearVentas(
            Workbook libro,
            Reporte reporte,
            Estilos estilos) {

        Sheet hoja = libro.createSheet("Ventas válidas");

        crearEncabezado(
                hoja,
                estilos,
                "ID venta",
                "ID pedido",
                "Tipo de venta",
                "Estado",
                "Fecha de venta",
                "Subtotal COP",
                "Descuentos COP",
                "Tarifa entrega COP",
                "Total COP"
        );

        int indice = 1;

        for (VentaReportada venta : reporte.ventas()) {

            Row fila = hoja.createRow(indice++);

            escribirIdentificador(
                    fila, 0, venta.idVenta(), estilos
            );

            escribirIdentificador(
                    fila, 1, venta.idPedido(), estilos
            );

            escribirTexto(
                    fila, 2, venta.tipoVenta(),
                    estilos.texto()
            );

            escribirTexto(
                    fila, 3, venta.estadoVenta(),
                    estilos.texto()
            );

            escribirFecha(
                    fila, 4, venta.fechaVenta(),
                    estilos.fecha()
            );

            escribirImporte(
                    fila, 5, venta.subtotal(),
                    estilos.moneda()
            );

            escribirImporte(
                    fila, 6, venta.descuentos(),
                    estilos.moneda()
            );

            escribirImporte(
                    fila, 7, venta.tarifaEntrega(),
                    estilos.moneda()
            );

            escribirImporte(
                    fila, 8, venta.totalVenta(),
                    estilos.moneda()
            );
        }

        configurarHoja(hoja, 9, true);
    }

    // HOJA DE PAGOS CONFIRMADOS

    private void crearPagos(
            Workbook libro,
            Reporte reporte,
            Estilos estilos) {

        Sheet hoja = libro.createSheet("Pagos confirmados");

        crearEncabezado(
                hoja,
                estilos,
                "ID pago",
                "ID pedido",
                "ID venta",
                "Método de pago",
                "Fecha de confirmación",
                "Valor confirmado COP"
        );

        int indice = 1;

        for (PagoReportado pago : reporte.pagos()) {

            Row fila = hoja.createRow(indice++);

            escribirIdentificador(
                    fila, 0, pago.idPago(), estilos
            );

            escribirIdentificador(
                    fila, 1, pago.idPedido(), estilos
            );

            escribirIdentificador(
                    fila, 2, pago.idVenta(), estilos
            );

            escribirTexto(
                    fila, 3, pago.metodoPago(),
                    estilos.texto()
            );

            escribirFecha(
                    fila, 4, pago.fechaConfirmacion(),
                    estilos.fecha()
            );

            escribirImporte(
                    fila, 5, pago.valorConfirmado(),
                    estilos.moneda()
            );
        }

        configurarHoja(hoja, 6, true);
    }

    // HOJA DE DEVOLUCIONES REALIZADAS

    private void crearDevoluciones(
            Workbook libro,
            Reporte reporte,
            Estilos estilos) {

        Sheet hoja = libro.createSheet("Devoluciones realizadas");

        crearEncabezado(
                hoja,
                estilos,
                "ID devolución",
                "ID pago original",
                "ID pedido",
                "ID venta",
                "Método de devolución",
                "Fecha de realización",
                "Valor devuelto COP"
        );

        int indice = 1;

        for (DevolucionReportada devolucion
                : reporte.devoluciones()) {

            Row fila = hoja.createRow(indice++);

            escribirIdentificador(
                    fila, 0,
                    devolucion.idDevolucion(),
                    estilos
            );

            escribirIdentificador(
                    fila, 1,
                    devolucion.idPagoOriginal(),
                    estilos
            );

            escribirIdentificador(
                    fila, 2,
                    devolucion.idPedido(),
                    estilos
            );

            escribirIdentificador(
                    fila, 3,
                    devolucion.idVenta(),
                    estilos
            );

            escribirTexto(
                    fila, 4,
                    devolucion.metodoDevolucion(),
                    estilos.texto()
            );

            escribirFecha(
                    fila, 5,
                    devolucion.fechaRealizacion(),
                    estilos.fecha()
            );

            escribirImporte(
                    fila, 6,
                    devolucion.valorDevuelto(),
                    estilos.moneda()
            );
        }

        configurarHoja(hoja, 7, true);
    }

    // HOJA DE VENTAS ANULADAS

    private void crearAnulaciones(
            Workbook libro,
            Reporte reporte,
            Estilos estilos) {

        Sheet hoja = libro.createSheet("Ventas anuladas");

        crearEncabezado(
                hoja,
                estilos,
                "ID venta anulada",
                "ID pedido",
                "Fecha de anulación",
                "Valor anulado COP"
        );

        int indice = 1;

        for (AnulacionReportada anulacion
                : reporte.anulaciones()) {

            Row fila = hoja.createRow(indice++);

            escribirIdentificador(
                    fila, 0,
                    anulacion.idVenta(),
                    estilos
            );

            escribirIdentificador(
                    fila, 1,
                    anulacion.idPedido(),
                    estilos
            );

            escribirFecha(
                    fila, 2,
                    anulacion.fechaAnulacion(),
                    estilos.fecha()
            );

            escribirImporte(
                    fila, 3,
                    anulacion.valorAnulado(),
                    estilos.moneda()
            );

            // No se exportan motivos libres de anulación
            // para evitar divulgar información personal
            // innecesaria en el documento.
        }

        configurarHoja(hoja, 4, true);
    }

    // CREACION DE ENCABEZADOS

    private void crearEncabezado(
            Sheet hoja,
            Estilos estilos,
            String... columnas) {

        Row fila = hoja.createRow(0);

        fila.setHeightInPoints(32);

        for (int indice = 0;
                indice < columnas.length;
                indice++) {

            escribirTexto(
                    fila,
                    indice,
                    columnas[indice],
                    estilos.encabezado()
            );
        }
    }

    // CONFIGURACION VISUAL DE LAS HOJAS

    private void configurarHoja(
            Sheet hoja,
            int cantidadColumnas,
            boolean aplicarFiltro) {

        // Mantiene visible la primera fila
        // durante el desplazamiento vertical.
        hoja.createFreezePane(0, 1);

        // Permite filtrar los registros comerciales.
        if (aplicarFiltro && hoja.getLastRowNum() > 0) {

            hoja.setAutoFilter(
                    new CellRangeAddress(
                            0,
                            hoja.getLastRowNum(),
                            0,
                            cantidadColumnas - 1
                    )
            );
        }

        // Ajusta el ancho de las columnas.
        for (int indice = 0;
                indice < cantidadColumnas;
                indice++) {

            hoja.autoSizeColumn(indice);

            int ancho = hoja.getColumnWidth(indice)
                    + 512;

            int anchoMaximo =
                    ANCHO_MAXIMO_COLUMNA * 256;

            hoja.setColumnWidth(
                    indice,
                    Math.min(ancho, anchoMaximo)
            );
        }
    }

    // ESCRITURA DE FILAS DEL RESUMEN

    private void filaTexto(
            Sheet hoja,
            int indice,
            String nombre,
            String valor,
            Estilos estilos) {

        Row fila = hoja.createRow(indice);

        escribirTexto(
                fila, 0, nombre, estilos.texto()
        );

        escribirTexto(
                fila, 1, valor, estilos.texto()
        );
    }

    private void filaEntero(
            Sheet hoja,
            int indice,
            String nombre,
            long valor,
            Estilos estilos) {

        Row fila = hoja.createRow(indice);

        escribirTexto(
                fila, 0, nombre, estilos.texto()
        );

        escribirImporte(
                fila,
                1,
                BigDecimal.valueOf(valor),
                estilos.entero()
        );
    }

    private void filaMoneda(
            Sheet hoja,
            int indice,
            String nombre,
            BigDecimal valor,
            Estilos estilos,
            boolean destacar) {

        Row fila = hoja.createRow(indice);

        escribirTexto(
                fila, 0, nombre, estilos.texto()
        );

        escribirImporte(
                fila,
                1,
                valor,
                destacar
                        ? estilos.destacado()
                        : estilos.moneda()
        );
    }

    // ESCRITURA DE CELDAS

    // Escribe texto como un valor literal.
    // Nunca interpreta el contenido como una fórmula.
    private void escribirTexto(
            Row fila,
            int columna,
            String valor,
            CellStyle estilo) {

        Cell celda = fila.createCell(
                columna,
                CellType.STRING
        );

        celda.setCellStyle(estilo);

        celda.setCellValue(
                valor != null ? valor : ""
        );
    }

    // Conserva los identificadores como texto
    // para evitar pérdidas de precisión en Excel.
    private void escribirIdentificador(
            Row fila,
            int columna,
            Long identificador,
            Estilos estilos) {

        escribirTexto(
                fila,
                columna,
                identificador == null
                        ? ""
                        : identificador.toString(),
                estilos.texto()
        );
    }

    // Escribe fechas como valores temporales de Excel,
    // permitiendo ordenar y filtrar cronológicamente.
    private void escribirFecha(
            Row fila,
            int columna,
            LocalDateTime fecha,
            CellStyle estilo) {

        Cell celda = fila.createCell(columna);

        celda.setCellStyle(estilo);

        if (fecha != null) {

            celda.setCellValue(fecha);
        }
    }

    // Escribe importes como valores numéricos
    // para permitir operaciones matemáticas en Excel.
    private void escribirImporte(
            Row fila,
            int columna,
            BigDecimal valor,
            CellStyle estilo) {

        Objects.requireNonNull(
                valor,
                "El importe monetario es obligatorio"
        );

        BigDecimal normalizado =
                valor.stripTrailingZeros();

        double numero = valor.doubleValue();

        // Evita exportar importes cuya conversión
        // pueda alterar su representación decimal.
        if (normalizado.precision()
                    > PRECISION_MAXIMA_EXCEL
                || !Double.isFinite(numero)
                || BigDecimal.valueOf(numero)
                        .compareTo(valor) != 0) {

            throw new IllegalStateException(
                    "El importe supera la precisión "
                    + "numérica admitida por Excel"
            );
        }

        Cell celda = fila.createCell(
                columna,
                CellType.NUMERIC
        );

        celda.setCellStyle(estilo);

        celda.setCellValue(numero);
    }

    // VALIDACION DE CAPACIDAD

    // Excel admite un número máximo de filas
    // por hoja, incluyendo el encabezado.
    private void validarCantidadFilas(
            int cantidadRegistros) {

        if (cantidadRegistros >= MAXIMO_FILAS) {

            throw new IllegalArgumentException(
                    "El reporte supera la capacidad "
                    + "máxima de filas de Excel"
            );
        }
    }
}