package com.panclick.catalogo.repository;

import java.util.List;
import java.time.LocalDateTime;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.panclick.catalogo.model.Promocion;

// Operaciones de acceso a datos de promociones
public interface PromocionRepository
        extends JpaRepository<Promocion, Long> {

    // Consultar promociones activas
    List<Promocion> findByEstaActivaTrue();

    // Consultar promociones ordenadas
    List<Promocion> findAllByOrderByPrioridadAscIdPromocionAsc();

    // Consultar promociones vigentes
    @Query("""
        SELECT p FROM Promocion p
        WHERE p.estaActiva = true
        AND p.fechaInicio <= :fecha
        AND (p.fechaFin IS NULL OR p.fechaFin > :fecha)
        ORDER BY p.prioridad ASC, p.idPromocion ASC
        """)
    List<Promocion> consultarPromocionesVigentes(
            @Param("fecha") LocalDateTime fecha);
}