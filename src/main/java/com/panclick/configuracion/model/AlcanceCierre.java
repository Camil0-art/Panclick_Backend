package com.panclick.configuracion.model;

// Define las modalidades afectadas por un cierre especial
public enum AlcanceCierre {

    // Suspende ambas modalidades de entrega
    TOTAL,

    // Suspende únicamente la recogida en el establecimiento
    RECOGIDA,

    // Suspende únicamente los pedidos a domicilio
    DOMICILIO
}