// Paquete de los DTO del módulo de usuarios.
package com.panclick.usuarios.dto;

// Importa las anotaciones para validar los datos recibidos.
import jakarta.validation.constraints.*;
import org.hibernate.validator.constraints.CodePointLength;

// Record que recibe los datos permitidos para actualizar el perfil.
public record ActualizarPerfilDTO(

    // Nombre obligatorio de 2 a 100 caracteres.
    // Permite letras, acentos, espacios, apóstrofes y guiones.
    @NotBlank(message = "El nombre es obligatorio")
    @CodePointLength(min = 2, max = 100)
    @Pattern(regexp = "^[\\p{L}\\p{M} '\\u2019-]+$")
    String nombre,

    // Apellido obligatorio con las mismas validaciones del nombre.
    @NotBlank(message = "El apellido es obligatorio")
    @CodePointLength(min = 2, max = 100)
    @Pattern(regexp = "^[\\p{L}\\p{M} '\\u2019-]+$")
    String apellido,

    // Teléfono obligatorio de 10 dígitos, comenzando por 3.
    @NotBlank(message = "El teléfono es obligatorio")
    @Pattern(
        regexp = "^3[0-9]{9}$",
        message = "El teléfono debe tener 10 dígitos e iniciar por 3"
    )
    String telefono

) {
    // Rechaza cualquier propiedad ajena al contrato de edición del perfil.
    @com.fasterxml.jackson.annotation.JsonAnySetter
    public void rechazarCampoDesconocido(String campo, Object valor) {
        throw new IllegalArgumentException("Campo de perfil no permitido");
    }
}
