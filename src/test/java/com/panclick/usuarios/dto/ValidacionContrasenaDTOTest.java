package com.panclick.usuarios.dto;

// Importaciones para comprobar los resultados de las pruebas.
import static org.junit.jupiter.api.Assertions.*;

// Componentes para validar las restricciones de los DTO.
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

// Componentes utilizados para las pruebas automatizadas.
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

// Comprueba la compatibilidad de los DTO con las
// reglas de longitud de contraseñas en bytes UTF-8.
class ValidacionContrasenaDTOTest {

    // Fábrica encargada de crear el validador.
    private static ValidatorFactory fabrica;

    // Validador de las restricciones de Jakarta Validation.
    private static Validator validador;

    // Inicializa el validador antes de ejecutar las pruebas.
    @BeforeAll
    static void configurar() {

        fabrica = Validation
                .buildDefaultValidatorFactory();

        validador = fabrica.getValidator();
    }

    // Libera los recursos utilizados por el validador.
    @AfterAll
    static void finalizar() {

        fabrica.close();
    }

    // CP-C01-23.
    // Comprueba que el registro permita una contraseña
    // de cuatro caracteres que ocupan ocho bytes UTF-8.
    @Test
    void aceptarContrasenaUnicodeEnRegistro() {

        RegistroUsuarioDTO datos =
                new RegistroUsuarioDTO(
                    "Usuario",
                    "Prueba",
                    "usuario@example.invalid",
                    "3000000000",
                    "áéíó",
                    "áéíó",
                    true,
                    true,
                    1L
                );

        assertTrue(
                validador.validate(datos).isEmpty());
    }

    // CP-C01-24.
    // Comprueba que el cambio de contraseña permita
    // una contraseña Unicode de ocho bytes.
    @Test
    void aceptarContrasenaUnicodeEnCambio() {

        CambiarContrasenaDTO datos =
                new CambiarContrasenaDTO(
                    "Anterior123!",
                    "áéíó",
                    "áéíó"
                );

        assertTrue(
                validador.validate(datos).isEmpty());
    }

    // CP-C01-25.
    // Comprueba que el restablecimiento permita
    // una contraseña Unicode de ocho bytes.
    @Test
    void aceptarContrasenaUnicodeEnRestablecimiento() {

        RestablecerContrasenaDTO datos =
                new RestablecerContrasenaDTO(
                    "A".repeat(43),
                    "áéíó",
                    "áéíó"
                );

        assertTrue(
                validador.validate(datos).isEmpty());
    }

    // CP-C01-26.
    // Comprueba que el registro permita dos emojis
    // que ocupan un total de ocho bytes UTF-8.
    @Test
    void aceptarEmojisEnRegistro() {

        RegistroUsuarioDTO datos =
                new RegistroUsuarioDTO(
                    "Usuario",
                    "Prueba",
                    "usuario@example.invalid",
                    "3000000000",
                    "🍞🥐",
                    "🍞🥐",
                    true,
                    true,
                    1L
                );

        assertTrue(
                validador.validate(datos).isEmpty());
    }

    // CP-C01-27.
    // Comprueba que el cambio de contraseña
    // rechace una nueva contraseña vacía.
    @Test
    void rechazarContrasenaVaciaEnCambio() {

        CambiarContrasenaDTO datos =
                new CambiarContrasenaDTO(
                    "Anterior123!",
                    "",
                    ""
                );

        assertFalse(
                validador.validate(datos).isEmpty());
    }

    // CP-C01-28.
    // Comprueba que el registro rechace contraseñas
    // que no coincidan con su confirmación.
    @Test
    void rechazarConfirmacionDiferenteEnRegistro() {

        RegistroUsuarioDTO datos =
                new RegistroUsuarioDTO(
                    "Usuario",
                    "Prueba",
                    "usuario@example.invalid",
                    "3000000000",
                    "áéíó",
                    "áéíú",
                    true,
                    true,
                    1L
                );

        assertFalse(
                validador.validate(datos).isEmpty());
    }

    // CP-C01-29.
    // Comprueba que el restablecimiento rechace
    // un token con formato incorrecto.
    @Test
    void rechazarTokenInvalidoEnRestablecimiento() {

        RestablecerContrasenaDTO datos =
                new RestablecerContrasenaDTO(
                    "token-invalido",
                    "áéíó",
                    "áéíó"
                );

        assertFalse(
                validador.validate(datos).isEmpty());
    }
}