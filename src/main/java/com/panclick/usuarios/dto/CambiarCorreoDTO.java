// Paquete de los DTO del módulo de usuarios.
package com.panclick.usuarios.dto;

// Importa las anotaciones para validar los datos recibidos.
import jakarta.validation.constraints.*;

// Record que recibe los datos necesarios para solicitar el cambio de correo.
public record CambiarCorreoDTO(

    // Nuevo correo obligatorio, con formato válido y máximo 254 caracteres.
    @NotBlank(message = "El nuevo correo es obligatorio")
    @Email(message = "El correo no es válido")
    @Size(max = 254)
    String nuevoCorreo,

    // Contraseña actual obligatoria para confirmar la identidad del usuario.
    @NotBlank(message = "La contraseña actual es obligatoria")
    @Size(max = 72)
    String contrasenaActual

) {
    // Normaliza el correo antes de aplicar las restricciones de Jakarta Validation.
    public CambiarCorreoDTO {
        if (nuevoCorreo != null) nuevoCorreo = nuevoCorreo.strip().toLowerCase(java.util.Locale.ROOT);
    }


    // Sobrescribe toString() para evitar exponer el correo
    // y la contraseña al imprimir el objeto.
    @Override
    public String toString() {
        return "CambiarCorreoDTO[datos protegidos]";
    }
}