package com.panclick.contacto.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// Define los datos recibidos y devueltos
// por el formulario público de contacto.
public final class DatosContacto {

    // Impide instanciar la clase contenedora.
    private DatosContacto() {
    }

    // SOLICITUD DE CONTACTO

    // Contiene los datos ingresados por el usuario.
    // Estos datos no se almacenan en la base de datos.
    public record Solicitud(

            @NotBlank(
                    message = "El nombre es obligatorio"
            )
            @Size(
                    min = 2,
                    max = 100,
                    message = "El nombre debe tener entre 2 y 100 caracteres"
            )
            String nombre,

            @NotBlank(
                    message = "El correo es obligatorio"
            )
            @Email(
                    message = "El correo electrónico no es válido"
            )
            @Size(
                    max = 254,
                    message = "El correo supera la longitud permitida"
            )
            String correo,

            @NotBlank(
                    message = "El celular es obligatorio"
            )
            @Pattern(
                    regexp = "^3[0-9]{9}$",
                    message = "El celular debe tener 10 dígitos e iniciar en 3"
            )
            String celular,

            @NotBlank(
                    message = "El asunto es obligatorio"
            )
            @Size(
                    min = 5,
                    max = 100,
                    message = "El asunto debe tener entre 5 y 100 caracteres"
            )
            String asunto,

            @NotBlank(
                    message = "El mensaje es obligatorio"
            )
            @Size(
                    min = 10,
                    max = 2000,
                    message = "El mensaje debe tener entre 10 y 2000 caracteres"
            )
            String mensaje,

            @NotNull(
                    message = "Debe indicar la autorización"
            )
            @AssertTrue(
                    message = "Debe autorizar el tratamiento de los datos"
            )
            Boolean autorizaTratamiento

    ) {
    }

    // RESPUESTA DE CONTACTO

    // Devuelve el enlace que permite abrir WhatsApp.
    // No representa una confirmación de envío.
    public record Respuesta(
            String urlWhatsApp,
            String mensaje
    ) {
    }
}