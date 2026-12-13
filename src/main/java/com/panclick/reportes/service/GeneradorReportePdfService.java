package com.panclick.reportes.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import org.springframework.stereotype.Service;

import com.panclick.reportes.dto.DatosReporte.*;

// Genera reportes comerciales en formato PDF.
// El documento se construye en memoria y no se
// almacena permanentemente en el servidor.
@Service
public class GeneradorReportePdfService {

    // CONFIGURACION DEL DOCUMENTO

    private static final float MARGEN = 40;
    private static final float TAMANO_TEXTO = 10;
    private static final float TAMANO_SUBTITULO = 12;
    private static final float TAMANO_TITULO = 18;
    private static final float INTERLINEADO = 15;

    private static final Locale COLOMBIA =
            Locale.forLanguageTag("es-CO");

    private static final DateTimeFormatter FORMATO_FECHA =
            DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private static final DateTimeFormatter FORMATO_FECHA_HORA =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    // GENERACION DEL PDF

    // Recibe los datos previamente consultados
    // y consolidados por ReporteService.
    public byte[] generar(Reporte reporte) {

        Objects.requireNonNull(
                reporte,
                "El reporte es obligatorio"
        );

        try (
                PDDocument documento = new PDDocument();
                ByteArrayOutputStream salida =
                        new ByteArrayOutputStream()
        ) {

            // Configura los metadatos del documento.
            documento.getDocumentInformation()
                    .setTitle("Reporte comercial Panclick");

            documento.getDocumentInformation()
                    .setAuthor("Sistema Panclick");

            documento.getDocumentInformation()
                    .setSubject("Reporte administrativo");

            // El escritor administra las páginas
            // y la distribución del contenido.
            try (EscritorPdf escritor =
                         new EscritorPdf(documento)) {

                escribirEncabezado(escritor, reporte);

                escribirResumen(
                        escritor,
                        reporte.resumen()
                );

                escribirVentas(
                        escritor,
                        reporte.ventas()
                );

                escribirPagos(
                        escritor,
                        reporte.pagos()
                );

                escribirDevoluciones(
                        escritor,
                        reporte.devoluciones()
                );

                escribirAnulaciones(
                        escritor,
                        reporte.anulaciones()
                );

                escritor.subtitulo(
                        "Consideraciones del reporte"
                );

                escritor.texto(
                        "Las ventas comerciales y los "
                        + "movimientos efectivos de dinero "
                        + "se presentan por separado."
                );

                escritor.texto(
                        "Las ventas anuladas no forman parte "
                        + "del total de ventas válidas."
                );

                escritor.texto(
                        "Documento administrativo interno. "
                        + "No constituye una factura electrónica."
                );
            }

            // Guarda el documento en memoria.
            documento.save(salida);

            return salida.toByteArray();

        } catch (IOException excepcion) {

            throw new IllegalStateException(
                    "No fue posible generar el reporte PDF",
                    excepcion
            );
        }
    }

    // ENCABEZADO

    private void escribirEncabezado(
            EscritorPdf escritor,
            Reporte reporte) throws IOException {

        escritor.titulo("PANCLICK");

        escritor.subtitulo(
                "Reporte comercial administrativo"
        );

        escritor.texto(
                "Tipo de periodo: "
                + reporte.periodo().tipo().name()
        );

        escritor.texto(
                "Fecha inicial: "
                + reporte.periodo().fechaInicial()
                        .format(FORMATO_FECHA)
        );

        escritor.texto(
                "Fecha final: "
                + reporte.periodo().fechaFinal()
                        .format(FORMATO_FECHA)
        );

        escritor.texto(
                "Fecha de generación: "
                + reporte.fechaGeneracion()
                        .format(FORMATO_FECHA_HORA)
        );

        escritor.texto(
                "Zona horaria: " + reporte.zonaHoraria()
        );

        escritor.texto(
                "Moneda: " + reporte.moneda()
        );

        escritor.separador();
    }

    // RESUMEN COMERCIAL

    private void escribirResumen(
            EscritorPdf escritor,
            ResumenComercial resumen) throws IOException {

        escritor.subtitulo("1. Resumen comercial");

        escritor.texto(
                "Ventas válidas: "
                + resumen.cantidadVentasValidas()
        );

        escritor.texto(
                "Ventas presenciales: "
                + resumen.cantidadVentasPresenciales()
        );

        escritor.texto(
                "Ventas por pedido: "
                + resumen.cantidadVentasPorPedido()
        );

        escritor.texto(
                "Ventas anuladas durante el periodo: "
                + resumen.cantidadVentasAnuladas()
        );

        escritor.texto(
                "Subtotal de productos: "
                + moneda(resumen.subtotalProductos())
        );

        escritor.texto(
                "Descuentos aplicados: "
                + moneda(resumen.totalDescuentos())
        );

        escritor.texto(
                "Tarifas de domicilio: "
                + moneda(resumen.totalDomicilios())
        );

        escritor.destacado(
                "Total de ventas válidas: "
                + moneda(resumen.totalVentasValidas())
        );

        escritor.texto(
                "Pagos confirmados: "
                + moneda(resumen.totalPagosConfirmados())
        );

        escritor.texto(
                "Devoluciones realizadas: "
                + moneda(
                        resumen.totalDevolucionesRealizadas()
                )
        );

        escritor.destacado(
                "Recaudo neto: "
                + moneda(resumen.recaudoNeto())
        );

        escritor.separador();
    }

    // DETALLE DE VENTAS

    private void escribirVentas(
            EscritorPdf escritor,
            List<VentaReportada> ventas) throws IOException {

        escritor.subtitulo("2. Ventas válidas");

        if (ventas.isEmpty()) {

            escritor.texto(
                    "No existen ventas válidas en el periodo."
            );

            escritor.separador();

            return;
        }

        for (VentaReportada venta : ventas) {

            escritor.destacado(
                    "Venta No. " + venta.idVenta()
            );

            escritor.texto(
                    "Pedido relacionado: "
                    + identificador(venta.idPedido())
            );

            escritor.texto(
                    "Tipo: " + venta.tipoVenta()
                    + " | Estado: " + venta.estadoVenta()
            );

            escritor.texto(
                    "Fecha: "
                    + venta.fechaVenta()
                            .format(FORMATO_FECHA_HORA)
            );

            escritor.texto(
                    "Subtotal: "
                    + moneda(venta.subtotal())
                    + " | Descuento: "
                    + moneda(venta.descuentos())
            );

            escritor.texto(
                    "Tarifa de entrega: "
                    + moneda(venta.tarifaEntrega())
            );

            escritor.destacado(
                    "Total: " + moneda(venta.totalVenta())
            );

            escritor.separador();
        }
    }

    // DETALLE DE PAGOS

    private void escribirPagos(
            EscritorPdf escritor,
            List<PagoReportado> pagos) throws IOException {

        escritor.subtitulo("3. Pagos confirmados");

        if (pagos.isEmpty()) {

            escritor.texto(
                    "No existen pagos confirmados "
                    + "en el periodo."
            );

            escritor.separador();

            return;
        }

        for (PagoReportado pago : pagos) {

            escritor.destacado(
                    "Pago No. " + pago.idPago()
            );

            escritor.texto(
                    "Pedido: "
                    + identificador(pago.idPedido())
                    + " | Venta: "
                    + identificador(pago.idVenta())
            );

            escritor.texto(
                    "Método de pago: "
                    + pago.metodoPago()
            );

            escritor.texto(
                    "Fecha de confirmación: "
                    + pago.fechaConfirmacion()
                            .format(FORMATO_FECHA_HORA)
            );

            escritor.destacado(
                    "Valor confirmado: "
                    + moneda(pago.valorConfirmado())
            );

            escritor.separador();
        }
    }

    // DETALLE DE DEVOLUCIONES

    private void escribirDevoluciones(
            EscritorPdf escritor,
            List<DevolucionReportada> devoluciones)
            throws IOException {

        escritor.subtitulo("4. Devoluciones realizadas");

        if (devoluciones.isEmpty()) {

            escritor.texto(
                    "No existen devoluciones realizadas "
                    + "en el periodo."
            );

            escritor.separador();

            return;
        }

        for (DevolucionReportada devolucion : devoluciones) {

            escritor.destacado(
                    "Devolución No. "
                    + devolucion.idDevolucion()
            );

            escritor.texto(
                    "Pago original: "
                    + devolucion.idPagoOriginal()
            );

            escritor.texto(
                    "Pedido: "
                    + identificador(devolucion.idPedido())
                    + " | Venta: "
                    + identificador(devolucion.idVenta())
            );

            escritor.texto(
                    "Método de devolución: "
                    + devolucion.metodoDevolucion()
            );

            escritor.texto(
                    "Fecha de realización: "
                    + devolucion.fechaRealizacion()
                            .format(FORMATO_FECHA_HORA)
            );

            escritor.destacado(
                    "Valor devuelto: "
                    + moneda(devolucion.valorDevuelto())
            );

            escritor.separador();
        }
    }

    // DETALLE DE ANULACIONES

    private void escribirAnulaciones(
            EscritorPdf escritor,
            List<AnulacionReportada> anulaciones)
            throws IOException {

        escritor.subtitulo("5. Ventas anuladas");

        if (anulaciones.isEmpty()) {

            escritor.texto(
                    "No existen anulaciones en el periodo."
            );

            escritor.separador();

            return;
        }

        for (AnulacionReportada anulacion : anulaciones) {

            escritor.destacado(
                    "Venta anulada No. "
                    + anulacion.idVenta()
            );

            escritor.texto(
                    "Pedido relacionado: "
                    + identificador(anulacion.idPedido())
            );

            escritor.texto(
                    "Fecha de anulación: "
                    + anulacion.fechaAnulacion()
                            .format(FORMATO_FECHA_HORA)
            );

            // No incluye el motivo libre de anulación
            // para evitar divulgar datos personales
            // innecesarios dentro del archivo exportado.

            escritor.destacado(
                    "Valor comercial anulado: "
                    + moneda(anulacion.valorAnulado())
            );

            escritor.separador();
        }
    }

    // FORMATO DE IMPORTES

    private String moneda(BigDecimal valor) {

        Objects.requireNonNull(
                valor,
                "El importe monetario es obligatorio"
        );

        NumberFormat formato =
                NumberFormat.getNumberInstance(COLOMBIA);

        formato.setMinimumFractionDigits(0);
        formato.setMaximumFractionDigits(2);

        return "$ " + formato.format(valor) + " COP";
    }

    // Representa relaciones opcionales.
    private String identificador(Long identificador) {

        return identificador == null
                ? "No aplica"
                : identificador.toString();
    }

    // ESCRITOR INTERNO DEL DOCUMENTO

    // Administra el contenido, los márgenes,
    // los saltos de línea y la paginación.
    private static final class EscritorPdf
            implements AutoCloseable {

        private final PDDocument documento;

        private final PDFont fuenteNormal =
                new PDType1Font(
                        Standard14Fonts.FontName.HELVETICA
                );

        private final PDFont fuenteNegrita =
                new PDType1Font(
                        Standard14Fonts.FontName.HELVETICA_BOLD
                );

        private PDPageContentStream contenido;

        private float posicionY;

        private int numeroPagina;

        // Inicializa la primera página.
        private EscritorPdf(PDDocument documento)
                throws IOException {

            this.documento = documento;

            nuevaPagina();
        }

        // Crea una página A4 y cierra
        // correctamente la página anterior.
        private void nuevaPagina() throws IOException {

            cerrarPagina();

            PDPage pagina = new PDPage(PDRectangle.A4);

            documento.addPage(pagina);

            contenido = new PDPageContentStream(
                    documento,
                    pagina
            );

            numeroPagina++;

            posicionY =
                    PDRectangle.A4.getHeight() - MARGEN;

            if (numeroPagina > 1) {

                escribirLinea(
                        "PANCLICK - Reporte comercial",
                        fuenteNegrita,
                        TAMANO_SUBTITULO
                );

                posicionY -= 8;
            }
        }

        // Comprueba si existe espacio suficiente.
        private void asegurarEspacio(float espacio)
                throws IOException {

            if (posicionY - espacio < MARGEN + 20) {

                nuevaPagina();
            }
        }

        private void titulo(String texto)
                throws IOException {

            escribirTexto(
                    texto,
                    fuenteNegrita,
                    TAMANO_TITULO
            );

            posicionY -= 8;
        }

        private void subtitulo(String texto)
                throws IOException {

            asegurarEspacio(45);

            posicionY -= 5;

            escribirTexto(
                    texto,
                    fuenteNegrita,
                    TAMANO_SUBTITULO
            );

            posicionY -= 5;
        }

        private void texto(String texto)
                throws IOException {

            escribirTexto(
                    texto,
                    fuenteNormal,
                    TAMANO_TEXTO
            );
        }

        private void destacado(String texto)
                throws IOException {

            escribirTexto(
                    texto,
                    fuenteNegrita,
                    TAMANO_TEXTO
            );
        }

        // Dibuja una línea horizontal.
        private void separador() throws IOException {

            asegurarEspacio(15);

            posicionY -= 4;

            contenido.setLineWidth(0.5f);

            contenido.moveTo(MARGEN, posicionY);

            contenido.lineTo(
                    PDRectangle.A4.getWidth() - MARGEN,
                    posicionY
            );

            contenido.stroke();

            posicionY -= 12;
        }

        // Divide textos extensos para evitar
        // que sobrepasen los márgenes.
        private void escribirTexto(
                String texto,
                PDFont fuente,
                float tamano) throws IOException {

            String textoSeguro =
                    adaptarCaracteres(texto, fuente);

            float anchoDisponible =
                    PDRectangle.A4.getWidth()
                    - (MARGEN * 2);

            List<String> lineas = dividirTexto(
                    textoSeguro,
                    fuente,
                    tamano,
                    anchoDisponible
            );

            for (String linea : lineas) {

                asegurarEspacio(
                        Math.max(
                                INTERLINEADO,
                                tamano + 5
                        )
                );

                escribirLinea(
                        linea,
                        fuente,
                        tamano
                );
            }
        }

        // Escribe una línea de texto en la página.
        private void escribirLinea(
                String texto,
                PDFont fuente,
                float tamano) throws IOException {

            contenido.beginText();

            contenido.setFont(fuente, tamano);

            contenido.newLineAtOffset(
                    MARGEN,
                    posicionY
            );

            contenido.showText(texto);

            contenido.endText();

            posicionY -= Math.max(
                    INTERLINEADO,
                    tamano + 5
            );
        }

        // Divide el texto según el ancho real
        // de los caracteres utilizados por PDFBox.
        private List<String> dividirTexto(
                String texto,
                PDFont fuente,
                float tamano,
                float anchoMaximo) throws IOException {

            List<String> lineas = new ArrayList<>();

            StringBuilder actual = new StringBuilder();

            for (String palabra : texto.split("\\s+")) {

                String propuesta = actual.isEmpty()
                        ? palabra
                        : actual + " " + palabra;

                float ancho = fuente.getStringWidth(
                        propuesta
                ) / 1000f * tamano;

                if (ancho <= anchoMaximo) {

                    actual.setLength(0);
                    actual.append(propuesta);

                    continue;
                }

                if (!actual.isEmpty()) {

                    lineas.add(actual.toString());

                    actual.setLength(0);
                }

                // Divide palabras excepcionalmente largas.
                for (int indice = 0;
                        indice < palabra.length();
                        indice++) {

                    char caracter = palabra.charAt(indice);

                    String fragmento =
                            actual.toString() + caracter;

                    float anchoFragmento =
                            fuente.getStringWidth(fragmento)
                            / 1000f * tamano;

                    if (anchoFragmento > anchoMaximo
                            && !actual.isEmpty()) {

                        lineas.add(actual.toString());

                        actual.setLength(0);
                    }

                    actual.append(caracter);
                }
            }

            if (!actual.isEmpty()) {

                lineas.add(actual.toString());
            }

            if (lineas.isEmpty()) {

                lineas.add("");
            }

            return lineas;
        }

        // Las fuentes estándar de PDFBox no admiten
        // todos los caracteres Unicode.
        //
        // Conserva los caracteres compatibles y
        // sustituye únicamente los no representables.
        private String adaptarCaracteres(
                String texto,
                PDFont fuente) throws IOException {

            if (texto == null) {

                return "";
            }

            StringBuilder resultado = new StringBuilder();

            for (int codigo : texto.codePoints().toArray()) {

                if (Character.isISOControl(codigo)
                        || Character.isWhitespace(codigo)
                        || Character.isSpaceChar(codigo)) {

                    resultado.append(' ');

                    continue;
                }

                String caracter = new String(
                        Character.toChars(codigo)
                );

                try {

                    fuente.encode(caracter);

                    resultado.append(caracter);

                } catch (IllegalArgumentException excepcion) {

                    resultado.append('?');
                }
            }

            return resultado.toString();
        }

        // Agrega el número de página y cierra
        // el flujo de contenido correspondiente.
        private void cerrarPagina() throws IOException {

            if (contenido == null) {

                return;
            }

            PDPageContentStream paginaActual = contenido;

            contenido = null;

            try (paginaActual) {

                paginaActual.beginText();

                paginaActual.setFont(fuenteNormal, 9);

                paginaActual.newLineAtOffset(
                        MARGEN,
                        25
                );

                paginaActual.showText(
                        "Panclick | Uso administrativo"
                        + " | Página " + numeroPagina
                );

                paginaActual.endText();
            }
        }

        // Libera los recursos de la última página.
        @Override
        public void close() throws IOException {

            cerrarPagina();
        }
    }
}