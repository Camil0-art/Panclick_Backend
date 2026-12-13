package com.panclick.ventas.repository;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.panclick.ventas.model.EstadoIncidenciaPago;
import com.panclick.ventas.model.IncidenciaPago;

// Gestiona las consultas y operaciones de persistencia
// relacionadas con las incidencias financieras.
public interface IncidenciaPagoRepository
        extends JpaRepository<IncidenciaPago, Long> {

    // Consulta las incidencias históricas de un pedido.
    List<IncidenciaPago>
        findByPedido_IdPedidoOrderByFechaRegistroDesc(
            Long idPedido
        );

    // Consulta las incidencias históricas de una venta.
    List<IncidenciaPago>
        findByVenta_IdVentaOrderByFechaRegistroDesc(
            Long idVenta
        );

    // Consulta las incidencias relacionadas con un pago.
    List<IncidenciaPago> findByPagoRelacionado_IdPago(
        Long idPago
    );

    // Consulta las incidencias de un estado determinado.
    List<IncidenciaPago>
        findByEstadoActualOrderByFechaRegistroDesc(
            EstadoIncidenciaPago estadoActual
        );

    // Recupera la incidencia activa de un pedido mediante
    // la columna generada y única de MySQL.
    Optional<IncidenciaPago>
        findByPedidoConIncidenciaActiva(Long idPedido);

    // Recupera la incidencia activa de una venta mediante
    // la columna generada y única de MySQL.
    Optional<IncidenciaPago>
        findByVentaConIncidenciaActiva(Long idVenta);

    // Comprueba si existe una incidencia activa para un pedido.
    boolean existsByPedidoConIncidenciaActiva(
        Long idPedido
    );

    // Comprueba si existe una incidencia activa para una venta.
    boolean existsByVentaConIncidenciaActiva(
        Long idVenta
    );

    // Recupera una incidencia con bloqueo exclusivo
    // para impedir revisiones o resoluciones simultáneas.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT i
        FROM IncidenciaPago i
        WHERE i.idIncidenciaPago = :id
        """)
    Optional<IncidenciaPago> buscarPorIdConBloqueo(
        @Param("id") Long id
    );
}