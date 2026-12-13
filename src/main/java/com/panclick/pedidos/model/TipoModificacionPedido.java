package com.panclick.pedidos.model;

// Identifica la naturaleza de las modificaciones
// realizadas sobre un pedido pendiente.
public enum TipoModificacionPedido {

    // Incorporación o eliminación de productos.
    PRODUCTOS,

    // Cambio en las cantidades solicitadas.
    CANTIDADES,

    // Actualización de los datos del receptor.
    DATOS_RECEPTOR,

    // Actualización de la dirección o referencias de entrega.
    DATOS_ENTREGA,

    // Cambio entre recogida y domicilio.
    MODALIDAD_ENTREGA,

    // Cambio de fecha o intervalo de entrega.
    FRANJA_ENTREGA,

    // Actualización de las promociones aplicadas.
    PROMOCIONES,

    // Modificación que comprende varias categorías de cambios.
    MULTIPLE
}