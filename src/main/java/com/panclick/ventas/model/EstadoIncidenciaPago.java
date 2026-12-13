package com.panclick.ventas.model;

// Define las etapas de gestión de una incidencia financiera.
public enum EstadoIncidenciaPago {

    // Incidencia registrada y pendiente de revisión.
    ABIERTA,

    // Incidencia que está siendo investigada.
    EN_REVISION,

    // Incidencia cuyo proceso de resolución ha finalizado.
    RESUELTA
}