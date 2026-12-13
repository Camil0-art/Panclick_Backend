package com.panclick.usuarios.service;

// Herramientas para manejar caracteres, bytes y conjuntos de datos.
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

// Componentes de Spring para proteger contraseñas.
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

// Servicio encargado de validar, generar y verificar contraseñas.
@Service
public class ContrasenaService {

    // P-01 mide el mínimo en caracteres Unicode y BCrypt limita el máximo en bytes.
    private static final int MINIMO_CARACTERES = 8;
    private static final int MAXIMO_BYTES = 72;

    // Conjunto de contraseñas comunes que no están permitidas.
    // No debe contener contraseñas reales de usuarios.
    private static final Set<String> CONTRASENAS_COMUNES = Set.of(
        "12345678",
        "123456789",
        "1234567890",
        "87654321",
        "11111111",
        "00000000",
        "password",
        "password123",
        "qwerty123",
        "admin123",
        "administrador",
        "contrasena",
        "contraseña",
        "panclick",
        "panclick123"
    );

    // Componente encargado de generar y verificar hashes.
    private final PasswordEncoder passwordEncoder;

    // Constructor que recibe el PasswordEncoder configurado.
    public ContrasenaService(PasswordEncoder passwordEncoder) {
        this.passwordEncoder = passwordEncoder;
    }

    // Valida la longitud y seguridad de una contraseña nueva.
    public void validarContrasena(String contrasena) {

        // Comprueba que la contraseña sea obligatoria.
        if (contrasena == null || contrasena.isBlank()) {

            throw new IllegalArgumentException(
                "La contraseña es obligatoria"
            );
        }

        // Rechaza secuencias Unicode que no pueden codificarse
        // correctamente mediante UTF-8.
        if (!StandardCharsets.UTF_8.newEncoder()
                .canEncode(contrasena)) {

            throw new IllegalArgumentException(
                "La contraseña contiene caracteres inválidos"
            );
        }

        // Obtiene la longitud real de la contraseña en bytes.
        int cantidadBytes = contrasena
                .getBytes(StandardCharsets.UTF_8).length;

        // Comprueba el límite mínimo aprobado.
        if (contrasena.codePointCount(0, contrasena.length()) < MINIMO_CARACTERES) {

            throw new IllegalArgumentException(
                "La contraseña debe tener mínimo 8 caracteres"
            );
        }

        // Comprueba el límite máximo permitido por BCrypt.
        if (cantidadBytes > MAXIMO_BYTES) {

            throw new IllegalArgumentException(
                "La contraseña no puede superar 72 bytes UTF-8"
            );
        }

        // Comprueba si corresponde a una contraseña común.
        // La conversión a minúsculas solamente se utiliza
        // para consultar la lista de contraseñas prohibidas.
        if (CONTRASENAS_COMUNES.contains(
                contrasena.toLowerCase(Locale.ROOT))) {

            throw new IllegalArgumentException(
                "La contraseña es demasiado común"
            );
        }
    }

    // Comprueba que la contraseña y su confirmación coincidan.
    public void validarConfirmacion(
            String contrasena,
            String confirmacion) {

        if (contrasena == null
                || !contrasena.equals(confirmacion)) {

            throw new IllegalArgumentException(
                "Las contraseñas no coinciden"
            );
        }
    }

    // Comprueba que la contraseña pueda procesarse
    // de manera segura mediante BCrypt.
    private boolean tieneLongitudValida(String contrasena) {

        return contrasena != null
                && StandardCharsets.UTF_8.newEncoder()
                    .canEncode(contrasena)
                && contrasena.getBytes(
                    StandardCharsets.UTF_8
                ).length <= MAXIMO_BYTES;
    }

    // Valida la contraseña antes de generar su hash.
    public String generarHash(String contrasena) {

        // Aplica las reglas de seguridad aprobadas.
        validarContrasena(contrasena);

        // Genera el hash sin modificar la contraseña original.
        return passwordEncoder.encode(contrasena);
    }

    // Conserva el acceso con contraseñas históricas que todavía caben en BCrypt.
    public boolean verificarContrasena(
            String contrasena,
            String hashContrasena) {

        // Rechaza datos vacíos o incompatibles con BCrypt.
        if (contrasena == null
                || contrasena.isBlank()
                || !tieneLongitudValida(contrasena)
                || hashContrasena == null
                || hashContrasena.isBlank()) {

            return false;
        }

        // Compara la contraseña original con el hash almacenado.
        return passwordEncoder.matches(
            contrasena,
            hashContrasena
        );
    }
}
