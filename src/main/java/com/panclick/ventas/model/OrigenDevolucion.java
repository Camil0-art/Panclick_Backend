package com.panclick.ventas.model;

// Identifica la operación comercial que origina una devolución.
public enum OrigenDevolucion {

    // Reducción del valor de un pedido modificado.
    MODIFICACION_PEDIDO,

    // Cancelación de un pedido con dinero recibido.
    CANCELACION_PEDIDO,

    // Dinero recibido por encima del importe correspondiente.
    EXCEDENTE_PAGO,

    // Anulación comercial de una venta.
    ANULACION_COMERCIAL_VENTA
}