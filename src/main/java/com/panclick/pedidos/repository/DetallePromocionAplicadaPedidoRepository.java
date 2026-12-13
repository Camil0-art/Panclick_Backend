package com.panclick.pedidos.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.panclick.pedidos.model.DetallePromocionAplicadaPedido;

// Gestiona las unidades y descuentos asignados
// individualmente a los grupos promocionales de un pedido.
public interface DetallePromocionAplicadaPedidoRepository
        extends JpaRepository<DetallePromocionAplicadaPedido, Long> {

    // Consulta los detalles de una aplicación promocional,
    // ordenados por grupo y línea del pedido.
    List<DetallePromocionAplicadaPedido>
        findByPromocionAplicada_IdPromocionAplicadaOrderByNumeroGrupoAscDetallePedido_IdDetallePedidoAsc(
            Long idPromocionAplicada
        );

    // Consulta las unidades pertenecientes a un grupo específico.
    List<DetallePromocionAplicadaPedido>
        findByPromocionAplicada_IdPromocionAplicadaAndNumeroGrupo(
            Long idPromocionAplicada,
            Integer numeroGrupo
        );

    // Consulta las participaciones promocionales históricas
    // asociadas con una línea del pedido.
    List<DetallePromocionAplicadaPedido>
        findByDetallePedido_IdDetallePedido(
            Long idDetallePedido
        );

    // Comprueba si una línea ya fue registrada dentro
    // de un grupo promocional determinado.
    boolean
        existsByPromocionAplicada_IdPromocionAplicadaAndNumeroGrupoAndDetallePedido_IdDetallePedido(
            Long idPromocionAplicada,
            Integer numeroGrupo,
            Long idDetallePedido
        );

    // Consulta los detalles de las promociones vigentes
    // y recupera sus relaciones en una misma consulta.
    @Query("""
        SELECT d
        FROM DetallePromocionAplicadaPedido d
        JOIN FETCH d.promocionAplicada p
        JOIN FETCH d.detallePedido
        WHERE p.pedido.idPedido = :idPedido
          AND p.estaVigente = true
        ORDER BY p.prioridadAplicada,
                 p.idPromocionAplicada,
                 d.numeroGrupo,
                 d.detallePedido.idDetallePedido
        """)
    List<DetallePromocionAplicadaPedido>
        consultarDetallesVigentesDelPedido(
            @Param("idPedido") Long idPedido
        );
}