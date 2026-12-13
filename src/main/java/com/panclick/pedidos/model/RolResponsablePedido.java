package com.panclick.pedidos.model;

// Define los roles que pueden intervenir en la gestión
// de pedidos y conserva su identificación histórica.
public enum RolResponsablePedido {

    // Responsable de la administración general del sistema.
    ADMINISTRADOR,

    // Responsable de gestionar las operaciones comerciales.
    VENDEDOR,

    // Usuario que realiza y administra sus propios pedidos.
    CLIENTE
}