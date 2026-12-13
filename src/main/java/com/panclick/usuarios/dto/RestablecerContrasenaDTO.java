package com.panclick.usuarios.dto;

// Anotaciones para controlar la exposición de datos mediante JSON.
import com.fasterxml.jackson.annotation.JsonProperty;

// Anotaciones para validar los campos recibidos.
import jakarta.validation.constraints.*;

// Record que recibe los datos necesarios para restablecer
// la contraseña mediante un token de recuperación.
public record RestablecerContrasenaDTO(

    // Token obligatorio de exactamente 43 caracteres.
    // Permite letras, números, guiones y guiones bajos.
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @NotBlank(message = "El token es obligatorio")
    @Pattern(
        regexp = "^[A-Za-z0-9_-]{43}$",
        message = "El token no es válido"
    )
    String token,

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
    @NotBlank(message = "Debes confirmar la contraseña")
    @Size(
        max = 72,
        message = "La confirmación supera la longitud permitida"
    )
    String confirmarContrasena

) {

    // Evita exponer el token y las contraseñas
    // cuando se imprime el objeto.
    @Override
    public String toString() {

        return "RestablecerContrasenaDTO[datos protegidos]";
    }
}
