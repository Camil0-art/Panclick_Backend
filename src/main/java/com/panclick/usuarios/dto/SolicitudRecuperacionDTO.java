// Paquete de los DTO del módulo de usuarios.
package com.panclick.usuarios.dto;

// Importa las anotaciones para validar los datos recibidos.
import jakarta.validation.constraints.*;

// Record que recibe el correo para solicitar la recuperación de contraseña.
public record SolicitudRecuperacionDTO(

    // @NotBlank: exige que el correo no sea nulo ni esté vacío.
    // @Email: comprueba el formato del correo electrónico.
    // @Size: limita su longitud a 254 caracteres.
    @NotBlank(message = "El correo es obligatorio")
    @Email(message = "El correo no es válido")
    @Size(max = 254)
    String correo

) {
    // Normaliza el correo antes de aplicar las restricciones de Jakarta Validation.
    public SolicitudRecuperacionDTO {
        if (correo != null) correo = correo.strip().toLowerCase(java.util.Locale.ROOT);
    }

}