package com.panclick.ventas.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.panclick.ventas.model.HistorialEstadoDevolucion;

// Gestiona la persistencia y consulta cronológica
// del historial de estados de las devoluciones.
public interface HistorialEstadoDevolucionRepository
        extends JpaRepository<HistorialEstadoDevolucion, Long> {

    // Consulta el historial completo de una devolución
    // desde su creación hasta el último cambio.
    List<HistorialEstadoDevolucion>
        findByDevolucion_IdDevolucionOrderByFechaCambioAscIdHistorialDevolucionAsc(
            Long idDevolucion
        );

    // Recupera el cambio más reciente de una devolución.
    Optional<HistorialEstadoDevolucion>
        findFirstByDevolucion_IdDevolucionOrderByFechaCambioDescIdHistorialDevolucionDesc(
            Long idDevolucion
        );

    // Consulta las operaciones realizadas por un responsable.
    List<HistorialEstadoDevolucion>
        findByUsuarioResponsable_IdUsuarioOrderByFechaCambioDesc(
            Long idUsuario
        );
}