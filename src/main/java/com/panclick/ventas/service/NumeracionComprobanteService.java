package com.panclick.ventas.service;

import java.util.Locale;

import org.springframework.stereotype.Service;

// Genera los números comerciales de los
// comprobantes de venta de Panclick.
//
// La numeración utiliza el identificador único
// de la venta para evitar duplicidades.
@Service
public class NumeracionComprobanteService {

    // CONSTANTES

    // Prefijo comercial de los comprobantes.
    private static final String PREFIJO = "PC-";

    // Longitud máxima permitida por MySQL.
    private static final int LONGITUD_MAXIMA = 50;

    // GENERACIÓN DE NUMERACIÓN

    // Construye un número único a partir
    // del identificador persistido de la venta.
    public String generar(Long idVenta) {

        if (idVenta == null || idVenta <= 0) {

            throw new IllegalArgumentException(
                "La venta debe tener un identificador válido"
            );
        }

        // Completa con ceros los identificadores
        // que tengan menos de diez dígitos.
        String numero = PREFIJO
            + String.format(
                Locale.ROOT,
                "%010d",
                idVenta
            );

        // Comprueba la longitud permitida
        // por la estructura de la base de datos.
        if (numero.length() > LONGITUD_MAXIMA) {

            throw new IllegalStateException(
                "El número del comprobante "
                + "supera la longitud permitida"
            );
        }

        return numero;
    }
}