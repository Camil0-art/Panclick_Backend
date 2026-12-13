package com.panclick.catalogo.repository;

import java.util.List;
import java.time.LocalDateTime;

import org.springframework.data.jpa.repository.JpaRepository;

import com.panclick.catalogo.model.MovimientoInventario;
import com.panclick.catalogo.model.TipoMovimientoInventario;

// Operaciones de acceso a datos del inventario
public interface MovimientoInventarioRepository
        extends JpaRepository<MovimientoInventario, Long> {

    // Consultar historial de un producto
    List<MovimientoInventario>
            findByProducto_IdProductoOrderByFechaMovimientoDescIdMovimientoDesc(
                    Long idProducto);

    // Página del historial de un producto en orden estable, incluso con movimientos del mismo segundo.
    List<MovimientoInventario> findByProducto_IdProducto(Long idProducto, org.springframework.data.domain.Pageable pagina);

    // Consultar movimientos de un pedido
    List<MovimientoInventario> findByPedido_IdPedido(
            Long idPedido);

    // Consultar movimientos de una venta
    List<MovimientoInventario> findByVenta_IdVenta(
            Long idVenta);

    // Consultar movimientos por tipo
    List<MovimientoInventario> findByTipoMovimiento(
            TipoMovimientoInventario tipoMovimiento);

    // Consultar movimientos de un responsable
    List<MovimientoInventario> findByUsuarioResponsable_IdUsuario(
            Long idUsuario);

    // Consultar movimientos por periodo
    List<MovimientoInventario>
            findByFechaMovimientoGreaterThanEqualAndFechaMovimientoLessThanOrderByFechaMovimientoAscIdMovimientoAsc(
                    LocalDateTime fechaInicio,
                    LocalDateTime fechaFin);

    // Verificar si existe inventario inicial
    boolean existsByProducto_IdProductoAndTipoMovimiento(
            Long idProducto,
            TipoMovimientoInventario tipoMovimiento);
}
