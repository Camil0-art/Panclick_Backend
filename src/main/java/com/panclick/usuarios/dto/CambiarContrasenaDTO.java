package com.panclick.usuarios.dto;

// Anotaciones para controlar la exposición de datos mediante JSON.
import com.fasterxml.jackson.annotation.JsonProperty;

// Anotaciones para validar los campos recibidos.
import jakarta.validation.constraints.*;

// Record que recibe los datos necesarios para cambiar la contraseña.
public record CambiarContrasenaDTO(

    // Contraseña actual obligatoria.
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @NotBlank(message = "La contraseña actual es obligatoria")
    @Size(
        max = 72,
        message = "La contraseña actual supera la longitud permitida"
    )
    String contrasenaActual,

    // Nueva contraseña obligatoria.
    // El servicio exige al menos 8 caracteres y permite hasta 72 bytes UTF-8.
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @NotBlank(message = "La nueva contraseña es obligatoria")
    @Size(
        max = 72,
        message = "La nueva contraseña supera la longitud permitida"
    )
    String nuevaContrasena,

    // Confirmación obligatoria de la nueva contraseña.
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @NotBlank(message = "Debes confirmar la nueva contraseña")
    @Size(
        max = 72,
        message = "La confirmación supera la longitud permitida"
    )
    String confirmarContrasena

) {

    // Evita exponer las contraseñas al imprimir el objeto.
    @Override
    public String toString() {

        return "CambiarContrasenaDTO[datos protegidos]";
    }
}
