// Paquete de los DTO del módulo de usuarios.
package com.panclick.usuarios.dto;

// Importa las anotaciones para validar los datos recibidos.
import jakarta.validation.constraints.*;

// Record que recibe el motivo para revocar una autorización.
public record RevocarAutorizacionDTO(

    // @NotBlank: exige que el motivo no sea nulo ni esté vacío.
    // @Size: limita el motivo a 500 caracteres.
    @NotBlank(message = "El motivo es obligatorio")
    @Size(max = 500, message = "El motivo no puede superar 500 caracteres")
    String motivo

) {}