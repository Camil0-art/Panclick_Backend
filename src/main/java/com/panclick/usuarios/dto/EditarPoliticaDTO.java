package com.panclick.usuarios.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.NotBlank;
import org.hibernate.validator.constraints.CodePointLength;

// La edición reemplaza ambos campos del borrador y mantiene los datos de identidad.
public record EditarPoliticaDTO(@NotBlank @CodePointLength(max = 150) String titulo,
        @NotBlank String contenido) {

    // Rechaza intentos de enviar la versión, el estado u otros campos administrados.
    @JsonAnySetter
    public void rechazarCampoDesconocido(String campo, Object valor) {
        throw new IllegalArgumentException("Campo de edición de política no permitido");
    }
}
