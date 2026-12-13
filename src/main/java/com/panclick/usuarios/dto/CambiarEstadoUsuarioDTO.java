// Paquete de los DTO del módulo de usuarios.
package com.panclick.usuarios.dto;

// Importa las anotaciones para validar los datos recibidos.
import jakarta.validation.constraints.*;

// Record que recibe el nuevo estado de la cuenta del usuario.
public record CambiarEstadoUsuarioDTO(

    // @NotNull: exige que se indique el estado de la cuenta.
    // true: cuenta activa. false: cuenta desactivada.
    @NotNull(message = "El estado de la cuenta es obligatorio")
    Boolean estaActivo

) {}