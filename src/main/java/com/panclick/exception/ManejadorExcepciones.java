package com.panclick.exception;

import com.panclick.usuarios.controller.AutenticacionController;
import com.panclick.usuarios.service.UsuarioService;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.*;
import com.panclick.usuarios.controller.UsuarioController;
import com.panclick.usuarios.controller.PrivacidadController;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

// Evita que las respuestas públicas incorporen entradas, consultas o mensajes del motor SQL.
@RestControllerAdvice(assignableTypes = {UsuarioController.class, PrivacidadController.class, AutenticacionController.class})
public class ManejadorExcepciones {
    // Devuelve el mismo acuse que un registro nuevo cuando el correo ya existe.
    @ExceptionHandler(UsuarioService.CorreoRegistradoException.class)
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void registroRecibido() {}

    @ExceptionHandler(com.panclick.usuarios.service.RecursoNoEncontradoException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public void recursoNoEncontrado() {}

    // Los datos o tokens inválidos se comunican sin identificar al titular.
    @ExceptionHandler({IllegalArgumentException.class, IllegalStateException.class, BadCredentialsException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public void solicitudInvalida() {}

    // Maneja entradas rechazadas antes de que el resolutor MVC registre los valores del DTO.
    @ExceptionHandler({MethodArgumentNotValidException.class,
            HandlerMethodValidationException.class, MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public void cuerpoInvalido() {}

    // Ante un conflicto concurrente, la transacción completa se revierte.
    @ExceptionHandler({com.panclick.usuarios.service.ConflictoPrivacidadException.class,
            DataIntegrityViolationException.class, ConcurrencyFailureException.class})
    @ResponseStatus(HttpStatus.CONFLICT)
    public void conflicto() {}
}
