package com.panclick.ventas.model;

// Clasifica las causas autorizadas de anulación de ventas.
public enum TipoAnulacionVenta {

    // Corrección de información registrada incorrectamente.
    ERROR_DE_REGISTRO,

    // Invalidación de una venta registrada más de una vez.
    REGISTRO_DUPLICADO,

    // Anulación originada por una cancelación comercial.
    CANCELACION_COMERCIAL
}