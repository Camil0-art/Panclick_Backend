package com.panclick.pedidos.controller;

import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.LockTimeoutException;
import jakarta.persistence.PessimisticLockException;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.ConcurrencyFailureException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.http.converter
    .HttpMessageNotReadableException;

import org.springframework.security.access.AccessDeniedException;

import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import org.springframework.web.method.annotation
    .MethodArgumentTypeMismatchException;

import com.panclick.pedidos.dto.DatosConsultaPedido.ErrorPedido;

import com.panclick.pedidos.service
    .CotizacionPedidoInvalidaException;

// Gestiona las respuestas de error correspondientes
// a las operaciones del controlador de pedidos.
@RestControllerAdvice(
    assignableTypes = PedidoController.class
)
public class ErroresPedido {

    // SOLICITUDES INVÁLIDAS

    // Gestiona los datos que no cumplen
    // las validaciones de entrada.
    @ExceptionHandler(
        IllegalArgumentException.class
    )
    public ResponseEntity<ErrorPedido>
            solicitudInvalida(
                IllegalArgumentException excepcion) {

        return responder(
            HttpStatus.BAD_REQUEST,
            "SOLICITUD_INVALIDA",
            "Revise los datos proporcionados"
        );
    }

    // Gestiona solicitudes JSON incorrectas
    // o parámetros que no pueden convertirse.
    @ExceptionHandler({
        HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class
    })
    public ResponseEntity<ErrorPedido>
            formatoInvalido(Exception excepcion) {

        return responder(
            HttpStatus.BAD_REQUEST,
            "FORMATO_INVALIDO",
            "El formato de la solicitud no es válido"
        );
    }

    // CONTROL DE ACCESO

    // Gestiona operaciones que el usuario autenticado
    // no está autorizado a realizar.
    @ExceptionHandler(
        AccessDeniedException.class
    )
    public ResponseEntity<ErrorPedido>
            accesoDenegado(
                AccessDeniedException excepcion) {

        return responder(
            HttpStatus.FORBIDDEN,
            "ACCESO_DENEGADO",
            "No tiene autorización para esta operación"
        );
    }

    // RECURSOS NO DISPONIBLES

    // No diferencia entre un pedido inexistente
    // y un pedido perteneciente a otro usuario.
    @ExceptionHandler(
        EntityNotFoundException.class
    )
    public ResponseEntity<ErrorPedido>
            recursoNoDisponible(
                EntityNotFoundException excepcion) {

        return responder(
            HttpStatus.NOT_FOUND,
            "RECURSO_NO_DISPONIBLE",
            "El recurso solicitado no está disponible"
        );
    }

    // COTIZACIONES

    // Gestiona cotizaciones expiradas, consumidas,
    // invalidadas o pertenecientes a otra sesión.
    @ExceptionHandler(
        CotizacionPedidoInvalidaException.class
    )
    public ResponseEntity<ErrorPedido>
            cotizacionInvalida(
                CotizacionPedidoInvalidaException excepcion) {

        return responder(
            HttpStatus.CONFLICT,
            "COTIZACION_INVALIDA",
            "Solicite y acepte una nueva cotización"
        );
    }

    // CONFLICTOS COMERCIALES

    // Gestiona condiciones comerciales que impiden
    // completar una operación.
    @ExceptionHandler(
        IllegalStateException.class
    )
    public ResponseEntity<ErrorPedido>
            conflictoComercial(
                IllegalStateException excepcion) {

        return responder(
            HttpStatus.CONFLICT,
            "OPERACION_NO_DISPONIBLE",
            "No es posible completar la operación "
            + "con las condiciones actuales"
        );
    }

    // CONCURRENCIA

    // Gestiona conflictos provocados por operaciones
    // simultáneas o esperas de bloqueo.
    @ExceptionHandler({
        ConcurrencyFailureException.class,
        LockTimeoutException.class,
        PessimisticLockException.class
    })
    public ResponseEntity<ErrorPedido>
            conflictoConcurrente(
                Exception excepcion) {

        return responder(
            HttpStatus.CONFLICT,
            "CONFLICTO_CONCURRENCIA",
            "La información está siendo actualizada. "
            + "Consulte nuevamente las condiciones"
        );
    }

    // INTEGRIDAD DE DATOS

    // Gestiona restricciones de integridad sin exponer
    // nombres de tablas, índices ni consultas SQL.
    @ExceptionHandler(
        DataIntegrityViolationException.class
    )
    public ResponseEntity<ErrorPedido>
            conflictoIntegridad(
                DataIntegrityViolationException excepcion) {

        return responder(
            HttpStatus.CONFLICT,
            "CONFLICTO_INTEGRIDAD",
            "La operación no pudo completarse"
        );
    }

    // CONSTRUCCIÓN DE RESPUESTAS

    // Centraliza la construcción de las respuestas HTTP
    // utilizadas por los manejadores anteriores.
    private ResponseEntity<ErrorPedido> responder(
            HttpStatus estado,
            String codigo,
            String mensaje) {

        return ResponseEntity
            .status(estado)
            .header("Cache-Control", "no-store")
            .body(
                new ErrorPedido(
                    codigo,
                    mensaje
                )
            );
    }
}