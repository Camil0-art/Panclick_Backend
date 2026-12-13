package com.panclick.configuracion.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.panclick.configuracion.model.HorarioAtencion;

// Operaciones de acceso a datos de los horarios
public interface HorarioAtencionRepository
        extends JpaRepository<HorarioAtencion, Long> {

    // Consultar todos los horarios ordenados
    List<HorarioAtencion> findAllByOrderByNumeroDiaSemanaAsc();

    // Consultar horarios activos
    List<HorarioAtencion> findByEstaActivoTrueOrderByNumeroDiaSemanaAsc();

    // Buscar por día de la semana
    Optional<HorarioAtencion> findByNumeroDiaSemana(
            Short numeroDiaSemana);

    // Buscar un horario activo por día
    Optional<HorarioAtencion> findByNumeroDiaSemanaAndEstaActivoTrue(
            Short numeroDiaSemana);

    // Verificar si existe un horario para el día
    boolean existsByNumeroDiaSemana(Short numeroDiaSemana);
}