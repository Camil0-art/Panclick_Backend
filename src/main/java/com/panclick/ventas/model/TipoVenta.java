package com.panclick.ventas.model;

// Identifica el canal comercial mediante el cual
// se originó una venta.
public enum TipoVenta {

    // Venta realizada directamente en el establecimiento.
    PRESENCIAL,

    // Venta generada a partir de un pedido en línea.
    EN_LINEA
}