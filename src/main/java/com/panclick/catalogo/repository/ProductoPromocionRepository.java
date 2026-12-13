package com.panclick.catalogo.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.panclick.catalogo.model.ProductoPromocion;
import com.panclick.catalogo.model.ProductoPromocionId;

// Operaciones de acceso a datos de productos promocionales
public interface ProductoPromocionRepository
        extends JpaRepository<ProductoPromocion, ProductoPromocionId> {

    // Carga productos y categorías en bloque para evaluar precio y visibilidad.
    @Query("""
        SELECT a FROM ProductoPromocion a JOIN FETCH a.producto p JOIN FETCH p.categoria
        WHERE a.promocion.idPromocion IN :ids ORDER BY p.idProducto
        """)
    List<ProductoPromocion> listarConProductos(@Param("ids") List<Long> ids);

    // Consultar productos de una promoción
    List<ProductoPromocion> findByPromocion_IdPromocion(
            Long idPromocion);

    // Consultar promociones de un producto
    List<ProductoPromocion> findByProducto_IdProducto(
            Long idProducto);

    // Verificar si existe una asociación
    boolean existsByPromocion_IdPromocionAndProducto_IdProducto(
            Long idPromocion, Long idProducto);

    // Consultar productos visibles de una promoción
    @Query("""
        SELECT pp FROM ProductoPromocion pp
        JOIN FETCH pp.producto p
        JOIN FETCH p.categoria c
        WHERE pp.promocion.idPromocion = :idPromocion
        AND p.estaActivo = true
        AND c.activa = true
        ORDER BY p.idProducto ASC
        """)
    List<ProductoPromocion> consultarProductosElegibles(
            @Param("idPromocion") Long idPromocion);
}
