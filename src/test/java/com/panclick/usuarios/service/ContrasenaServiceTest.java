package com.panclick.usuarios.service;

// Importaciones para verificar los resultados de las pruebas.
import static org.junit.jupiter.api.Assertions.*;

// Herramienta para comprobar la longitud en bytes UTF-8.
import java.nio.charset.StandardCharsets;

// Componentes utilizados para las pruebas automatizadas.
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// Implementación real del algoritmo BCrypt.
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

// Pruebas específicas de las reglas de seguridad de contraseñas.
class ContrasenaServiceTest {

    // Componente encargado de generar y verificar hashes.
    private BCryptPasswordEncoder passwordEncoder;

    // Servicio que será evaluado durante las pruebas.
    private ContrasenaService contrasenaService;

    // Inicializa los componentes antes de cada prueba.
    @BeforeEach
    void configurar() {

        // Utiliza BCrypt con el factor de trabajo aprobado.
        passwordEncoder = new BCryptPasswordEncoder(12);

        // Inicializa el servicio real de contraseñas.
        contrasenaService = new ContrasenaService(
                passwordEncoder);
    }

    // CP-C01-01.
    // Rechaza siete caracteres aunque sean representables en BCrypt.
    @Test
    void rechazarContrasenaDeSieteBytes() {

        assertThrows(
                IllegalArgumentException.class,
                () -> contrasenaService
                        .validarContrasena("Abcdefg"));
    }

    // CP-C01-02.
    // Acepta una contraseña no común de exactamente 8 bytes.
    @Test
    void aceptarContrasenaDeOchoBytes() {

        assertDoesNotThrow(
                () -> contrasenaService
                        .validarContrasena("Pan8Sol!"));
    }

    // CP-C01-03.
    // Acepta una contraseña de exactamente 72 bytes ASCII.
    @Test
    void aceptarContrasenaDeSetentaYDosBytes() {

        String contrasena = "a".repeat(72);

        assertEquals(
                72,
                contrasena.getBytes(
                        StandardCharsets.UTF_8).length);

        assertDoesNotThrow(
                () -> contrasenaService
                        .validarContrasena(contrasena));
    }

    // CP-C01-04.
    // Rechaza una contraseña superior a 72 bytes ASCII.
    @Test
    void rechazarContrasenaDeSetentaYTresBytes() {

        String contrasena = "a".repeat(73);

        assertThrows(
                IllegalArgumentException.class,
                () -> contrasenaService
                        .validarContrasena(contrasena));
    }

    // CP-C01-05.
    // La longitud en bytes no permite eludir el mínimo de caracteres de P-01.
    @Test
    void rechazarCuatroCaracteresAcentuados() {

        String contrasena = "áéíó";

        assertEquals(
                8,
                contrasena.getBytes(
                        StandardCharsets.UTF_8).length);

        assertThrows(IllegalArgumentException.class,
                () -> contrasenaService
                        .validarContrasena(contrasena));
    }

    // CP-C01-06.
    // Los pares sustitutos representan un solo carácter cada uno.
    @Test
    void rechazarDosEmojis() {

        String contrasena = "🍞🥐";

        assertEquals(
                8,
                contrasena.getBytes(
                        StandardCharsets.UTF_8).length);

        assertThrows(IllegalArgumentException.class,
                () -> contrasenaService
                        .validarContrasena(contrasena));
    }

    @Test
    void aceptarOchoCaracteresUnicode() {
        assertDoesNotThrow(() -> contrasenaService.validarContrasena("🍞🥐ÁéíóúA"));
    }

    @Test
    void permiteVerificarUnaContrasenaHistoricaConMenosCaracteres() {
        String historica = "áéíó";
        assertTrue(contrasenaService.verificarContrasena(historica, passwordEncoder.encode(historica)));
    }

    // CP-C01-07.
    // Acepta caracteres Unicode hasta el máximo de 72 bytes.
    @Test
    void aceptarUnicodeEnLimiteMaximo() {

        String contrasena = "á".repeat(36);

        assertEquals(
                72,
                contrasena.getBytes(
                        StandardCharsets.UTF_8).length);

        assertDoesNotThrow(
                () -> contrasenaService
                        .validarContrasena(contrasena));
    }

    // CP-C01-08.
    // Rechaza caracteres Unicode que superan los 72 bytes.
    @Test
    void rechazarUnicodeSuperiorAlLimiteMaximo() {

        String contrasena = "á".repeat(37);

        assertEquals(
                74,
                contrasena.getBytes(
                        StandardCharsets.UTF_8).length);

        assertThrows(
                IllegalArgumentException.class,
                () -> contrasenaService
                        .validarContrasena(contrasena));
    }

    // CP-C01-09.
    // Rechaza una contraseña incluida en la lista de comunes.
    @Test
    void rechazarContrasenaComun() {

        assertThrows(
                IllegalArgumentException.class,
                () -> contrasenaService
                        .validarContrasena("12345678"));
    }

    // CP-C01-10.
    // Rechaza contraseñas comunes independientemente
    // del uso de mayúsculas y minúsculas.
    @Test
    void rechazarContrasenaComunEnMayusculas() {

        assertThrows(
                IllegalArgumentException.class,
                () -> contrasenaService
                        .validarContrasena("PASSWORD"));
    }

    // CP-C01-11.
    // Rechaza una contraseña nula.
    @Test
    void rechazarContrasenaNula() {

        assertThrows(
                IllegalArgumentException.class,
                () -> contrasenaService
                        .validarContrasena(null));
    }

    // CP-C01-12.
    // Rechaza una contraseña vacía.
    @Test
    void rechazarContrasenaVacia() {

        assertThrows(
                IllegalArgumentException.class,
                () -> contrasenaService
                        .validarContrasena(""));
    }

    // CP-C01-13.
    // Rechaza una contraseña compuesta únicamente por espacios.
    @Test
    void rechazarContrasenaSoloConEspacios() {

        assertThrows(
                IllegalArgumentException.class,
                () -> contrasenaService
                        .validarContrasena("        "));
    }

    // CP-C01-14.
    // Acepta una confirmación idéntica a la contraseña.
    @Test
    void aceptarConfirmacionCoincidente() {

        assertDoesNotThrow(
                () -> contrasenaService.validarConfirmacion(
                        "Pan8Sol!",
                        "Pan8Sol!"));
    }

    // CP-C01-15.
    // Rechaza una confirmación diferente.
    @Test
    void rechazarConfirmacionDiferente() {

        assertThrows(
                IllegalArgumentException.class,
                () -> contrasenaService.validarConfirmacion(
                        "Pan8Sol!",
                        "Pan9Sol!"));
    }

    // CP-C01-16.
    // Rechaza una secuencia Unicode mal formada.
    @Test
    void rechazarUnicodeMalFormado() {

        String contrasena = "Abcdefgh\uD800";

        assertThrows(
                IllegalArgumentException.class,
                () -> contrasenaService
                        .validarContrasena(contrasena));
    }

    // CP-C01-17.
    // Comprueba la generación de un hash BCrypt
    // con factor de trabajo 12.
    @Test
    void generarHashBCryptConFactorDoce() {

        String contrasena = "Pan8Sol!";

        String hash = contrasenaService
                .generarHash(contrasena);

        assertNotNull(hash);

        assertNotEquals(contrasena, hash);

        assertEquals(60, hash.length());

        assertTrue(
                hash.matches(
                        "^\\$2[aby]\\$12\\$[./A-Za-z0-9]{53}$"));

        assertTrue(
                passwordEncoder.matches(contrasena, hash));
    }

    // CP-C01-18.
    // Verifica correctamente una contraseña Unicode.
    @Test
    void verificarContrasenaUnicodeCorrecta() {

        String contrasena = "áéíóÚñ🍞A";

        String hash = contrasenaService
                .generarHash(contrasena);

        assertTrue(
                contrasenaService.verificarContrasena(
                        contrasena,
                        hash));
    }

    // CP-C01-19.
    // Rechaza una contraseña que no corresponde al hash.
    @Test
    void rechazarContrasenaIncorrecta() {

        String hash = contrasenaService
                .generarHash("Pan8Sol!");

        assertFalse(
                contrasenaService.verificarContrasena(
                        "Pan9Sol!",
                        hash));
    }

    // CP-C01-20.
    // Comprueba que los espacios de una contraseña válida
    // se conserven durante la generación y verificación.
    @Test
    void conservarEspaciosDeLaContrasena() {

        String contrasena = " Pan8Sol! ";

        String hash = contrasenaService
                .generarHash(contrasena);

        assertTrue(
                contrasenaService.verificarContrasena(
                        contrasena,
                        hash));

        assertFalse(
                contrasenaService.verificarContrasena(
                        contrasena.strip(),
                        hash));
    }

    // CP-C01-21.
    // Comprueba que una contraseña existente pueda verificarse
    // aunque actualmente esté incluida en la lista de comunes.
    @Test
    void conservarCompatibilidadConHashExistente() {

        String contrasenaAnterior = "password";

        // Simula un hash almacenado antes de aplicar
        // las reglas actuales de creación de contraseñas.
        String hashExistente = passwordEncoder
                .encode(contrasenaAnterior);

        assertTrue(
                contrasenaService.verificarContrasena(
                        contrasenaAnterior,
                        hashExistente));

        // La misma contraseña no debe permitirse
        // para crear una contraseña nueva.
        assertThrows(
                IllegalArgumentException.class,
                () -> contrasenaService
                        .generarHash(contrasenaAnterior));
    }

    // CP-C01-22.
    // Rechaza contraseñas superiores a 72 bytes
    // durante la verificación de un hash.
    @Test
    void rechazarVerificacionSuperiorASetentaYDosBytes() {

        String hash = contrasenaService
                .generarHash("a".repeat(72));

        assertFalse(
                contrasenaService.verificarContrasena(
                        "a".repeat(73),
                        hash));
    }
}
