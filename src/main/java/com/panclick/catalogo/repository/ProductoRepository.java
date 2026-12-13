package com.panclick.catalogo.repository;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.panclick.catalogo.model.Producto;

// Operaciones de acceso a datos de productos
public interface ProductoRepository
        extends JpaRepository<Producto, Long> {

    // Consultar productos visibles en el catálogo
    @Query("""
        SELECT p FROM Producto p
        JOIN FETCH p.categoria c
        WHERE p.estaActivo = true
        AND c.activa = true
        AND (:idCategoria IS NULL OR c.idCategoria = :idCategoria)
        AND (:nombre = '' OR
            LOWER(p.nombre) LIKE
            LOWER(CONCAT('%', :nombre, '%')) ESCAPE '!')
        """)
    List<Producto> consultarProductos(
            @Param("idCategoria") Long idCategoria,
            @Param("nombre") String nombre,
            Sort sort);

    // Consultar productos por categoría
    List<Producto> findByCategoria_IdCategoria(Long idCategoria);

    // Consultar productos activos
    List<Producto> findByEstaActivoTrue();

    // Verificar nombres duplicados
    boolean existsByCategoria_IdCategoriaAndNombre(
            Long idCategoria, String nombre);

    // Verificar nombres duplicados al actualizar
    boolean existsByCategoria_IdCategoriaAndNombreAndIdProductoNot(
            Long idCategoria, String nombre, Long idProducto);

    // Consultar productos con inventario bajo
    @Query("""
        SELECT p FROM Producto p
        WHERE p.estaActivo = true
        AND p.cantidadDisponible <= p.cantidadMinimaInventario
        ORDER BY p.cantidadDisponible ASC, p.idProducto ASC
        """)
    List<Producto> consultarInventarioBajo();

    // Bloquear un producto durante operaciones de inventario
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT p FROM Producto p
        WHERE p.idProducto = :idProducto
        """)
    Optional<Producto> buscarPorIdConBloqueo(
            @Param("idProducto") Long idProducto);
}