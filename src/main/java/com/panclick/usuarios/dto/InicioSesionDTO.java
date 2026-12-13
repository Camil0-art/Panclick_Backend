package com.panclick.usuarios.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// Recibe las credenciales de inicio de sesión
public record InicioSesionDTO(

    @NotBlank(message = "El correo es obligatorio")
    @Email(message = "El correo no es válido")
    @Size(max = 254, message = "El correo no puede superar 254 caracteres")
    String correo,

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @NotBlank(message = "La contraseña es obligatoria")
    @Size(max = 72, message = "La contraseña no puede superar 72 caracteres")
    String contrasena

) {
    // Normaliza el correo antes de aplicar las restricciones de Jakarta Validation.
    public InicioSesionDTO {
        if (correo != null) correo = correo.strip().toLowerCase(java.util.Locale.ROOT);
    }


    // Evitar la exposición de las credenciales
    @Override
    public String toString() {
        return "InicioSesionDTO[datos protegidos]";
    }
}