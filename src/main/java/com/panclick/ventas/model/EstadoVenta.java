package com.panclick.ventas.model;

// Define la validez comercial de una venta registrada.
public enum EstadoVenta {

    // Venta válida para consultas y reportes comerciales.
    REGISTRADA,

    // Venta invalidada mediante una operación autorizada.
    ANULADA
}