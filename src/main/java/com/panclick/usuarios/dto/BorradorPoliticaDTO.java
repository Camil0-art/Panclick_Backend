package com.panclick.usuarios.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// Los datos de auditoría y el estado se asignan en el servidor.
public record BorradorPoliticaDTO(@NotBlank @Size(max = 20) String version,
        @NotBlank @Size(max = 150) String titulo, @NotBlank String contenido) {}
