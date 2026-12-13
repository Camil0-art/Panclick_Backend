package com.panclick.usuarios.service;

// Usada en consultas de recursos identificados después de autorizar al solicitante.
public class RecursoNoEncontradoException extends IllegalArgumentException {
    public RecursoNoEncontradoException(String mensaje) {
        super(mensaje);
    }
}
