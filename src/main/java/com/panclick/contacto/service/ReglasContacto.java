package com.panclick.contacto.service;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.panclick.contacto.dto.DatosContacto.Solicitud;

// Centraliza las reglas de validación y normalización
// del formulario público de contacto.
@Component
public class ReglasContacto {

    // EXPRESIONES REGULARES

    // Admite letras Unicode, marcas diacríticas,
    // espacios, guiones y apóstrofos.
    private static final Pattern NOMBRE_VALIDO =
            Pattern.compile(
                    "[\\p{L}\\p{M} '\\u2019-]+"
            );

    // Valida los números celulares colombianos.
    private static final Pattern CELULAR_VALIDO =
            Pattern.compile("^3[0-9]{9}$");

    // Validación complementaria del correo.
    private static final Pattern CORREO_VALIDO =
            Pattern.compile(
                    "^[^\\s@]+@[^\\s@]+$"
            );

    // VALIDACION DE LA SOLICITUD

    // Normaliza y verifica todos los campos
    // antes de construir el enlace de WhatsApp.
    public Solicitud validar(Solicitud solicitud) {

        if (solicitud == null) {

            throw new IllegalArgumentException(
                    "La solicitud de contacto es obligatoria"
            );
        }

        // Comprueba la autorización expresa.
        if (!Boolean.TRUE.equals(
                solicitud.autorizaTratamiento())) {

            throw new IllegalArgumentException(
                    "Debe autorizar el tratamiento de los datos"
            );
        }

        String nombre = validarTexto(
                solicitud.nombre(),
                2,
                100,
                "nombre",
                false
        );

        // Comprueba que el nombre contenga letras.
        if (!NOMBRE_VALIDO.matcher(nombre).matches()
                || nombre.codePoints()
                        .noneMatch(Character::isLetter)) {

            throw new IllegalArgumentException(
                    "El nombre contiene caracteres no permitidos"
            );
        }

        String correo = validarTexto(
                solicitud.correo(),
                3,
                254,
                "correo",
                false
        ).toLowerCase(Locale.ROOT);

        if (!CORREO_VALIDO.matcher(correo).matches()) {

            throw new IllegalArgumentException(
                    "El correo electrónico no es válido"
            );
        }

        String celular = validarTexto(
                solicitud.celular(),
                10,
                10,
                "celular",
                false
        );

        if (!CELULAR_VALIDO.matcher(celular).matches()) {

            throw new IllegalArgumentException(
                    "El celular debe iniciar en 3 y tener 10 dígitos"
            );
        }

        String asunto = validarTexto(
                solicitud.asunto(),
                5,
                100,
                "asunto",
                false
        );

        String mensaje = validarTexto(
                solicitud.mensaje(),
                10,
                2000,
                "mensaje",
                true
        );

        // Devuelve una solicitud normalizada.
        return new Solicitud(
                nombre,
                correo,
                celular,
                asunto,
                mensaje,
                true
        );
    }

    // VALIDACION DE TEXTOS

    // Comprueba la longitud y los caracteres
    // permitidos en cada campo.
    private String validarTexto(
            String valor,
            int minimo,
            int maximo,
            String campo,
            boolean permiteSaltos) {

        if (valor == null || valor.isBlank()) {

            throw new IllegalArgumentException(
                    "El campo " + campo + " es obligatorio"
            );
        }

        // Normaliza los saltos de línea.
        String normalizado = valor
                .replace("\r\n", "\n")
                .replace('\r', '\n');

        // Normaliza caracteres Unicode.
        normalizado = Normalizer.normalize(
                normalizado,
                Normalizer.Form.NFC
        ).strip();

        // Calcula la longitud mediante puntos de código.
        int longitud = normalizado.codePointCount(
                0,
                normalizado.length()
        );

        if (longitud < minimo || longitud > maximo) {

            throw new IllegalArgumentException(
                    "La longitud del campo "
                    + campo
                    + " no es válida"
            );
        }

        // Rechaza caracteres de control.
        // Solo el mensaje puede contener saltos de línea.
        boolean contieneCaracteresInvalidos =
                normalizado.codePoints().anyMatch(codigo -> {

                    if (codigo == '\n' && permiteSaltos) {

                        return false;
                    }

                    return Character.isISOControl(codigo)
                            || Character.getType(codigo)
                                    == Character.FORMAT
                            || Character.getType(codigo)
                                    == Character.SURROGATE
                            || codigo == 0x2028
                            || codigo == 0x2029;
                });

        if (contieneCaracteresInvalidos) {

            throw new IllegalArgumentException(
                    "El campo "
                    + campo
                    + " contiene caracteres no permitidos"
            );
        }

        return normalizado;
    }
}