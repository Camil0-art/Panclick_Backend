package com.panclick.ventas.model;

// Clasifica los problemas identificados durante
// la gestión financiera de pedidos y ventas.
public enum TipoIncidenciaPago {

    // Diferencia real entre el dinero recibido y el importe debido.
    FALTANTE_REAL,

    // Confirmación incorrecta de un pago.
    ERROR_CONFIRMACION_PAGO,

    // Error en la información registrada de un pago.
    ERROR_REGISTRO_PAGO
}