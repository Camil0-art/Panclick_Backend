package com.panclick.configuracion.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.panclick.configuracion.model.ConfiguracionEntrega;
import com.panclick.pedidos.model.ModalidadEntrega;

// Operaciones de acceso a datos de las entregas
public interface ConfiguracionEntregaRepository
        extends JpaRepository<ConfiguracionEntrega, Long> {

    // Consultar configuraciones activas
    List<ConfiguracionEntrega> findByEstaActivaTrue();

    // Buscar por modalidad
    Optional<ConfiguracionEntrega> findByModalidadEntrega(
            ModalidadEntrega modalidadEntrega);

    // Buscar una modalidad activa
    Optional<ConfiguracionEntrega> findByModalidadEntregaAndEstaActivaTrue(
            ModalidadEntrega modalidadEntrega);

    // Verificar si existe una modalidad
    boolean existsByModalidadEntrega(
            ModalidadEntrega modalidadEntrega);
}