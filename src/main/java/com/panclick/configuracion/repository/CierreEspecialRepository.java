package com.panclick.configuracion.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.panclick.configuracion.model.AlcanceCierre;
import com.panclick.configuracion.model.CierreEspecial;

// Gestiona las operaciones de persistencia y consulta
// de los cierres especiales del establecimiento.
public interface CierreEspecialRepository
        extends JpaRepository<CierreEspecial, Long> {

    // Consulta todos los cierres ordenados por fecha de inicio.
    List<CierreEspecial>
        findAllByOrderByFechaHoraInicioDesc();

    // Consulta los cierres habilitados.
    List<CierreEspecial>
        findByEstaActivoTrueOrderByFechaHoraInicioAsc();

    // Consulta los cierres activos de un alcance determinado.
    List<CierreEspecial>
        findByAlcanceCierreAndEstaActivoTrue(
            AlcanceCierre alcanceCierre
        );

    // Recupera un cierre con bloqueo exclusivo para impedir
    // modificaciones simultáneas sobre el mismo registro.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT c
        FROM CierreEspecial c
        WHERE c.idCierreEspecial = :id
        """)
    Optional<CierreEspecial> buscarPorIdConBloqueo(
        @Param("id") Long id
    );

    // Comprueba si una franja coincide total o parcialmente
    // con un cierre activo aplicable a su modalidad.
    @Query("""
        SELECT CASE
            WHEN COUNT(c) > 0 THEN true
            ELSE false
        END
        FROM CierreEspecial c
        WHERE c.estaActivo = true
          AND c.fechaHoraInicio < :fin
          AND c.fechaHoraFin > :inicio
          AND (
              c.alcanceCierre = :alcanceTotal
              OR c.alcanceCierre = :alcanceModalidad
          )
        """)
    boolean existeCierreAplicable(
        @Param("inicio") LocalDateTime inicio,
        @Param("fin") LocalDateTime fin,
        @Param("alcanceTotal") AlcanceCierre alcanceTotal,
        @Param("alcanceModalidad") AlcanceCierre alcanceModalidad
    );
}