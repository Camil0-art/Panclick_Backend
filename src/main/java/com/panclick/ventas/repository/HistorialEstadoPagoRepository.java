package com.panclick.ventas.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.panclick.ventas.model.HistorialEstadoPago;

// Gestiona la evidencia histórica de los cambios
// realizados sobre los registros de pago.
public interface HistorialEstadoPagoRepository
        extends JpaRepository<HistorialEstadoPago, Long> {

    // Consulta el historial cronológico de un pago.
    List<HistorialEstadoPago>
        findByPago_IdPagoOrderByFechaCambioAscIdHistorialEstadoPagoAsc(
            Long idPago
        );

    // Recupera el cambio más reciente de un pago.
    Optional<HistorialEstadoPago>
        findFirstByPago_IdPagoOrderByFechaCambioDescIdHistorialEstadoPagoDesc(
            Long idPago
        );

    // Consulta las operaciones realizadas por un responsable.
    List<HistorialEstadoPago>
        findByUsuarioResponsable_IdUsuarioOrderByFechaCambioDesc(
            Long idUsuario
        );

    // Consulta los registros relacionados con un pago anterior.
    List<HistorialEstadoPago> findByPagoAnterior_IdPago(
        Long idPago
    );
}