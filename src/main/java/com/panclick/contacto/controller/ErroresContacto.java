package com.panclick.contacto.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.http.converter.HttpMessageNotReadableException;

import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

// Gestiona los errores del formulario de contacto.
//
// No registra ni devuelve los valores personales
// ingresados por el usuario.
@RestControllerAdvice(
        assignableTypes = ContactoController.class
)
public class ErroresContacto {

    // CONTRATO DE ERROR

    public record ErrorContacto(
            String codigo,
            String mensaje
    ) {
    }

    // ERRORES DE VALIDACION

    // Controla las solicitudes que incumplen
    // las restricciones del contrato de datos.
    @ExceptionHandler(
            MethodArgumentNotValidException.class
    )
    public ResponseEntity<ErrorContacto> datosInvalidos(
            MethodArgumentNotValidException excepcion) {

        return responder(
                HttpStatus.BAD_REQUEST,
                "CONTACTO_DATOS_INVALIDOS",
                "Revisa los campos del formulario "
                + "y la autorización de tratamiento."
        );
    }

    // Controla las validaciones adicionales
    // realizadas por el servicio.
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorContacto> solicitudInvalida(
            IllegalArgumentException excepcion) {

        return responder(
                HttpStatus.BAD_REQUEST,
                "CONTACTO_SOLICITUD_INVALIDA",
                "Los datos del formulario no son válidos."
        );
    }

    // Controla solicitudes JSON incorrectas.
    @ExceptionHandler(
            HttpMessageNotReadableException.class
    )
    public ResponseEntity<ErrorContacto> formatoInvalido(
            HttpMessageNotReadableException excepcion) {

        return responder(
                HttpStatus.BAD_REQUEST,
                "CONTACTO_FORMATO_INVALIDO",
                "El formato de la solicitud no es válido."
        );
    }

    // CANAL NO DISPONIBLE

    // Controla la ausencia de una configuración
    // válida para el número comercial.
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ErrorContacto> canalNoDisponible(
            IllegalStateException excepcion) {

        return responder(
                HttpStatus.SERVICE_UNAVAILABLE,
                "CONTACTO_NO_DISPONIBLE",
                "El canal de contacto no está disponible."
        );
    }

    // CONSTRUCCION DE RESPUESTAS

    private ResponseEntity<ErrorContacto> responder(
            HttpStatus estado,
            String codigo,
            String mensaje) {

        return ResponseEntity.status(estado)
                .cacheControl(CacheControl.noStore())
                .body(
                        new ErrorContacto(
                                codigo,
                                mensaje
                        )
                );
    }
}