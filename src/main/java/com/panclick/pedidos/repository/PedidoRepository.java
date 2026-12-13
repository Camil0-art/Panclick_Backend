package com.panclick.pedidos.repository;

import java.util.List;
import java.util.Optional;
import java.time.LocalDate;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.panclick.pedidos.model.Pedido;
import com.panclick.pedidos.model.EstadoPedido;
import com.panclick.pedidos.model.ModalidadEntrega;
import com.panclick.ventas.model.EstadoPago;

// Operaciones de acceso a datos de pedidos
public interface PedidoRepository extends JpaRepository<Pedido, Long> {

    // Consultar pedidos por estado
    List<Pedido> findByEstadoActual(EstadoPedido estadoActual);

    // Consultar pedidos de un cliente
    List<Pedido> findByUsuario_IdUsuarioOrderByFechaDeCreacionDesc(
            Long idUsuario);

    // Consultar pedidos de un cliente por estado
    List<Pedido> findByUsuario_IdUsuarioAndEstadoActual(
            Long idUsuario, EstadoPedido estadoActual);

    // Buscar un pedido propio
    Optional<Pedido> findByIdPedidoAndUsuario_IdUsuario(
            Long idPedido, Long idUsuario);

    // Consultar pedidos de un responsable
    List<Pedido> findByUsuarioResponsable_IdUsuario(
            Long idUsuario);

    // Buscar el pedido de un carrito
    Optional<Pedido> findByCarrito_IdCarrito(Long idCarrito);

    // Verificar si un carrito tiene pedido
    boolean existsByCarrito_IdCarrito(Long idCarrito);

    // Consultar pedidos por estado del pago
    List<Pedido> findByEstadoPago(EstadoPago estadoPago);

    // Consultar pedidos por modalidad
    List<Pedido> findByModalidadEntrega(
            ModalidadEntrega modalidadEntrega);

    // Consultar pedidos por fecha de entrega
    List<Pedido> findByFechaEntrega(LocalDate fechaEntrega);

    // Contar pedidos que ocupan una franja
    long countByFranjaEntrega_IdFranjaEntregaAndFechaEntregaAndEstadoActualNot(
            Long idFranjaEntrega,
            LocalDate fechaEntrega,
            EstadoPedido estadoActual);

    // Bloquear un pedido durante una operación
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT p FROM Pedido p
            WHERE p.idPedido = :idPedido
            """)
    Optional<Pedido> buscarPorIdConBloqueo(
            @Param("idPedido") Long idPedido);
}