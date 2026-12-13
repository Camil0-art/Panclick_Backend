package com.panclick.configuracion.dto;

import java.math.BigDecimal;

import com.panclick.configuracion.model.ClasificacionTributaria;

// Agrupa los resultados de los cálculos tributarios
// utilizados por pedidos y ventas.
public final class DatosTributarios {

    // Impide crear instancias de la clase contenedora.
    private DatosTributarios() {
    }

    // Desglose tributario histórico de un importe comercial.
    public record Desglose(
        Long idConfiguracionTributaria,
        ClasificacionTributaria clasificacion,
        BigDecimal porcentajeImpuesto,
        BigDecimal baseTributaria,
        BigDecimal valorImpuesto,
        BigDecimal total
    ) {
    }

    // Consolidación de las bases e impuestos de una operación.
    public record Totales(
        BigDecimal totalBaseGravada,
        BigDecimal totalBaseExenta,
        BigDecimal totalBaseExcluida,
        BigDecimal totalImpuestos,
        BigDecimal total
    ) {
    }
}