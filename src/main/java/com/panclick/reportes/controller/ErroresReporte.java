package com.panclick.reportes.controller;

import java.time.DateTimeException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

// Centraliza el tratamiento de errores
// específicos del módulo de reportes.
@RestControllerAdvice(
        assignableTypes = ReporteController.class
)
public class ErroresReporte {

    // REGISTRO DE ERRORES

    private static final Logger REGISTRO =
            LoggerFactory.getLogger(ErroresReporte.class);

    // CONTRATO DE RESPUESTA

    // Representa un error controlado de la API.
    public record ErrorReporte(
            String codigo,
            String mensaje
    ) {
    }

    // PARAMETROS INCORRECTOS

    // Controla los errores de validación
    // producidos por los periodos solicitados.
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorReporte> solicitudInvalida(
            IllegalArgumentException excepcion) {

        return responder(
                HttpStatus.BAD_REQUEST,
                "REPORTE_SOLICITUD_INVALIDA",
                "Los parámetros del reporte no son válidos."
        );
    }

    // Controla las fechas que se encuentran
    // fuera del intervalo temporal permitido.
    @ExceptionHandler(DateTimeException.class)
    public ResponseEntity<ErrorReporte> fechaInvalida(
            DateTimeException excepcion) {

        return responder(
                HttpStatus.BAD_REQUEST,
                "REPORTE_FECHA_INVALIDA",
                "Las fechas solicitadas no son válidas."
        );
    }

    // Controla los parámetros obligatorios
    // que no fueron enviados en la solicitud.
    @ExceptionHandler(
            MissingServletRequestParameterException.class
    )
    public ResponseEntity<ErrorReporte> parametroFaltante(
            MissingServletRequestParameterException excepcion) {

        return responder(
                HttpStatus.BAD_REQUEST,
                "REPORTE_PARAMETRO_OBLIGATORIO",
                "Falta un parámetro obligatorio del reporte."
        );
    }

    // Controla los formatos, fechas y tipos
    // de periodo que no pueden convertirse.
    @ExceptionHandler(
            MethodArgumentTypeMismatchException.class
    )
    public ResponseEntity<ErrorReporte> tipoInvalido(
            MethodArgumentTypeMismatchException excepcion) {

        return responder(
                HttpStatus.BAD_REQUEST,
                "REPORTE_PARAMETRO_INVALIDO",
                "El formato, periodo o fecha no es válido."
        );
    }

    // ERRORES DE GENERACION

    // Controla los errores internos de consolidación
    // o generación de documentos.
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ErrorReporte> errorGeneracion(
            IllegalStateException excepcion) {

        // Registra únicamente información técnica general.
        // No registra datos comerciales ni personales.
        REGISTRO.error(
                "Error durante la generación del reporte: {}",
                excepcion.getClass().getSimpleName()
        );

        return responder(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "REPORTE_ERROR_GENERACION",
                "No fue posible generar el reporte solicitado."
        );
    }

    // CONSTRUCCION DE RESPUESTAS

    // Genera una respuesta uniforme sin exponer
    // consultas SQL, rutas internas o datos sensibles.
    private ResponseEntity<ErrorReporte> responder(
            HttpStatus estado,
            String codigo,
            String mensaje) {

        ErrorReporte error = new ErrorReporte(
                codigo,
                mensaje
        );

        return ResponseEntity.status(estado)
                .cacheControl(CacheControl.noStore())
                .body(error);
    }
}