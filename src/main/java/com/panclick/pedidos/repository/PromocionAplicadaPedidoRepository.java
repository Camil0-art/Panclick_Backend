package com.panclick.pedidos.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.panclick.pedidos.model.PromocionAplicadaPedido;

// Gestiona la persistencia y consulta de las promociones
// aplicadas durante el ciclo de vida de los pedidos.
public interface PromocionAplicadaPedidoRepository
        extends JpaRepository<PromocionAplicadaPedido, Long> {

    // Consulta todas las aplicaciones históricas de un pedido,
    // incluyendo las que posteriormente fueron invalidadas.
    List<PromocionAplicadaPedido>
        findByPedido_IdPedidoOrderByFechaAplicacionAscIdPromocionAplicadaAsc(
            Long idPedido
        );

    // Consulta las promociones que pertenecen a la
    // composición comercial actual del pedido.
    List<PromocionAplicadaPedido>
        findByPedido_IdPedidoAndEstaVigenteTrueOrderByPrioridadAplicadaAscIdPromocionAplicadaAsc(
            Long idPedido
        );

    // Consulta las aplicaciones históricas invalidadas
    // durante las modificaciones de un pedido.
    List<PromocionAplicadaPedido>
        findByPedido_IdPedidoAndEstaVigenteFalse(
            Long idPedido
        );

    // Consulta las aplicaciones relacionadas con una
    // promoción específica del catálogo.
    List<PromocionAplicadaPedido>
        findByPromocion_IdPromocion(
            Long idPromocion
        );

    // Comprueba si un pedido tiene promociones vigentes.
    boolean existsByPedido_IdPedidoAndEstaVigenteTrue(
        Long idPedido
    );
}