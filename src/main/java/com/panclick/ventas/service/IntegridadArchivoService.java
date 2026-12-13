package com.panclick.ventas.service;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import org.springframework.stereotype.Service;

// Calcula y verifica las huellas digitales SHA-256
// de los archivos generados por Panclick.
@Service
public class IntegridadArchivoService {

    // CONSTANTES

    // Algoritmo utilizado para verificar la integridad.
    private static final String ALGORITMO = "SHA-256";

    // Formato hexadecimal de una huella SHA-256.
    private static final String FORMATO_HASH =
        "[0-9a-f]{64}";

    // GENERACIÓN DE LA HUELLA

    // Calcula una huella hexadecimal de 64 caracteres
    // a partir del contenido original del archivo.
    public String calcularSha256(byte[] contenido) {

        validarContenido(contenido);

        return HexFormat.of().formatHex(
            calcularDigest(contenido)
        );
    }

    // VERIFICACIÓN DE INTEGRIDAD

    // Compara la huella almacenada en MySQL con
    // la huella calculada sobre el archivo recuperado.
    public boolean verificarSha256(
            byte[] contenido,
            String hashEsperado) {

        validarContenido(contenido);

        if (hashEsperado == null
                || !hashEsperado.matches(FORMATO_HASH)) {

            return false;
        }

        byte[] esperado =
            HexFormat.of().parseHex(hashEsperado);

        byte[] calculado =
            calcularDigest(contenido);

        return MessageDigest.isEqual(
            esperado,
            calculado
        );
    }

    // CÁLCULO INTERNO

    // Crea una instancia independiente del algoritmo
    // para evitar compartir estado entre solicitudes.
    private byte[] calcularDigest(byte[] contenido) {

        try {

            MessageDigest digest =
                MessageDigest.getInstance(ALGORITMO);

            return digest.digest(contenido);

        } catch (NoSuchAlgorithmException excepcion) {

            throw new IllegalStateException(
                "El algoritmo SHA-256 no está disponible",
                excepcion
            );
        }
    }

    // VALIDACIÓN DEL CONTENIDO

    // Impide calcular huellas de documentos inexistentes
    // o archivos sin contenido.
    private void validarContenido(byte[] contenido) {

        if (contenido == null
                || contenido.length == 0) {

            throw new IllegalArgumentException(
                "El archivo no contiene información"
            );
        }
    }
}