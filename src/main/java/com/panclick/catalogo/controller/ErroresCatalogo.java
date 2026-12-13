package com.panclick.catalogo.controller;

import org.springframework.dao.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import com.panclick.usuarios.service.RecursoNoEncontradoException;

// El catálogo responde sin revelar SQL, valores recibidos ni trazas internas.
@RestControllerAdvice(basePackageClasses = {CategoriaController.class, com.panclick.carrito.controller.CarritoController.class})
public class ErroresCatalogo {
    @ExceptionHandler(RecursoNoEncontradoException.class) @ResponseStatus(HttpStatus.NOT_FOUND)
    public void inexistente() {}

    @ExceptionHandler({IllegalArgumentException.class, MethodArgumentNotValidException.class,
            HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public void solicitudInvalida() {}

    @ExceptionHandler({DataIntegrityViolationException.class, ConcurrencyFailureException.class, IllegalStateException.class})
    @ResponseStatus(HttpStatus.CONFLICT)
    public void conflicto() {}
}
