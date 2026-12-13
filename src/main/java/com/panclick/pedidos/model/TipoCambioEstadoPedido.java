package com.panclick.pedidos.model;

// Clasifica los cambios de estado registrados
// durante el ciclo de vida de un pedido.
public enum TipoCambioEstadoPedido {

    // Creación del pedido en estado PENDIENTE.
    REGISTRO_INICIAL,

    // Cambio permitido dentro del flujo habitual.
    TRANSICION_ORDINARIA,

    // Cambio excepcional autorizado por un administrador.
    TRANSICION_EXCEPCIONAL,

    // Finalización anticipada del pedido mediante cancelación.
    CANCELACION,

    // Retorno autorizado de un pedido cancelado a PENDIENTE.
    REAPERTURA,

    // Corrección administrativa de un estado incorrecto.
    CORRECCION
}