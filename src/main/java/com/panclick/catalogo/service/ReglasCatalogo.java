package com.panclick.catalogo.service;

import java.math.BigDecimal;
import java.net.URI;
import java.util.Arrays;

// Centraliza las reglas de validación utilizadas por
// categorías, productos, promociones e inventario.
final class ReglasCatalogo {

    // CONSTANTES

    // Precio máximo permitido por DECIMAL(15,2)
    // considerando únicamente pesos colombianos enteros.
    private static final BigDecimal PRECIO_MAXIMO =
            new BigDecimal("9999999999999");

    // Longitud máxima de la ruta o URL de una imagen.
    private static final int LONGITUD_MAXIMA_IMAGEN = 500;

    // Impedir la creación de instancias de esta clase.
    private ReglasCatalogo() {
    }

    // VALIDACIÓN DE TEXTOS

    // Normalizar los espacios exteriores y comprobar
    // la longitud permitida de los textos.
    static String texto(String valor, int minimo, int maximo) {

        String limpio = valor == null ? "" : valor.strip();

        // Contar caracteres Unicode en lugar de unidades UTF-16.
        int longitud = limpio.codePointCount(0, limpio.length());

        if (longitud < minimo || longitud > maximo) {

            throw new IllegalArgumentException(
                    "Longitud de texto inválida");
        }

        // Los campos opcionales vacíos se almacenan como null.
        return limpio.isEmpty() ? null : limpio;
    }

    // VALIDACIÓN DE PRECIOS

    // Validar precios positivos, enteros y representables
    // en la estructura monetaria de MySQL.
    static BigDecimal precio(BigDecimal valor) {

        if (valor == null
                || valor.signum() <= 0
                || valor.stripTrailingZeros().scale() > 0
                || valor.compareTo(PRECIO_MAXIMO) > 0) {

            throw new IllegalArgumentException(
                    "Precio COP inválido");
        }

        // Mantener la escala utilizada por DECIMAL(15,2).
        return valor.setScale(2);
    }

    // VALIDACIÓN DE CANTIDADES

    // Convertir una cantidad a entero sin redondear
    // ni permitir valores fuera del rango establecido.
    static int entero(BigDecimal valor, int minimo) {

        // Evitar errores inesperados cuando no se recibe
        // una cantidad en la solicitud.
        if (valor == null) {

            throw new IllegalArgumentException(
                    "La cantidad es obligatoria");
        }

        try {

            // Rechazar cantidades decimales y desbordamientos.
            int cantidad = valor.intValueExact();

            if (cantidad >= minimo) {

                return cantidad;
            }

        } catch (ArithmeticException e) {

            throw new IllegalArgumentException(
                    "Se requiere una cantidad entera representable");
        }

        throw new IllegalArgumentException(
                "Cantidad fuera de rango");
    }

    // VALIDACIÓN DE IMÁGENES

    // Validar las rutas locales de las imágenes de productos.
    // Las URL externas permanecerán restringidas hasta
    // identificar y autorizar los dominios correspondientes.
    static String imagen(String valor) {

        String ruta = texto(
                valor, 0, LONGITUD_MAXIMA_IMAGEN);

        // La imagen del producto es opcional.
        if (ruta == null) {

            return null;
        }

        // Interpretar la ruta para identificar componentes
        // que no correspondan a un recurso local.
        URI uri = URI.create(ruta.replace(" ", "%20"));

        // Rechazar esquemas externos, rutas de red,
        // parámetros, fragmentos y caracteres no permitidos.
        if (uri.isAbsolute()
                || ruta.startsWith("//")
                || uri.getAuthority() != null
                || uri.getQuery() != null
                || uri.getFragment() != null
                || ruta.contains("%")
                || ruta.contains("\\")
                || !ruta.matches(
                        "/?(?:[\\p{L}0-9_ .-]+/)*[\\p{L}0-9_ .-]+")
                || Arrays.asList(ruta.split("/")).contains("..")) {

            throw new IllegalArgumentException(
                    "Ruta de imagen no permitida");
        }

        return ruta;
    }
}