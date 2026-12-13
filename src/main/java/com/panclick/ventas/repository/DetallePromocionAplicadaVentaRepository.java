package com.panclick.ventas.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.panclick.ventas.model.DetallePromocionAplicadaVenta;

// Gestiona la trazabilidad de los grupos promocionales
// y los descuentos distribuidos entre las líneas de venta.
public interface DetallePromocionAplicadaVentaRepository
        extends JpaRepository<DetallePromocionAplicadaVenta, Long> {

    // Consulta las líneas participantes de una aplicación promocional.
    List<DetallePromocionAplicadaVenta>
        findByPromocionAplicadaVenta_IdPromocionAplicadaVentaOrderByNumeroGrupoAscDetalleVenta_IdDetalleVentaAsc(
            Long idPromocionAplicadaVenta
        );

    // Consulta los beneficios asociados con una línea de venta.
    List<DetallePromocionAplicadaVenta>
        findByDetalleVenta_IdDetalleVenta(Long idDetalleVenta);

    // Comprueba si una línea ya pertenece a un grupo promocional.
    boolean
        existsByPromocionAplicadaVenta_IdPromocionAplicadaVentaAndNumeroGrupoAndDetalleVenta_IdDetalleVenta(
            Long idPromocionAplicadaVenta,
            Integer numeroGrupo,
            Long idDetalleVenta
        );

    // Recupera los detalles promocionales completos de una venta.
    @Query("""
        SELECT d
        FROM DetallePromocionAplicadaVenta d
        JOIN FETCH d.promocionAplicadaVenta p
        JOIN FETCH d.detalleVenta
        WHERE p.venta.idVenta = :idVenta
        ORDER BY p.prioridadAplicada,
                 p.idPromocionAplicadaVenta,
                 d.numeroGrupo,
                 d.detalleVenta.idDetalleVenta
        """)
    List<DetallePromocionAplicadaVenta> consultarPorVenta(
        @Param("idVenta") Long idVenta
    );
}