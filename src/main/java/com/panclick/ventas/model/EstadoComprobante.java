package com.panclick.ventas.model;

// Define los estados del comprobante comercial
// asociado con una venta.
public enum EstadoComprobante {

    // Comprobante registrado cuyo PDF todavía no está disponible.
    PENDIENTE_GENERACION,

    // Comprobante cuyo archivo PDF fue generado correctamente.
    GENERADO,

    // Comprobante invalidado por una operación autorizada.
    ANULADO
}