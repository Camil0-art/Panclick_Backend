package com.panclick.ventas.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.panclick.ventas.model.Venta;
import com.panclick.ventas.model.EstadoVenta;
import com.panclick.ventas.model.TipoVenta;

// Gestiona las consultas y operaciones
// de persistencia de las ventas de Panclick.
public interface VentaRepository
        extends JpaRepository<Venta, Long> {

    // PEDIDOS

    // Consulta todas las ventas históricas
    // asociadas con un pedido.
    List<Venta> findByPedido_IdPedidoOrderByFechaVentaDesc(
        Long idPedido
    );

    // Recupera la venta registrada de un pedido.
    // Excluye las ventas anuladas.
    @Query("""
        SELECT v
        FROM Venta v
        WHERE v.pedido.idPedido = :idPedido
          AND v.estadoActual =
              com.panclick.ventas.model.EstadoVenta.REGISTRADA
        """)
    Optional<Venta> findByPedidoConVentaRegistrada(
        @Param("idPedido") Long idPedido
    );

    // Comprueba si existe una venta registrada
    // para evitar duplicidades comerciales.
    @Query("""
        SELECT CASE
            WHEN COUNT(v) > 0 THEN true
            ELSE false
        END
        FROM Venta v
        WHERE v.pedido.idPedido = :idPedido
          AND v.estadoActual =
              com.panclick.ventas.model.EstadoVenta.REGISTRADA
        """)
    boolean existsByPedidoConVentaRegistrada(
        @Param("idPedido") Long idPedido
    );

    // CLIENTES

    // Consulta las ventas asociadas con un cliente.
    List<Venta> findByUsuarioCliente_IdUsuarioOrderByFechaVentaDesc(
        Long idUsuario
    );

    // RESPONSABLES

    // Consulta las ventas registradas por un responsable.
    List<Venta> findByUsuarioResponsable_IdUsuarioOrderByFechaVentaDesc(
        Long idUsuario
    );

    // CLASIFICACIÓN COMERCIAL

    // Consulta las ventas según su canal comercial.
    List<Venta> findByTipoVentaOrderByFechaVentaDesc(
        TipoVenta tipoVenta
    );

    // Consulta las ventas según su estado.
    List<Venta> findByEstadoActualOrderByFechaVentaDesc(
        EstadoVenta estadoActual
    );

    // SUSTITUCIONES

    // Recupera las ventas que sustituyen
    // una operación comercial anterior.
    List<Venta> findByVentaAnterior_IdVenta(
        Long idVenta
    );

    // CONTROL DE CONCURRENCIA

    // Recupera una venta con bloqueo exclusivo.
    // Coordina operaciones financieras,
    // anulaciones y generación de comprobantes.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT v
        FROM Venta v
        WHERE v.idVenta = :id
        """)
    Optional<Venta> buscarPorIdConBloqueo(
        @Param("id") Long id
    );

    // REPORTES

    // Consulta las ventas de un periodo.
    // La fecha inicial es inclusiva
    // y la fecha final es exclusiva.
    @Query("""
        SELECT v
        FROM Venta v
        WHERE v.estadoActual = :estado
          AND v.fechaVenta >= :inicio
          AND v.fechaVenta < :fin
        ORDER BY v.fechaVenta ASC, v.idVenta ASC
        """)
    List<Venta> consultarPorPeriodoYEstado(
        @Param("inicio") LocalDateTime inicio,
        @Param("fin") LocalDateTime fin,
        @Param("estado") EstadoVenta estado
    );
}