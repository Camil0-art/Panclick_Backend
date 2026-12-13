package com.panclick.usuarios.dto;

// Anotaciones para controlar los datos JSON.
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

// Anotaciones para validar los campos recibidos.
import jakarta.validation.constraints.*;
import org.hibernate.validator.constraints.CodePointLength;

// Record que recibe los datos necesarios para registrar un cliente.
public record RegistroUsuarioDTO(

    // Nombre obligatorio de 2 a 100 caracteres.
    // Permite letras, tildes, espacios, guiones y apóstrofes.
    @NotBlank(message = "El nombre es obligatorio")
    @CodePointLength(
        min = 2,
        max = 100,
        message = "El nombre debe tener entre 2 y 100 caracteres"
    )
    @Pattern(
        regexp = "^(?=.*\\p{L})[\\p{L}\\p{M} '\\u2019-]+$",
        message = "El nombre contiene caracteres no permitidos"
    )
    String nombre,

    // Apellido obligatorio de 2 a 100 caracteres.
    @NotBlank(message = "El apellido es obligatorio")
    @CodePointLength(
        min = 2,
        max = 100,
        message = "El apellido debe tener entre 2 y 100 caracteres"
    )
    @Pattern(
        regexp = "^(?=.*\\p{L})[\\p{L}\\p{M} '\\u2019-]+$",
        message = "El apellido contiene caracteres no permitidos"
    )
    String apellido,

    // Correo obligatorio, con formato válido.
    @NotBlank(message = "El correo es obligatorio")
    @Email(message = "El correo no es válido")
    @Size(
        max = 254,
        message = "El correo no puede superar 254 caracteres"
    )
    String correo,

    // Teléfono colombiano obligatorio de 10 dígitos.
    @NotBlank(message = "El teléfono es obligatorio")
    @Pattern(
        regexp = "^3[0-9]{9}$",
        message = "El teléfono debe tener 10 dígitos e iniciar por 3"
    )
    String telefono,

    // Contraseña obligatoria.
    // El servicio exige al menos 8 caracteres y permite hasta 72 bytes UTF-8.
    // WRITE_ONLY impide devolver la contraseña mediante JSON.
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @NotBlank(message = "La contraseña es obligatoria")
    @Size(
        max = 72,
        message = "La contraseña supera la longitud permitida"
    )
    String contrasena,

    // Confirmación obligatoria de la contraseña.
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @NotBlank(message = "Debes confirmar la contraseña")
    @Size(
        max = 72,
        message = "La confirmación supera la longitud permitida"
    )
    String confirmarContrasena,

    // Exige la declaración de mayoría de edad.
    @AssertTrue(message = "Debes declarar que eres mayor de edad")
    boolean declaraMayoriaDeEdad,

    // Exige autorización expresa para tratar los datos personales.
    @AssertTrue(message = "Debes autorizar el tratamiento de datos")
    boolean autorizaTratamientoDatos,

    // Identificador obligatorio de la política de privacidad.
    @NotNull(message = "La política de privacidad es obligatoria")
    @Positive(message = "El identificador de la política no es válido")
    Long idPolitica

) {

    // Normaliza el correo antes de aplicar las validaciones.
    public RegistroUsuarioDTO {

        if (correo != null) {

            correo = correo.strip()
                    .toLowerCase(java.util.Locale.ROOT);
        }
    }

    // Comprueba que ambas contraseñas coincidan exactamente.
    @JsonIgnore
    @AssertTrue(message = "Las contraseñas no coinciden")
    public boolean isContrasenasCoincidentes() {

        return contrasena != null
                && contrasena.equals(confirmarContrasena);
    }

    // Evita exponer los datos personales y las contraseñas
    // cuando se imprime el objeto.
    @Override
    public String toString() {

        return "RegistroUsuarioDTO[datos protegidos]";
    }
}
