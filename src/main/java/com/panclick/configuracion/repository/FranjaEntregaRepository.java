package com.panclick.configuracion.repository;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.panclick.configuracion.model.FranjaEntrega;

// Operaciones de acceso a datos de las franjas
public interface FranjaEntregaRepository
        extends JpaRepository<FranjaEntrega, Long> {

    // Consultar franjas activas
    List<FranjaEntrega> findByEstaActivaTrue();

    // Consultar franjas de un horario
    List<FranjaEntrega> findByHorario_IdHorario(Long idHorario);

    // Consultar franjas de una configuración
    List<FranjaEntrega>
            findByConfiguracionEntrega_IdConfiguracionEntrega(
                    Long idConfiguracionEntrega);

    // Consultar franjas activas por horario y configuración
    List<FranjaEntrega>
            findByHorario_IdHorarioAndConfiguracionEntrega_IdConfiguracionEntregaAndEstaActivaTrueOrderByHoraInicioAsc(
                    Long idHorario,
                    Long idConfiguracionEntrega);

    // Bloquear una franja durante la confirmación
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT f FROM FranjaEntrega f
            WHERE f.idFranjaEntrega = :idFranjaEntrega
            """)
    Optional<FranjaEntrega> buscarPorIdConBloqueo(
            @Param("idFranjaEntrega") Long idFranjaEntrega);
}