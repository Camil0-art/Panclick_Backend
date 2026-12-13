package com.panclick.usuarios.repository;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.panclick.usuarios.model.RecuperacionContrasena;

// Operaciones de recuperación de contraseña
public interface RecuperacionContrasenaRepository
        extends JpaRepository<RecuperacionContrasena, Long> {

    // Buscar una solicitud por el hash del token
    Optional<RecuperacionContrasena> findByTokenHash(String tokenHash);

    // Contar solicitudes recientes del usuario
    long countByUsuario_IdUsuarioAndFechaSolicitudGreaterThan(
            Long idUsuario, LocalDateTime fechaSolicitud);

    // Invalidar los tokens anteriores que siguen vigentes
    @Modifying
    @Query("""
            UPDATE RecuperacionContrasena r
            SET r.fechaInvalidacion = :fecha
            WHERE r.usuario.idUsuario = :idUsuario
            AND r.fechaUso IS NULL
            AND r.fechaInvalidacion IS NULL
            AND r.fechaExpiracion > :fecha
            """)
    int invalidarTokensVigentes(
            @Param("idUsuario") Long idUsuario,
            @Param("fecha") LocalDateTime fecha);

    // Marcar un token vigente como utilizado
    @Modifying
    @Query("""
            UPDATE RecuperacionContrasena r
            SET r.fechaUso = :fecha
            WHERE r.tokenHash = :tokenHash
            AND r.fechaUso IS NULL
            AND r.fechaInvalidacion IS NULL
            AND r.fechaSolicitud <= :fecha
            AND r.fechaExpiracion > :fecha
            """)
    int consumirToken(
            @Param("tokenHash") String tokenHash,
            @Param("fecha") LocalDateTime fecha);
}