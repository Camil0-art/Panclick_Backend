// Paquete de los servicios del módulo de usuarios.
package com.panclick.usuarios.service;

// Herramientas para generar tokens aleatorios y hashes seguros.
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

// Permite identificar la clase como un servicio de Spring.
import org.springframework.stereotype.Service;

// Servicio encargado de generar y proteger los tokens de seguridad.
@Service
public class TokenService {

    // Longitud del token: 32 bytes, equivalentes a 256 bits.
    private static final int LONGITUD_TOKEN = 32;

    // Generador de números aleatorios criptográficamente seguros.
    private final SecureRandom secureRandom =
            new SecureRandom();

    // Genera un token aleatorio de seguridad.
    public String generarToken() {

        // Crea un arreglo de 32 bytes.
        byte[] bytes = new byte[LONGITUD_TOKEN];

        // Llena el arreglo con valores aleatorios seguros.
        secureRandom.nextBytes(bytes);

        // Convierte los bytes en un token de 43 caracteres,
        // compatible con URLs y sin caracteres de relleno.
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bytes);
    }

    // Comprueba que el token no sea nulo y tenga el formato esperado.
    public boolean esTokenValido(String token) {

        return token != null
                && token.matches("^[A-Za-z0-9_-]{43}$");
    }

    // Genera un hash SHA-256 para proteger el token.
    public String generarHash(String token) {

        // Verifica el formato del token antes de generar su hash.
        if (!esTokenValido(token)) {
            throw new IllegalArgumentException(
                "El formato del token no es válido");
        }

        try {

            // Obtiene una instancia del algoritmo SHA-256.
            MessageDigest digest =
                    MessageDigest.getInstance("SHA-256");

            // Convierte el token a bytes UTF-8 y genera su hash.
            byte[] hash = digest.digest(
                token.getBytes(StandardCharsets.UTF_8)
            );

            // Convierte el hash en una cadena hexadecimal de 64 caracteres.
            return HexFormat.of().formatHex(hash);

        } catch (NoSuchAlgorithmException e) {

            // Controla el error si el algoritmo no está disponible.
            throw new IllegalStateException(
                "No fue posible proteger el token", e);
        }
    }
}