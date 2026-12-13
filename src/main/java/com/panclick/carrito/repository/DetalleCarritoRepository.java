package com.panclick.carrito.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.panclick.carrito.model.DetalleCarrito;

// Operaciones de acceso a datos de detalles del carrito
public interface DetalleCarritoRepository
        extends JpaRepository<DetalleCarrito, Long> {

    // Consultar detalles de un carrito
    List<DetalleCarrito> findByCarrito_IdCarrito(
            Long idCarrito);

    // Buscar un producto dentro del carrito
    Optional<DetalleCarrito>
            findByCarrito_IdCarritoAndProducto_IdProducto(
                    Long idCarrito, Long idProducto);

    // Buscar un detalle perteneciente al carrito
    Optional<DetalleCarrito>
            findByIdDetalleCarritoAndCarrito_IdCarrito(
                    Long idDetalleCarrito, Long idCarrito);

    // Verificar si un producto ya está agregado
    boolean existsByCarrito_IdCarritoAndProducto_IdProducto(
            Long idCarrito, Long idProducto);

    // Contar productos diferentes
    long countByCarrito_IdCarrito(Long idCarrito);

    // Consultar detalles junto con sus productos
    @Query("""
        SELECT d FROM DetalleCarrito d
        JOIN FETCH d.producto p
        JOIN FETCH p.categoria
        WHERE d.carrito.idCarrito = :idCarrito
        ORDER BY d.idDetalleCarrito ASC
        """)
    List<DetalleCarrito> consultarDetallesConProductos(
            @Param("idCarrito") Long idCarrito);

    // Consultar la cantidad total de unidades
    @Query("""
        SELECT COALESCE(SUM(d.cantidadDeProductos), 0)
        FROM DetalleCarrito d
        WHERE d.carrito.idCarrito = :idCarrito
        """)
    Long consultarCantidadTotal(
            @Param("idCarrito") Long idCarrito);
}