// Paquete de los DTO del módulo de usuarios.
package com.panclick.usuarios.dto;

// Importa las anotaciones para validar los datos recibidos.
import jakarta.validation.constraints.*;

// Record que recibe la autorización para el tratamiento de datos personales.
public record AutorizacionTratamientoDTO(

    // Identificador obligatorio de la política de privacidad, mayor que cero.
    @NotNull(message = "La política es obligatoria")
    @Positive(message = "El identificador de la política no es válido")
    Long idPolitica,

    // @AssertTrue: exige que el usuario acepte el tratamiento de sus datos.
    @AssertTrue(message = "Debes autorizar el tratamiento de datos")
    boolean autorizaTratamientoDatos

) {}