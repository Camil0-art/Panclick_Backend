package com.panclick.usuarios.model;

import com.fasterxml.jackson.annotation.JsonCreator;

// Clasificación declarada al sustituir una política con aprobación del propietario.
public enum TipoCambioPolitica {
    MATERIAL,
    EDITORIAL;

    // Los ordinales JSON no sirven como declaración del tipo de cambio.
    @JsonCreator
    public static TipoCambioPolitica desdeNombre(String nombre) {
        return valueOf(nombre);
    }
}
