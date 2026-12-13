package com.panclick.ventas.model;

// Define los estados que puede tener una devolución.
public enum EstadoDevolucion {

    // Obligación económica pendiente de devolver al cliente.
    PENDIENTE,

    // Dinero efectivamente devuelto al cliente.
    REALIZADA,

    // Registro de devolución invalidado.
    ANULADA
}