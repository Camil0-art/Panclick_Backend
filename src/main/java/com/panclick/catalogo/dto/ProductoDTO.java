package com.panclick.catalogo.dto;

import java.math.BigDecimal;

// Datos de los productos que se muestran en el catálogo
public record ProductoDTO(
    Long idProducto,
    Long idCategoria,
    String categoria,
    String nombre,
    String descripcion,
    BigDecimal precioDeVenta,
    String imagenUrl,
    Boolean disponible
) {}