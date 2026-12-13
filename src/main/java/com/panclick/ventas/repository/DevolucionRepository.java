package com.panclick.ventas.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.panclick.ventas.model.Devolucion;
import com.panclick.ventas.model.EstadoDevolucion;

// Gestiona las consultas y operaciones de persistencia
// relacionadas con las devoluciones comerciales.
public interface DevolucionRepository
        extends JpaRepository<Devolucion, Long> {

    // Consulta las devoluciones asociadas con un pedido.
    List<Devolucion>
        findByPedido_IdPedidoOrderByFechaRegistroDesc(
            Long idPedido
        );

    // Consulta las devoluciones asociadas con una venta.
    List<Devolucion>
        findByVenta_IdVentaOrderByFechaRegistroDesc(
            Long idVenta
        );

    // Consulta las devoluciones relacionadas con un pago original.
    List<Devolucion> findByPagoOriginal_IdPago(
        Long idPago
    );

    // Consulta las devoluciones de un estado determinado.
    List<Devolucion> findByEstadoActual(
        EstadoDevolucion estadoActual
    );

    // Comprueba si un pedido tiene devoluciones pendientes.
    boolean existsByPedido_IdPedidoAndEstadoActual(
        Long idPedido,
        EstadoDevolucion estadoActual
    );

    // Comprueba si una venta tiene devoluciones pendientes.
    boolean existsByVenta_IdVentaAndEstadoActual(
        Long idVenta,
        EstadoDevolucion estadoActual
    );

    // Recupera una devolución con bloqueo exclusivo
    // para impedir confirmaciones simultáneas.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT d
        FROM Devolucion d
        WHERE d.idDevolucion = :id
        """)
    Optional<Devolucion> buscarPorIdConBloqueo(
        @Param("id") Long id
    );

    // Calcula el importe de las devoluciones de un pedido
    // que pertenecen al estado indicado.
    @Query("""
        SELECT COALESCE(SUM(d.valorDevolucion), 0)
        FROM Devolucion d
        WHERE d.pedido.idPedido = :idPedido
          AND d.estadoActual = :estado
        """)
    BigDecimal sumarPorPedidoYEstado(
        @Param("idPedido") Long idPedido,
        @Param("estado") EstadoDevolucion estado
    );

    // Calcula el importe de las devoluciones de una venta
    // que pertenecen al estado indicado.
    @Query("""
        SELECT COALESCE(SUM(d.valorDevolucion), 0)
        FROM Devolucion d
        WHERE d.venta.idVenta = :idVenta
          AND d.estadoActual = :estado
        """)
    BigDecimal sumarPorVentaYEstado(
        @Param("idVenta") Long idVenta,
        @Param("estado") EstadoDevolucion estado
    );

    // Calcula las devoluciones asociadas con un pago original
    // para controlar el dinero disponible para devolver.
    @Query("""
        SELECT COALESCE(SUM(d.valorDevolucion), 0)
        FROM Devolucion d
        WHERE d.pagoOriginal.idPago = :idPago
          AND d.estadoActual = :estado
        """)
    BigDecimal sumarPorPagoOriginalYEstado(
        @Param("idPago") Long idPago,
        @Param("estado") EstadoDevolucion estado
    );
}