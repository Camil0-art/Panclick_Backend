package com.panclick.ventas.model;

// Clasifica las operaciones registradas
// en el historial de estados de una venta.
public enum TipoCambioEstadoVenta {

    // Creación de una nueva venta.
    REGISTRO_INICIAL,

    // Invalidación autorizada de una venta existente.
    ANULACION,

    // Registro de una venta que sustituye a otra anterior.
    REGISTRO_SUSTITUCION
}