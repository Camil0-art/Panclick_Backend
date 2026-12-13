package com.panclick.catalogo.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import java.math.BigDecimal;
import jakarta.validation.constraints.*;
import com.panclick.catalogo.model.*;

// Contratos administrativos separados del DTO público y de las entidades persistentes.
public final class DatosCatalogo {
    private DatosCatalogo() {}

    // Una propiedad fuera del contrato podría intentar alterar existencias, identidad o auditoría.
    public interface Entrada {
        @JsonAnySetter
        default void rechazar(String campo, Object valor) {
            throw new IllegalArgumentException("Campo no permitido");
        }
    }

    public record CategoriaDatos(@NotBlank String nombre, String descripcion, @NotNull Boolean activa) implements Entrada {}
    public record ProductoDatos(@NotBlank String nombre, String descripcion, @NotNull BigDecimal precioDeVenta,
            String imagenUrl, @NotNull @Positive Long idCategoria, @NotNull @Positive Long idConfiguracionTributaria,
            @NotNull BigDecimal cantidadMinimaInventario, @NotNull Boolean estaActivo) implements Entrada {}
    // El inventario inicial solamente se admite al crear el producto.
    public record AltaProducto(@jakarta.validation.Valid @NotNull ProductoDatos producto,
            @NotNull BigDecimal cantidadInicial) implements Entrada {}

    public record CategoriaAdmin(Long idCategoria, String nombre, String descripcion, Boolean activa) {
        public static CategoriaAdmin de(Categoria c) {
            return new CategoriaAdmin(c.getIdCategoria(), c.getNombre(), c.getDescripcion(), c.getActiva());
        }
    }
    public record ProductoAdmin(Long idProducto, Long idCategoria, Long idConfiguracionTributaria,
            String nombre, String descripcion, BigDecimal precioDeVenta, String imagenUrl,
            int cantidadDisponible, int cantidadMinimaInventario, boolean estaActivo) {
        public static ProductoAdmin de(Producto p) {
            return new ProductoAdmin(p.getIdProducto(), p.getCategoria().getIdCategoria(),
                    p.getConfiguracionTributaria().getIdConfiguracionTributaria(), p.getNombre(), p.getDescripcion(),
                    p.getPrecioDeVenta(), p.getImagenUrl(), p.getCantidadDisponible(), p.getCantidadMinimaInventario(),
                    p.getEstaActivo());
        }
    }
}
