package com.panclick.usuarios.repository;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.panclick.usuarios.model.VerificacionCorreo;
import com.panclick.usuarios.model.TipoVerificacion;

// Operaciones de verificación del correo
public interface VerificacionCorreoRepository
        extends JpaRepository<VerificacionCorreo, Long> {

    // Buscar una verificación por el hash del token
    Optional<VerificacionCorreo> findByTokenHash(String tokenHash);

    // Contar solicitudes recientes por correo
    long countByCorreoAVerificarAndFechaSolicitudGreaterThanEqual(
            String correoAVerificar, LocalDateTime fechaSolicitud);

    // Invalidar tokens anteriores del mismo tipo
    @Modifying
    @Query("""
            UPDATE VerificacionCorreo v
            SET v.fechaInvalidacion = :fecha
            WHERE v.usuario.idUsuario = :idUsuario
            AND v.tipoVerificacion = :tipo
            AND v.fechaUso IS NULL
            AND v.fechaInvalidacion IS NULL
            AND v.fechaExpiracion > :fecha
            """)
    int invalidarTokensVigentes(
            @Param("idUsuario") Long idUsuario,
            @Param("tipo") TipoVerificacion tipo,
            @Param("fecha") LocalDateTime fecha);

    // Consumir un token vigente una sola vez
    @Modifying
    @Query("""
            UPDATE VerificacionCorreo v
            SET v.fechaUso = :fecha
            WHERE v.tokenHash = :tokenHash
            AND v.fechaUso IS NULL
            AND v.fechaInvalidacion IS NULL
            AND v.fechaSolicitud <= :fecha
            AND v.fechaExpiracion > :fecha
            """)
    int consumirToken(
            @Param("tokenHash") String tokenHash,
            @Param("fecha") LocalDateTime fecha);
}