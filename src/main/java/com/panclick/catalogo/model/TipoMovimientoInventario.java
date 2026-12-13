package com.panclick.catalogo.model;

// Tipos de movimientos de inventario
public enum TipoMovimientoInventario {

    INVENTARIO_INICIAL,
    ENTRADA,
    SALIDA_PEDIDO,
    SALIDA_VENTA_PRESENCIAL,
    RESTITUCION_PEDIDO,
    RESTITUCION_VENTA,
    AJUSTE_ENTRADA,
    AJUSTE_SALIDA
}