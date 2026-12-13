package com.panclick.pedidos.model;

// Identifica la operación comercial para la cual
// se genera una cotización de pedido.
public enum TipoCotizacionPedido {

    // Cotización para confirmar un carrito como pedido.
    CREACION,

    // Cotización para modificar un pedido pendiente.
    MODIFICACION
}