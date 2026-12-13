package com.panclick.pedidos.repository;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.panclick.pedidos.model.DetallePedido;

// Operaciones de acceso a los detalles vigentes e históricos de pedidos.
public interface DetallePedidoRepository
        extends JpaRepository<DetallePedido, Long> {

    // CONSULTAS GENERALES

    // Consulta todos los detalles, incluyendo los invalidados.
    // Se conserva por compatibilidad con los servicios existentes.
    List<DetallePedido> findByPedido_IdPedido(Long idPedido);

    // Consulta el historial completo en orden de identificación.
    List<DetallePedido>
        findByPedido_IdPedidoOrderByIdDetallePedidoAsc(
            Long idPedido
        );

    // CONSULTAS DE VIGENCIA

    // Consulta únicamente las líneas comerciales vigentes.
    List<DetallePedido>
        findByPedido_IdPedidoAndEstaVigenteTrueOrderByIdDetallePedidoAsc(
            Long idPedido
        );

    // Consulta las líneas sustituidas mediante modificaciones.
    List<DetallePedido>
        findByPedido_IdPedidoAndEstaVigenteFalseOrderByIdDetallePedidoAsc(
            Long idPedido
        );

    // Verifica si el pedido conserva líneas vigentes.
    boolean existsByPedido_IdPedidoAndEstaVigenteTrue(
        Long idPedido
    );

    // Busca una línea vigente perteneciente al pedido indicado.
    // Permite verificar la selección explícita de líneas históricas.
    Optional<DetallePedido>
        findByIdDetallePedidoAndPedido_IdPedidoAndEstaVigenteTrue(
            Long idDetallePedido,
            Long idPedido
        );

    // CONSULTAS TRANSACCIONALES

    // Bloquea las líneas vigentes durante una modificación.
    // Debe ejecutarse después de bloquear el pedido correspondiente.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT d
        FROM DetallePedido d
        WHERE d.pedido.idPedido = :idPedido
          AND d.estaVigente = true
        ORDER BY d.idDetallePedido ASC
        """)
    List<DetallePedido> buscarVigentesConBloqueo(
        @Param("idPedido") Long idPedido
    );

    // Bloquea una línea específica y verifica su pertenencia al pedido.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT d
        FROM DetallePedido d
        WHERE d.idDetallePedido = :idDetallePedido
          AND d.pedido.idPedido = :idPedido
          AND d.estaVigente = true
        """)
    Optional<DetallePedido> buscarDetalleVigenteConBloqueo(
        @Param("idPedido") Long idPedido,
        @Param("idDetallePedido") Long idDetallePedido
    );
}