// Paquete de los DTO del módulo de usuarios.
package com.panclick.usuarios.dto;

// Importa las anotaciones para validar los datos recibidos.
import jakarta.validation.constraints.*;

// Record que recibe el identificador del rol que se asignará al usuario.
public record AsignarRolDTO(

    // @NotNull: exige que el identificador no sea nulo.
    // @Positive: exige que sea mayor que cero.
    @NotNull(message = "El rol es obligatorio")
    @Positive(message = "El identificador del rol no es válido")
    Long idRol

) {}