package com.panclick.ventas.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.panclick.ventas.model.HistorialEstadoVenta;

// Gestiona el historial cronológico de las ventas.
public interface HistorialEstadoVentaRepository
        extends JpaRepository<HistorialEstadoVenta, Long> {

    // Consulta los cambios históricos de una venta.
    List<HistorialEstadoVenta>
        findByVenta_IdVentaOrderByFechaCambioAscIdHistorialEstadoVentaAsc(
            Long idVenta
        );

    // Recupera la operación más reciente de una venta.
    Optional<HistorialEstadoVenta>
        findFirstByVenta_IdVentaOrderByFechaCambioDescIdHistorialEstadoVentaDesc(
            Long idVenta
        );

    // Consulta las operaciones realizadas por un responsable.
    List<HistorialEstadoVenta>
        findByUsuarioResponsable_IdUsuarioOrderByFechaCambioDesc(
            Long idUsuario
        );
}