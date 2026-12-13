package com.panclick.ventas.model;

// Clasifica los cambios históricos de los registros de pago.
public enum TipoCambioEstadoPago {

    // Creación de un registro de pago.
    REGISTRO_INICIAL,

    // Confirmación del dinero efectivamente recibido.
    CONFIRMACION,

    // Invalidación excepcional de un registro.
    ANULACION,

    // Registro de un pago sustitutivo.
    REGISTRO_SUSTITUCION
}