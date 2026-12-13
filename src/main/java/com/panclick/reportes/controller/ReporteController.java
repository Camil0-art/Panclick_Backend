package com.panclick.reportes.controller;

import java.time.LocalDate;
import java.nio.charset.StandardCharsets;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.panclick.reportes.dto.DatosReporte.Formato;
import com.panclick.reportes.dto.DatosReporte.Reporte;
import com.panclick.reportes.dto.DatosReporte.TipoPeriodo;
import com.panclick.reportes.service.ReporteService;
import com.panclick.reportes.service.GeneradorReportePdfService;
import com.panclick.reportes.service.GeneradorReporteExcelService;

// Expone las operaciones de consulta y descarga
// de reportes administrativos mediante la API REST.
//
// Todas las operaciones requieren el rol ADMINISTRADOR.
@RestController
@RequestMapping("/api/admin/reportes")
@PreAuthorize("hasRole('ADMINISTRADOR')")
public class ReporteController {

    // TIPOS DE CONTENIDO

    private static final MediaType TIPO_EXCEL =
            MediaType.parseMediaType(
                    "application/vnd.openxmlformats-"
                    + "officedocument.spreadsheetml.sheet"
            );

    // DEPENDENCIAS

    private final ReporteService reportes;

    private final GeneradorReportePdfService generadorPdf;

    private final GeneradorReporteExcelService generadorExcel;

    // Constructor para integrar los servicios
    // de consulta y generación de documentos.
    public ReporteController(
            ReporteService reportes,
            GeneradorReportePdfService generadorPdf,
            GeneradorReporteExcelService generadorExcel) {

        this.reportes = reportes;
        this.generadorPdf = generadorPdf;
        this.generadorExcel = generadorExcel;
    }

    // CONSULTAR REPORTE

    // Devuelve los resultados comerciales en JSON
    // para su visualización desde el frontend.
    @GetMapping
    public ResponseEntity<Reporte> consultar(

            @RequestParam(
                    defaultValue = "DIARIO"
            )
            TipoPeriodo tipo,

            @RequestParam(required = false)
            @DateTimeFormat(
                    iso = DateTimeFormat.ISO.DATE
            )
            LocalDate fechaReferencia,

            @RequestParam(required = false)
            @DateTimeFormat(
                    iso = DateTimeFormat.ISO.DATE
            )
            LocalDate fechaInicial,

            @RequestParam(required = false)
            @DateTimeFormat(
                    iso = DateTimeFormat.ISO.DATE
            )
            LocalDate fechaFinal) {

        // Consulta las operaciones comerciales
        // correspondientes al periodo solicitado.
        Reporte reporte = reportes.generar(
                tipo,
                fechaReferencia,
                fechaInicial,
                fechaFinal
        );

        // Evita almacenar información administrativa
        // en la caché del navegador.
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(reporte);
    }

    // DESCARGAR REPORTE

    // Genera y devuelve el documento solicitado
    // en formato PDF o Excel XLSX.
    @GetMapping("/descarga")
    public ResponseEntity<byte[]> descargar(

            @RequestParam
            Formato formato,

            @RequestParam(
                    defaultValue = "DIARIO"
            )
            TipoPeriodo tipo,

            @RequestParam(required = false)
            @DateTimeFormat(
                    iso = DateTimeFormat.ISO.DATE
            )
            LocalDate fechaReferencia,

            @RequestParam(required = false)
            @DateTimeFormat(
                    iso = DateTimeFormat.ISO.DATE
            )
            LocalDate fechaInicial,

            @RequestParam(required = false)
            @DateTimeFormat(
                    iso = DateTimeFormat.ISO.DATE
            )
            LocalDate fechaFinal) {

        // Obtiene los datos actualizados del reporte.
        Reporte reporte = reportes.generar(
                tipo,
                fechaReferencia,
                fechaInicial,
                fechaFinal
        );

        byte[] contenido;

        MediaType tipoContenido;

        String extension;

        // Selecciona el generador correspondiente
        // al formato solicitado por el administrador.
        switch (formato) {

            case PDF -> {

                contenido = generadorPdf.generar(reporte);

                tipoContenido = MediaType.APPLICATION_PDF;

                extension = ".pdf";
            }

            case XLSX -> {

                contenido = generadorExcel.generar(reporte);

                tipoContenido = TIPO_EXCEL;

                extension = ".xlsx";
            }

            default -> throw new IllegalArgumentException(
                    "Formato de reporte no permitido"
            );
        }

        // Construye un nombre identificable
        // utilizando las fechas reales del periodo.
        String nombreArchivo = construirNombre(
                reporte,
                extension
        );

        // Configura la respuesta como archivo descargable.
        ContentDisposition disposicion =
                ContentDisposition.attachment()
                        .filename(
                                nombreArchivo,
                                StandardCharsets.UTF_8
                        )
                        .build();

        return ResponseEntity.ok()
                .contentType(tipoContenido)
                .contentLength(contenido.length)
                .cacheControl(CacheControl.noStore())
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        disposicion.toString()
                )
                .header(
                        "X-Content-Type-Options",
                        "nosniff"
                )
                .body(contenido);
    }

    // NOMBRE DEL ARCHIVO

    // Genera nombres utilizando únicamente valores
    // controlados por el sistema.
    private String construirNombre(
            Reporte reporte,
            String extension) {

        return "Panclick_Reporte_"
                + reporte.periodo().tipo().name()
                + "_"
                + reporte.periodo().fechaInicial()
                + "_"
                + reporte.periodo().fechaFinal()
                + extension;
    }
}