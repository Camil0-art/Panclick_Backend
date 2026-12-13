package com.panclick.ventas.repository;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.panclick.ventas.model.ComprobanteVenta;
import com.panclick.ventas.model.EstadoComprobante;

// Gestiona el acceso a los comprobantes comerciales,
// sus estados y el control de generación de archivos.
public interface ComprobanteVentaRepository
        extends JpaRepository<ComprobanteVenta, Long> {

    // CONSULTAS COMERCIALES

    // Recupera el comprobante asociado con una venta.
    Optional<ComprobanteVenta> findByVenta_IdVenta(
        Long idVenta
    );

    // Recupera un comprobante mediante su número comercial.
    Optional<ComprobanteVenta> findByNumeroComprobante(
        String numeroComprobante
    );

    // Comprueba si una venta tiene un comprobante asociado.
    boolean existsByVenta_IdVenta(
        Long idVenta
    );

    // Comprueba si un número comercial ya fue utilizado.
    boolean existsByNumeroComprobante(
        String numeroComprobante
    );

    // Consulta comprobantes según su estado de generación.
    List<ComprobanteVenta>
        findByEstadoActualOrderByFechaDeCreacionAsc(
            EstadoComprobante estadoActual
        );

    // Consulta los comprobantes correspondientes a un cliente.
    List<ComprobanteVenta>
        findByVenta_UsuarioCliente_IdUsuarioOrderByFechaDeCreacionDesc(
            Long idUsuario
        );

    // CONSULTAS PAGINADAS

    // Recupera exclusivamente los comprobantes
    // asociados con las compras del cliente.
    Page<ComprobanteVenta>
        findByVenta_UsuarioCliente_IdUsuario(
            Long idUsuario,
            Pageable paginacion
        );

    // Recupera exclusivamente los comprobantes
    // de las ventas gestionadas por el vendedor.
    Page<ComprobanteVenta>
        findByVenta_UsuarioResponsable_IdUsuario(
            Long idUsuario,
            Pageable paginacion
        );

    // CONSULTAS CON CONTROL DE PROPIEDAD

    // Recupera un comprobante únicamente cuando
    // pertenece al cliente autenticado.
    Optional<ComprobanteVenta>
        findByIdComprobanteAndVenta_UsuarioCliente_IdUsuario(
            Long idComprobante,
            Long idUsuario
        );

    // Recupera un comprobante únicamente cuando
    // corresponde a una venta gestionada por el vendedor.
    Optional<ComprobanteVenta>
        findByIdComprobanteAndVenta_UsuarioResponsable_IdUsuario(
            Long idComprobante,
            Long idUsuario
        );

    // BLOQUEO EXCLUSIVO

    // Coordina la generación, descarga y anulación
    // de un comprobante mediante bloqueo de persistencia.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT c
        FROM ComprobanteVenta c
        WHERE c.idComprobante = :id
        """)
    Optional<ComprobanteVenta> buscarPorIdConBloqueo(
        @Param("id") Long id
    );
}