package com.panclick.ventas.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.panclick.ventas.model.DetalleVenta;

// Gestiona los productos y valores históricos de las ventas.
public interface DetalleVentaRepository
        extends JpaRepository<DetalleVenta, Long> {

    // Consulta las líneas correspondientes a una venta.
    List<DetalleVenta> findByVenta_IdVentaOrderByIdDetalleVentaAsc(
        Long idVenta
    );

    // Consulta las ventas en las que participó un producto.
    List<DetalleVenta> findByProducto_IdProducto(Long idProducto);

    // Consulta las líneas procedentes de un detalle de pedido.
    List<DetalleVenta> findByDetallePedido_IdDetallePedido(
        Long idDetallePedido
    );

    // Recupera las líneas y sus relaciones comerciales
    // evitando consultas adicionales por cada producto.
    @Query("""
        SELECT d
        FROM DetalleVenta d
        JOIN FETCH d.producto
        JOIN FETCH d.categoria
        JOIN FETCH d.configuracionTributaria
        WHERE d.venta.idVenta = :idVenta
        ORDER BY d.idDetalleVenta ASC
        """)
    List<DetalleVenta> consultarDetallesCompletos(
        @Param("idVenta") Long idVenta
    );
}