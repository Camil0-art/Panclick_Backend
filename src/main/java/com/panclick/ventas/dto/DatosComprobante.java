package com.panclick.ventas.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.panclick.ventas.model.EstadoComprobante;
import com.panclick.ventas.model.EstadoVenta;
import com.panclick.ventas.model.TipoVenta;

// Define los datos utilizados para consultar,
// generar y descargar comprobantes comerciales.
public final class DatosComprobante {

    // Impide crear instancias de la clase contenedora.
    private DatosComprobante() {
    }

    // RESUMEN DEL COMPROBANTE

    // Contiene la información comercial disponible
    // para los usuarios previamente autorizados.
    public record Resumen(

        Long idComprobante,

        Long idVenta,

        Long idPedido,

        String numeroComprobante,

        TipoVenta tipoVenta,

        EstadoVenta estadoVenta,

        EstadoComprobante estadoComprobante,

        BigDecimal totalVenta,

        LocalDateTime fechaVenta,

        LocalDateTime fechaGeneracion,

        LocalDateTime fechaAnulacion,

        boolean disponibleParaDescarga

    ) {
    }

    // CONSULTA PAGINADA

    // Permite consultar comprobantes por páginas
    // sin recuperar todos los registros simultáneamente.
    public record Pagina(

        List<Resumen> comprobantes,

        int pagina,

        int limite,

        long totalRegistros,

        int totalPaginas,

        boolean primera,

        boolean ultima

    ) {

        // Protege la colección frente a modificaciones.
        public Pagina {

            comprobantes = List.copyOf(comprobantes);
        }
    }

    // INFORMACIÓN ADMINISTRATIVA

    // Incluye los datos técnicos necesarios
    // para supervisar la generación de documentos.
    public record Administracion(

        Resumen comprobante,

        Integer cantidadIntentos,

        LocalDateTime fechaUltimoIntento,

        String ultimoErrorGeneracion,

        String hashArchivoPdf,

        String motivoAnulacion

    ) {
    }

    // RESULTADO DE GENERACIÓN

    // Informa el estado del comprobante
    // después de un intento de generación.
    public record ResultadoGeneracion(

        Long idComprobante,

        String numeroComprobante,

        EstadoComprobante estadoActual,

        Integer cantidadIntentos,

        LocalDateTime fechaGeneracion,

        boolean generado

    ) {
    }

    // RESULTADO INTERNO DE DESCARGA

    // Contiene los bytes previamente verificados
    // que serán entregados por el controlador HTTP.
    //
    // No contiene la ruta física del archivo.
    public record Descarga(

        String nombreArchivo,

        byte[] contenido

    ) {

        // Protege el contenido original del documento.
        public Descarga {

            if (nombreArchivo == null
                    || nombreArchivo.isBlank()) {

                throw new IllegalArgumentException(
                    "El nombre del archivo es obligatorio"
                );
            }

            if (contenido == null
                    || contenido.length == 0) {

                throw new IllegalArgumentException(
                    "El documento no contiene información"
                );
            }

            contenido = contenido.clone();
        }

        // Devuelve una copia para impedir cambios
        // sobre los bytes previamente verificados.
        @Override
        public byte[] contenido() {

            return contenido.clone();
        }
    }
}