package com.panclick.usuarios.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.panclick.usuarios.model.PoliticaPrivacidad;
import com.panclick.usuarios.model.EstadoPoliticaPrivacidad;

// Operaciones de políticas de privacidad
public interface PoliticaPrivacidadRepository
        extends JpaRepository<PoliticaPrivacidad, Long> {

    // Buscar una política por su versión
    Optional<PoliticaPrivacidad> findByVersion(String version);

    // Comprobar si una versión ya existe
    boolean existsByVersion(String version);

    // Conserva la versión leída hasta confirmar el consentimiento.
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select p from PoliticaPrivacidad p where p.idPolitica = :id")
    Optional<PoliticaPrivacidad> bloquearParaConsentimiento(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PoliticaPrivacidad p where p.idPolitica = :id")
    Optional<PoliticaPrivacidad> bloquearParaCambio(@Param("id") Long id);

    // Escritura acotada que mantiene la protección de las columnas en la entidad.
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update PoliticaPrivacidad p set p.titulo = :titulo, p.contenido = :contenido
            where p.idPolitica = :id and p.estadoActual = :estado
            """)
    int editarBorrador(Long id, EstadoPoliticaPrivacidad estado, String titulo, String contenido);

    // Dos intervalos contiguos son compatibles. Un fin nulo representa vigencia abierta.
    @Query("""
            select count(p) from PoliticaPrivacidad p where p.estadoActual = :estado
            and (:fin is null or p.fechaInicioVigencia < :fin)
            and (p.fechaFinVigencia is null or p.fechaFinVigencia > :inicio)
            """)
    long contarSolapamientos(EstadoPoliticaPrivacidad estado, LocalDateTime inicio, LocalDateTime fin);

    // La versión que se está cerrando se excluye de la comprobación.
    @Query("""
            select count(p) from PoliticaPrivacidad p where p.estadoActual = :estado
            and p.idPolitica <> :anterior and (:fin is null or p.fechaInicioVigencia < :fin)
            and (p.fechaFinVigencia is null or p.fechaFinVigencia > :inicio)
            """)
    long contarSolapamientosExcepto(EstadoPoliticaPrivacidad estado, LocalDateTime inicio,
            LocalDateTime fin, Long anterior);

    boolean existsByEstadoActualAndFechaFinVigencia(EstadoPoliticaPrivacidad estado, LocalDateTime fin);

    boolean existsByEstadoActualAndFechaInicioVigencia(EstadoPoliticaPrivacidad estado, LocalDateTime inicio);

    // Evita cerrar el intervalo antes de un consentimiento ya registrado en ese segundo.
    @Query("select count(a) from AutorizacionTratamiento a where a.politica.idPolitica = :id and a.fechaAutorizacion >= :fin")
    long contarAutorizacionesDesde(Long id, LocalDateTime fin);

    // Consultar políticas según su estado
    List<PoliticaPrivacidad> findByEstadoActual(
            EstadoPoliticaPrivacidad estadoActual);

    // Consultar el historial de políticas
    List<PoliticaPrivacidad> findAllByOrderByFechaDeCreacionDesc();

    // Consultar políticas vigentes en una fecha
    @Query("""
            SELECT p FROM PoliticaPrivacidad p
            WHERE p.estadoActual = :estado
            AND p.fechaPublicacion <= :fecha
            AND p.fechaInicioVigencia <= :fecha
            AND (p.fechaFinVigencia IS NULL
                 OR p.fechaFinVigencia > :fecha)
            ORDER BY p.fechaInicioVigencia DESC
            """)
    List<PoliticaPrivacidad> buscarPoliticasVigentes(
            @Param("estado") EstadoPoliticaPrivacidad estado,
            @Param("fecha") LocalDateTime fecha);
}
