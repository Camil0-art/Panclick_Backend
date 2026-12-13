package com.panclick.catalogo.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import jakarta.validation.constraints.*;

// Contratos de configuración y consulta. Los importes se expresan en COP.
public final class DatosPromocion {
    private DatosPromocion() {}

    public record Configuracion(@NotBlank String nombre, String descripcion, @NotNull BigDecimal cantidadRequerida,
            @NotNull BigDecimal precioPromocional, @NotNull BigDecimal prioridad, @NotNull LocalDateTime fechaInicio,
            LocalDateTime fechaFin, @NotNull Boolean estaActiva, @NotEmpty List<@NotNull @Positive Long> productos)
            implements DatosCatalogo.Entrada {}

    public record Administrativa(Long idPromocion, String nombre, String descripcion, int cantidadRequerida,
            BigDecimal precioPromocional, int prioridad, LocalDateTime fechaInicio, LocalDateTime fechaFin,
            boolean estaActiva, List<Long> productos) {}

    // El catálogo señala agotados sin revelar la cantidad disponible.
    public record Elegible(Long idProducto, String nombre, boolean disponible) {}
    public record Oferta(Long idPromocion, String nombre, int cantidadRequerida, BigDecimal precioUnitario,
            BigDecimal precioPromocional, BigDecimal ahorroPorGrupo, int prioridad, List<Elegible> productos) {}
}
