package com.panclick.ventas.model;

// Clasifica las operaciones registradas en el historial
// de estados de una devolución.
public enum TipoCambioEstadoDevolucion {

    // Registro inicial de una devolución pendiente.
    REGISTRO_INICIAL,

    // Confirmación del dinero efectivamente devuelto.
    REALIZACION,

    // Invalidación autorizada de una devolución pendiente.
    ANULACION
}