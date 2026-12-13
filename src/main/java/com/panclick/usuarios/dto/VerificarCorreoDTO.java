// Paquete de los DTO del módulo de usuarios.
package com.panclick.usuarios.dto;

// Importa las anotaciones para validar los datos recibidos.
import jakarta.validation.constraints.*;

// Record que recibe el token para verificar el correo electrónico.
public record VerificarCorreoDTO(

    // Token obligatorio de exactamente 43 caracteres.
    // Permite letras, números, guiones y guiones bajos.
    @NotBlank(message = "El token es obligatorio")
    @Pattern(
        regexp = "^[A-Za-z0-9_-]{43}$",
        message = "El token no es válido"
    )
    String token

) {

    // Sobrescribe toString() para evitar exponer
    // el token de seguridad al imprimir el objeto.
    @Override
    public String toString() {
        return "VerificarCorreoDTO[datos protegidos]";
    }
}