package com.panclick.ventas.dto;

import java.time.LocalDateTime;

import com.panclick.ventas.model.TipoMetodoPago;

// Agrupa los datos utilizados para administrar
// los métodos de pago disponibles en Panclick.
public final class DatosMetodoPago {

    // Impide crear instancias de la clase contenedora.
    private DatosMetodoPago() {
    }

    // Datos necesarios para registrar o actualizar
    // la configuración de un método de pago.
    public record Configuracion(
        String nombre,
        String descripcion,
        TipoMetodoPago tipoMetodo,
        String nombreTitular,
        String identificadorReceptor,
        String instruccionesPago,
        Boolean disponiblePresencial,
        Boolean disponibleRecogida,
        Boolean disponibleDomicilio,
        Boolean estaActivo
    ) {
    }

    // Permite activar o desactivar un método
    // sin eliminar sus registros históricos.
    public record Activacion(
        Boolean estaActivo
    ) {
    }

    // Información administrativa de un método de pago.
    public record Administrativo(
        Long idMetodoPago,
        String nombre,
        String descripcion,
        TipoMetodoPago tipoMetodo,
        String nombreTitular,
        String identificadorReceptor,
        String instruccionesPago,
        Boolean disponiblePresencial,
        Boolean disponibleRecogida,
        Boolean disponibleDomicilio,
        Boolean estaActivo,
        LocalDateTime fechaCreacion,
        LocalDateTime fechaActualizacion
    ) {
    }
}