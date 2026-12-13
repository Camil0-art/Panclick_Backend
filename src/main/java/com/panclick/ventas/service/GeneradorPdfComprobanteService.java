package com.panclick.ventas.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;

import org.springframework.stereotype.Service;

import com.panclick.ventas.dto.DatosDocumentoComprobante;

// Genera los comprobantes comerciales de Panclick
// utilizando la biblioteca Apache PDFBox.
//
// Presenta los productos, descuentos, impuestos,
// pagos confirmados y devoluciones realizadas.
//
// No modifica los registros comerciales ni financieros.
@Service
public class GeneradorPdfComprobanteService {

    // CONSTANTES

    private static final float MARGEN = 42;

    private static final float TAMANO_TEXTO = 10;

    private static final float INTERLINEADO = 16;

    private static final Locale COLOMBIA =
        Locale.forLanguageTag("es-CO");

    private static final DateTimeFormatter FORMATO_FECHA =
        DateTimeFormatter.ofPattern(
            "dd/MM/yyyy HH:mm:ss"
        );

    // GENERACIÓN DEL DOCUMENTO

    // Construye el PDF en memoria y devuelve sus bytes
    // para almacenarlos posteriormente.
    public byte[] generar(
            DatosDocumentoComprobante.Documento datos)
            throws IOException {

        if (datos == null || datos.productos().isEmpty()) {

            throw new IllegalArgumentException(
                "Los datos del comprobante son obligatorios"
            );
        }

        try (
            PDDocument documento = new PDDocument();

            ByteArrayOutputStream salida =
                new ByteArrayOutputStream()
        ) {

            // Configura los metadatos del documento.
            documento.getDocumentInformation()
                .setTitle(
                    "Comprobante "
                    + datos.numeroComprobante()
                );

            documento.getDocumentInformation()
                .setAuthor("Panclick - Leydi Pan");

            documento.getDocumentInformation()
                .setSubject("Comprobante comercial de venta");

            try (
                EscritorPdf escritor =
                    new EscritorPdf(
                        documento,
                        datos.numeroComprobante()
                    )
            ) {

                escribirEncabezado(escritor, datos);

                escribirProductos(escritor, datos);

                escribirTotales(escritor, datos);

                escribirPagos(escritor, datos);

                escribirDevoluciones(escritor, datos);

                escribirConciliacion(escritor, datos);

                escribirPie(escritor);
            }

            documento.save(salida);

            return salida.toByteArray();
        }
    }

    // ENCABEZADO COMERCIAL

    // Presenta la identificación del negocio,
    // el número del comprobante y la fecha de venta.
    private void escribirEncabezado(
            EscritorPdf escritor,
            DatosDocumentoComprobante.Documento datos)
            throws IOException {

        escritor.titulo("PANCLICK", 22);

        escritor.titulo("Panadería Leydi Pan", 14);

        escritor.texto(
            "Girón, Santander - Colombia"
        );

        escritor.separador();

        escritor.titulo(
            "COMPROBANTE DE VENTA",
            16
        );

        escritor.texto(
            "Número: " + datos.numeroComprobante()
        );

        escritor.texto(
            "Venta: " + datos.idVenta()
        );

        escritor.texto(
            "Fecha: "
            + datos.fechaVenta().format(FORMATO_FECHA)
        );

        escritor.texto(
            "Modalidad: " + datos.tipoVenta().name()
        );

        if (datos.idPedido() != null) {

            escritor.texto(
                "Pedido: " + datos.idPedido()
            );
        }

        escritor.texto(
            "Moneda: pesos colombianos (COP)"
        );

        // Identifica claramente los documentos
        // que utilizan tributación pendiente.
        if (datos.tributacion().pendienteValidacion()) {

            escritor.titulo(
                "DOCUMENTO DE PRUEBA",
                14
            );

            escritor.texto(
                "Clasificación tributaria pendiente "
                + "de validación."
            );

            escritor.texto(
                "No válido como documento tributario."
            );
        }

        escritor.separador();
    }

    // PRODUCTOS VENDIDOS

    // Presenta los valores históricos de cada producto.
    // No consulta los precios actuales del catálogo.
    private void escribirProductos(
            EscritorPdf escritor,
            DatosDocumentoComprobante.Documento datos)
            throws IOException {

        escritor.titulo(
            "PRODUCTOS",
            13
        );

        int consecutivo = 1;

        for (var producto : datos.productos()) {

            escritor.titulo(
                consecutivo + ". "
                + producto.nombreProducto(),
                11
            );

            escritor.texto(
                "Categoría: "
                + producto.nombreCategoria()
            );

            escritor.texto(
                "Cantidad: "
                + producto.cantidad()
            );

            escritor.texto(
                "Precio unitario: "
                + moneda(producto.precioUnitario())
            );

            escritor.texto(
                "Subtotal: "
                + moneda(producto.subtotal())
            );

            escritor.texto(
                "Descuento aplicado: "
                + moneda(producto.descuento())
            );

            escritor.texto(
                "Clasificación tributaria: "
                + producto.clasificacionTributaria().name()
            );

            if (producto.porcentajeImpuesto() != null) {

                escritor.texto(
                    "Porcentaje de impuesto: "
                    + producto.porcentajeImpuesto()
                        .stripTrailingZeros()
                        .toPlainString()
                    + "%"
                );
            }

            escritor.texto(
                "Base tributaria: "
                + moneda(producto.baseTributaria())
            );

            escritor.texto(
                "Impuesto incluido: "
                + moneda(producto.valorImpuesto())
            );

            escritor.titulo(
                "Total producto: "
                + moneda(producto.total()),
                11
            );

            escritor.separador();

            consecutivo++;
        }
    }

    // TOTALES COMERCIALES

    // Presenta el resumen comercial y tributario.
    // Los impuestos ya están incluidos en el total
    // y no deben sumarse nuevamente.
    private void escribirTotales(
            EscritorPdf escritor,
            DatosDocumentoComprobante.Documento datos)
            throws IOException {

        escritor.titulo(
            "RESUMEN DE LA VENTA",
            13
        );

        escritor.texto(
            "Subtotal de productos: "
            + moneda(datos.subtotalProductos())
        );

        escritor.texto(
            "Descuentos aplicados: "
            + moneda(datos.totalDescuentos())
        );

        escritor.texto(
            "Subtotal con descuentos: "
            + moneda(
                datos.subtotalProductos().subtract(
                    datos.totalDescuentos()
                )
            )
        );

        escritor.texto(
            "Tarifa de entrega: "
            + moneda(datos.tarifaEntrega())
        );

        escritor.texto(
            "Base gravada: "
            + moneda(
                datos.tributacion().totalBaseGravada()
            )
        );

        escritor.texto(
            "Base exenta: "
            + moneda(
                datos.tributacion().totalBaseExenta()
            )
        );

        if (datos.tributacion().pendienteValidacion()) {
            BigDecimal basePendiente = datos.totalVenta()
                .subtract(datos.tributacion().totalBaseGravada())
                .subtract(datos.tributacion().totalBaseExenta())
                .subtract(datos.tributacion().totalBaseExcluida())
                .subtract(datos.tributacion().totalImpuestos());
            escritor.texto("Base pendiente de validación (pruebas): " + moneda(basePendiente));
        }

        escritor.texto(
            "Base excluida: "
            + moneda(
                datos.tributacion().totalBaseExcluida()
            )
        );

        escritor.texto(
            "Impuestos incluidos: "
            + moneda(
                datos.tributacion().totalImpuestos()
            )
        );

        escritor.titulo(
            "TOTAL VENTA: "
            + moneda(datos.totalVenta()),
            15
        );

        escritor.separador();
    }

    // PAGOS CONFIRMADOS

    // Presenta los métodos de pago y sus importes
    // sin mostrar referencias bancarias privadas.
    private void escribirPagos(
            EscritorPdf escritor,
            DatosDocumentoComprobante.Documento datos)
            throws IOException {

        escritor.titulo(
            "PAGOS CONFIRMADOS",
            13
        );

        int consecutivo = 1;

        for (var pago : datos.pagos()) {

            escritor.titulo(
                consecutivo + ". "
                + pago.nombreMetodoPago(),
                11
            );

            escritor.texto(
                "Tipo: "
                + pago.tipoMetodoPago().name()
            );

            escritor.texto(
                "Valor confirmado: "
                + moneda(pago.valorPago())
            );

            // Presenta los valores entregados y el cambio
            // únicamente cuando corresponda.
            if (pago.valorEfectivoEntregado() != null) {

                escritor.texto(
                    "Efectivo entregado: "
                    + moneda(
                        pago.valorEfectivoEntregado()
                    )
                );
            }

            if (pago.valorCambioEntregado() != null) {

                escritor.texto(
                    "Cambio entregado: "
                    + moneda(
                        pago.valorCambioEntregado()
                    )
                );
            }

            escritor.espacio(6);

            consecutivo++;
        }

        escritor.titulo(
            "Total pagos confirmados: "
            + moneda(
                datos.conciliacionFinanciera()
                    .totalPagosConfirmados()
            ),
            11
        );

        escritor.separador();
    }

    // DEVOLUCIONES REALIZADAS

    // Presenta únicamente las devoluciones
    // efectivamente realizadas.
    private void escribirDevoluciones(
            EscritorPdf escritor,
            DatosDocumentoComprobante.Documento datos)
            throws IOException {

        escritor.titulo(
            "DEVOLUCIONES REALIZADAS",
            13
        );

        if (datos.devoluciones().isEmpty()) {

            escritor.texto(
                "No se registraron devoluciones realizadas."
            );

        } else {

            int consecutivo = 1;

            for (var devolucion : datos.devoluciones()) {

                escritor.texto(
                    "Devolución " + consecutivo + ": "
                    + moneda(
                        devolucion.valorDevolucion()
                    )
                );

                consecutivo++;
            }
        }

        escritor.titulo(
            "Total devoluciones: "
            + moneda(
                datos.conciliacionFinanciera()
                    .totalDevolucionesRealizadas()
            ),
            11
        );

        escritor.separador();
    }

    // CONCILIACIÓN FINANCIERA

    // Presenta el dinero neto recibido después
    // de descontar las devoluciones realizadas.
    private void escribirConciliacion(
            EscritorPdf escritor,
            DatosDocumentoComprobante.Documento datos)
            throws IOException {

        var conciliacion =
            datos.conciliacionFinanciera();

        escritor.titulo(
            "CONCILIACIÓN FINANCIERA",
            13
        );

        escritor.texto(
            "Pagos confirmados: "
            + moneda(
                conciliacion.totalPagosConfirmados()
            )
        );

        escritor.texto(
            "Menos devoluciones realizadas: "
            + moneda(
                conciliacion.totalDevolucionesRealizadas()
            )
        );

        escritor.titulo(
            "VALOR NETO RECIBIDO: "
            + moneda(
                conciliacion.valorNetoRecibido()
            ),
            14
        );

        escritor.texto(
            "Total comercial: "
            + moneda(datos.totalVenta())
        );

        escritor.texto(
            "Saldo pendiente: "
            + moneda(
                datos.totalVenta().subtract(
                    conciliacion.valorNetoRecibido()
                )
            )
        );

        escritor.texto(
            "Operación financiera conciliada."
        );

        escritor.separador();
    }

    // PIE DEL DOCUMENTO

    // Aclara el carácter comercial del comprobante
    // y evita confundirlo con una factura electrónica.
    private void escribirPie(
            EscritorPdf escritor)
            throws IOException {

        escritor.titulo(
            "Gracias por su compra",
            12
        );

        escritor.texto(
            "Comprobante comercial generado por Panclick."
        );

        escritor.texto(
            "Este documento no sustituye una factura "
            + "electrónica cuando exista obligación "
            + "legal de expedirla."
        );
    }

    // FORMATO MONETARIO

    // Presenta los importes en pesos colombianos
    // sin utilizar números de punto flotante.
    private String moneda(BigDecimal valor) {

        if (valor == null) {

            throw new IllegalArgumentException(
                "El importe monetario es obligatorio"
            );
        }

        NumberFormat formato =
            NumberFormat.getNumberInstance(COLOMBIA);

        formato.setMinimumFractionDigits(0);

        formato.setMaximumFractionDigits(2);

        return "$ " + formato.format(valor);
    }

    // ESCRITOR INTERNO DEL PDF

    // Administra las páginas, márgenes, fuentes,
    // saltos de línea y recursos de PDFBox.
    private static final class EscritorPdf
            implements AutoCloseable {

        // DEPENDENCIAS Y ESTADO

        private final PDDocument documento;

        private final String numeroComprobante;

        private final PDFont fuenteNormal;

        private PDPageContentStream contenido;

        private float posicionY;

        private int numeroPagina;

        // CONSTRUCTOR

        private EscritorPdf(
                PDDocument documento,
                String numeroComprobante)
                throws IOException {

            this.documento = documento;

            this.numeroComprobante =
                numeroComprobante;

            // PDFBox distribuye Liberation Sans con licencia de incrustación en documentos.
            try (var ttf = PDDocument.class.getResourceAsStream("/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf")) {
                if (ttf == null) {
                    throw new IOException("La fuente del comprobante no está disponible");
                }
                this.fuenteNormal = PDType0Font.load(documento, ttf);
            }

            nuevaPagina();
        }

        // CREACIÓN DE PÁGINAS

        // Crea una página cuando se agota
        // el espacio disponible de la anterior.
        private void nuevaPagina()
                throws IOException {

            cerrarContenido();

            PDPage pagina =
                new PDPage(PDRectangle.A4);

            documento.addPage(pagina);

            contenido =
                new PDPageContentStream(
                    documento,
                    pagina
                );

            numeroPagina++;

            posicionY =
                PDRectangle.A4.getHeight() - MARGEN;

            if (numeroPagina > 1) {

                texto(
                    "Comprobante "
                    + numeroComprobante
                    + " - Continuación"
                );

                separador();
            }
        }

        // VALIDACIÓN DEL ESPACIO

        private void asegurarEspacio(float altura)
                throws IOException {

            if (posicionY - altura < MARGEN + 20) {

                nuevaPagina();
            }
        }

        // ESCRITURA DE TEXTO

        private void texto(String valor)
                throws IOException {

            escribir(
                valor,
                fuenteNormal,
                TAMANO_TEXTO
            );
        }

        // ESCRITURA DE TÍTULOS

        private void titulo(
                String valor,
                float tamano)
                throws IOException {

            escribir(
                valor,
                fuenteNormal,
                tamano
            );
        }

        // DISTRIBUCIÓN DEL TEXTO

        // Divide los textos extensos en líneas que
        // respetan el ancho disponible de la página.
        private void escribir(
                String valor,
                PDFont fuente,
                float tamano)
                throws IOException {

            String textoSeguro = valor == null ? "" : valor;
            float anchoDisponible = PDRectangle.A4.getWidth() - MARGEN * 2;
            StringBuilder linea = new StringBuilder();
            float anchoLinea = 0;

            // Separa por puntos de código para preservar los caracteres Unicode del historial.
            for (int i = 0; i < textoSeguro.length();) {
                int codigo = textoSeguro.codePointAt(i);
                i += Character.charCount(codigo);
                String caracter = Character.isISOControl(codigo) ? " " : Character.toString(codigo);
                float ancho = fuente.getStringWidth(caracter) / 1000 * tamano;
                if (anchoLinea + ancho > anchoDisponible && !linea.isEmpty()) {
                    escribirLinea(linea.toString(), fuente, tamano);
                    linea.setLength(0);
                    anchoLinea = 0;
                }
                linea.append(caracter);
                anchoLinea += ancho;
            }

            if (linea.length() > 0) {

                escribirLinea(
                    linea.toString(),
                    fuente,
                    tamano
                );
            }
        }

        // ESCRITURA DE UNA LÍNEA

        private void escribirLinea(
                String valor,
                PDFont fuente,
                float tamano)
                throws IOException {

            float altura =
                Math.max(
                    INTERLINEADO,
                    tamano + 5
                );

            asegurarEspacio(altura);

            contenido.beginText();

            contenido.setFont(fuente, tamano);

            contenido.newLineAtOffset(
                MARGEN,
                posicionY
            );

            contenido.showText(valor);

            contenido.endText();

            posicionY -= altura;
        }

        // SEPARADOR VISUAL

        private void separador()
                throws IOException {

            asegurarEspacio(18);

            posicionY -= 3;

            contenido.setLineWidth(0.5f);

            contenido.moveTo(
                MARGEN,
                posicionY
            );

            contenido.lineTo(
                PDRectangle.A4.getWidth() - MARGEN,
                posicionY
            );

            contenido.stroke();

            posicionY -= 15;
        }

        // ESPACIADO VERTICAL

        private void espacio(float altura)
                throws IOException {

            asegurarEspacio(altura);

            posicionY -= altura;
        }

        // CIERRE DE LA PÁGINA

        // Añade la numeración y libera los recursos
        // asociados al contenido de la página.
        private void cerrarContenido()
                throws IOException {

            if (contenido == null) {

                return;
            }

            try {

                contenido.beginText();

                contenido.setFont(
                    fuenteNormal,
                    8
                );

                contenido.newLineAtOffset(
                    MARGEN,
                    25
                );

                contenido.showText(
                    "Panclick - Página " + numeroPagina
                );

                contenido.endText();

            } finally {

                try {

                    contenido.close();

                } finally {

                    contenido = null;
                }
            }
        }

        // LIBERACIÓN DE RECURSOS

        @Override
        public void close()
                throws IOException {

            cerrarContenido();
        }
    }
}
