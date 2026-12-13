package com.panclick.catalogo.dto;

// Datos de las categorias que se muestran en el catalogo
public record CategoriaDTO(
    Long idCategoria, // identificador único en catalogo
    String nombre // nombre que se muestra
) {}