package com.panclick.configuracion.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalTime;

// Centraliza las validaciones utilizadas por los servicios
// de configuración, entregas y cálculo tributario.
public final class ReglasConfiguracion {

    // Mayor importe entero admitido por DECIMAL(15,2).
    private static final BigDecimal MAXIMO_COP =
        new BigDecimal("9999999999999");

    // Impide crear instancias de la clase de validaciones.
    private ReglasConfiguracion() {
    }

    // Valida un identificador recibido por el servicio.
    public static Long identificador(Long valor, String campo) {

        if (valor == null || valor <= 0) {
            throw new IllegalArgumentException(
                campo + " debe ser un identificador válido"
            );
        }

        return valor;
    }

    // Valida un texto obligatorio utilizando puntos de código Unicode.
    public static String texto(
            String valor,
            int minimo,
            int maximo,
            String campo) {

        if (valor == null) {
            throw new IllegalArgumentException(
                campo + " es obligatorio"
            );
        }

        String limpio = valor.strip();

        int longitud = limpio.codePointCount(
            0, limpio.length()
        );

        if (longitud < minimo || longitud > maximo) {
            throw new IllegalArgumentException(
                campo + " tiene una longitud inválida"
            );
        }

        if (limpio.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException(
                campo + " contiene caracteres no permitidos"
            );
        }

        return limpio;
    }

    // Normaliza los textos opcionales y convierte vacíos en nulos.
    public static String textoOpcional(
            String valor,
            int maximo,
            String campo) {

        if (valor == null || valor.isBlank()) {
            return null;
        }

        return texto(valor, 1, maximo, campo);
    }

    // Valida un número celular colombiano de diez dígitos.
    public static String telefono(String valor) {

        String telefono = texto(valor, 10, 10, "Teléfono");

        if (!telefono.matches("3[0-9]{9}")) {
            throw new IllegalArgumentException(
                "El teléfono debe iniciar en 3 y contener 10 dígitos"
            );
        }

        return telefono;
    }

    // Valida importes comerciales expresados en pesos enteros.
    public static BigDecimal importe(
            BigDecimal valor,
            boolean permiteCero,
            String campo) {

        if (valor == null
                || valor.signum() < 0
                || (!permiteCero && valor.signum() == 0)
                || valor.compareTo(MAXIMO_COP) > 0) {

            throw new IllegalArgumentException(
                campo + " contiene un importe inválido"
            );
        }

        try {

            // Rechaza valores comerciales con fracciones de peso.
            return valor.setScale(0, RoundingMode.UNNECESSARY)
                        .setScale(2);

        } catch (ArithmeticException excepcion) {

            throw new IllegalArgumentException(
                campo + " debe expresarse en pesos enteros"
            );
        }
    }

    // Valida un entero dentro del intervalo permitido.
    public static int entero(
            Integer valor,
            int minimo,
            int maximo,
            String campo) {

        if (valor == null || valor < minimo || valor > maximo) {
            throw new IllegalArgumentException(
                campo + " está fuera del intervalo permitido"
            );
        }

        return valor;
    }

    // Valida que el intervalo sea ascendente y sin fracciones de segundo.
    public static void intervalo(
            LocalTime inicio,
            LocalTime fin) {

        if (inicio == null
                || fin == null
                || !fin.isAfter(inicio)
                || inicio.getNano() != 0
                || fin.getNano() != 0) {

            throw new IllegalArgumentException(
                "El intervalo horario es inválido"
            );
        }
    }

    // Valida que un indicador booleano haya sido suministrado.
    public static boolean indicador(
            Boolean valor,
            String campo) {

        if (valor == null) {
            throw new IllegalArgumentException(
                campo + " es obligatorio"
            );
        }

        return valor;
    }
}