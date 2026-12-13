package com.panclick.pedidos.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.panclick.pedidos.model.EstadoPedido;
import com.panclick.pedidos.model.HistorialEstadoPedido;
import com.panclick.pedidos.model.TipoCambioEstadoPedido;

// Gestiona la persistencia y consulta cronológica
// de los cambios de estado de los pedidos.
public interface HistorialEstadoPedidoRepository
        extends JpaRepository<HistorialEstadoPedido, Long> {

    // Consulta el historial completo de un pedido
    // desde su registro inicial hasta el último cambio.
    List<HistorialEstadoPedido>
        findByPedido_IdPedidoOrderByFechaCambioAscIdHistorialEstadoAsc(
            Long idPedido
        );

    // Recupera el cambio de estado más reciente del pedido.
    Optional<HistorialEstadoPedido>
        findFirstByPedido_IdPedidoOrderByFechaCambioDescIdHistorialEstadoDesc(
            Long idPedido
        );

    // Consulta las operaciones realizadas por un usuario.
    List<HistorialEstadoPedido>
        findByUsuarioResponsable_IdUsuarioOrderByFechaCambioDesc(
            Long idUsuario
        );

    // Consulta los cambios de un pedido que condujeron
    // a un estado específico.
    List<HistorialEstadoPedido>
        findByPedido_IdPedidoAndEstadoNuevoOrderByFechaCambioAscIdHistorialEstadoAsc(
            Long idPedido,
            EstadoPedido estadoNuevo
        );

    // Comprueba si el pedido ya contiene un cambio
    // de una clasificación determinada.
    boolean existsByPedido_IdPedidoAndTipoCambio(
        Long idPedido,
        TipoCambioEstadoPedido tipoCambio
    );

    // La marca histórica sigue siendo efectiva tras una corrección administrativa de estado.
    boolean existsByPedido_IdPedidoAndEstadoNuevoIn(Long idPedido,
        java.util.Collection<com.panclick.pedidos.model.EstadoPedido> estados);
}
