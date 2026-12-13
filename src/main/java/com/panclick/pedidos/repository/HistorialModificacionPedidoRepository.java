package com.panclick.pedidos.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.panclick.pedidos.model.HistorialModificacionPedido;
import com.panclick.pedidos.model.TipoModificacionPedido;

// Gestiona la evidencia histórica de las modificaciones
// realizadas sobre pedidos pendientes.
public interface HistorialModificacionPedidoRepository
        extends JpaRepository<HistorialModificacionPedido, Long> {

    // Consulta todas las modificaciones de un pedido
    // respetando su orden cronológico.
    List<HistorialModificacionPedido>
        findByPedido_IdPedidoOrderByFechaModificacionAscIdHistorialModificacionAsc(
            Long idPedido
        );

    // Recupera la modificación más reciente del pedido.
    Optional<HistorialModificacionPedido>
        findFirstByPedido_IdPedidoOrderByFechaModificacionDescIdHistorialModificacionDesc(
            Long idPedido
        );

    // Consulta las modificaciones ejecutadas por un usuario.
    List<HistorialModificacionPedido>
        findByUsuarioResponsable_IdUsuarioOrderByFechaModificacionDesc(
            Long idUsuario
        );

    // Consulta las modificaciones de una clasificación específica.
    List<HistorialModificacionPedido>
        findByPedido_IdPedidoAndTipoModificacionOrderByFechaModificacionAsc(
            Long idPedido,
            TipoModificacionPedido tipoModificacion
        );

    // Obtiene la cantidad de modificaciones registradas
    // durante el ciclo de vida del pedido.
    long countByPedido_IdPedido(Long idPedido);
}