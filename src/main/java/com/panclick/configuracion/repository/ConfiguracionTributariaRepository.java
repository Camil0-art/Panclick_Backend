package com.panclick.configuracion.repository;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.panclick.configuracion.model.ConfiguracionTributaria;
import com.panclick.configuracion.model.ClasificacionTributaria;

// Gestiona las configuraciones tributarias y sus versiones.
public interface ConfiguracionTributariaRepository
        extends JpaRepository<ConfiguracionTributaria, Long> {

    // Consulta las configuraciones administrativamente activas.
    List<ConfiguracionTributaria> findByEstaActivaTrue();

    // Consulta configuraciones según su clasificación tributaria.
    List<ConfiguracionTributaria> findByClasificacionTributaria(
        ClasificacionTributaria clasificacionTributaria
    );

    // Recupera las versiones históricas de una configuración.
    List<ConfiguracionTributaria> findByNombreOrderByVersionDesc(
        String nombre
    );

    // Recupera una configuración con bloqueo compartido
    // mientras se utiliza en una operación comercial.
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("""
        SELECT c
        FROM ConfiguracionTributaria c
        WHERE c.idConfiguracionTributaria = :id
        """)
    Optional<ConfiguracionTributaria> buscarPorIdConBloqueoLectura(
        @Param("id") Long id
    );

    // Recupera una configuración con bloqueo exclusivo
    // para coordinar modificaciones administrativas.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT c
        FROM ConfiguracionTributaria c
        WHERE c.idConfiguracionTributaria = :id
        """)
    Optional<ConfiguracionTributaria> buscarPorIdConBloqueo(
        @Param("id") Long id
    );
}