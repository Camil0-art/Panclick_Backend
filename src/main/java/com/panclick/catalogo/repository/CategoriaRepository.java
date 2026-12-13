package com.panclick.catalogo.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.panclick.catalogo.model.Categoria;

// Operaciones de acceso a datos de categorías
public interface CategoriaRepository
        extends JpaRepository<Categoria, Long> {

    // Consultar categorías activas
    List<Categoria> findByActivaTrue();

    // Consultar categorías ordenadas
    List<Categoria> findAllByOrderByNombreAsc();

    // Buscar una categoría por nombre
    Optional<Categoria> findByNombre(String nombre);

    // Verificar si existe una categoría
    boolean existsByNombre(String nombre);

    // Verificar nombres duplicados al actualizar
    boolean existsByNombreAndIdCategoriaNot(
            String nombre, Long idCategoria);
}