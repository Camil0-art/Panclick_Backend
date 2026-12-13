package com.panclick.ventas.model;

// Identifica el rol histórico del responsable de una devolución.
// Su alcance se limita al historial de estados de devoluciones.
public enum RolResponsableDevolucion {

    // Administrador autorizado para gestionar devoluciones.
    ADMINISTRADOR,

    // Vendedor autorizado según los permisos de la operación.
    VENDEDOR,

    // Cliente que origina una obligación automática de devolución.
    // No puede realizar ni anular operaciones financieras.
    CLIENTE
}