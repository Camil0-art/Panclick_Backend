package com.panclick.ventas.controller;

import java.util.Map;

import jakarta.persistence.EntityNotFoundException;

import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import org.springframework.security.access.AccessDeniedException;

import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import org.springframework.web.method.annotation
    .MethodArgumentTypeMismatchException;

import com.panclick.ventas.exception
    .ArchivoComprobanteNoDisponibleException;

// Gestiona los errores de las operaciones HTTP
// relacionadas con los comprobantes comerciales.
//
// No divulga excepciones internas, rutas privadas
// ni información perteneciente a otros usuarios.
@RestControllerAdvice(
    assignableTypes = ComprobanteController.class
)
public class ErroresComprobante {

    // SOLICITUDES INVÁLIDAS

    // Controla identificadores, parámetros
    // y valores de paginación incorrectos.
    @ExceptionHandler({

        IllegalArgumentException.class,

        MethodArgumentTypeMismatchException.class

    })
    public ResponseEntity<Map<String, String>>
            solicitudInvalida(Exception excepcion) {

        return responder(

            HttpStatus.BAD_REQUEST,

            "SOLICITUD_INVALIDA",

            "Los datos de la solicitud no son válidos"
        );
    }

    // COMPROBANTES NO ENCONTRADOS

    // Evita distinguir entre documentos inexistentes
    // y documentos pertenecientes a otros usuarios.
    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<Map<String, String>>
            noEncontrado(
                EntityNotFoundException excepcion) {

        return responder(

            HttpStatus.NOT_FOUND,

            "COMPROBANTE_NO_ENCONTRADO",

            "Comprobante no encontrado"
        );
    }

    // ACCESO NO AUTORIZADO

    // Controla operaciones que requieren
    // permisos adicionales del usuario.
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, String>>
            accesoDenegado(
                AccessDeniedException excepcion) {

        return responder(

            HttpStatus.FORBIDDEN,

            "ACCESO_DENEGADO",

            "No tiene permiso para realizar esta operación"
        );
    }

    // CONFLICTOS COMERCIALES

    // Controla estados incompatibles y conflictos
    // de integridad o concurrencia en MySQL.
    @ExceptionHandler({

        IllegalStateException.class,

        DataIntegrityViolationException.class,

        ConcurrencyFailureException.class

    })
    public ResponseEntity<Map<String, String>>
            conflicto(Exception excepcion) {

        return responder(

            HttpStatus.CONFLICT,

            "CONFLICTO_COMPROBANTE",

            "El estado actual del comprobante "
            + "no permite completar la operación"
        );
    }

    // ARCHIVOS NO DISPONIBLES

    // Controla errores de lectura, almacenamiento
    // o verificación de integridad SHA-256.
    @ExceptionHandler(
        ArchivoComprobanteNoDisponibleException.class
    )
    public ResponseEntity<Map<String, String>>
            archivoNoDisponible(
                ArchivoComprobanteNoDisponibleException
                    excepcion) {

        return responder(

            HttpStatus.SERVICE_UNAVAILABLE,

            "ARCHIVO_NO_DISPONIBLE",

            "El documento no está disponible. "
            + "Contacte con la administración"
        );
    }

    // CONSTRUCCIÓN DE RESPUESTAS

    // Devuelve mensajes controlados en formato JSON
    // sin permitir su almacenamiento en caché.
    private ResponseEntity<Map<String, String>> responder(

            HttpStatus estado,

            String codigo,

            String mensaje) {

        return ResponseEntity.status(estado)

            .contentType(MediaType.APPLICATION_JSON)

            .cacheControl(CacheControl.noStore())

            .body(

                Map.of(

                    "codigo", codigo,

                    "mensaje", mensaje
                )
            );
    }
}
