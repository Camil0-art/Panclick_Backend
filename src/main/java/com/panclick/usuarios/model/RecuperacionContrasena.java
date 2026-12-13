package com.panclick.usuarios.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

// Representa la tabla recuperacion_contrasena de MySQL.
// Almacena las solicitudes de recuperación y el estado de sus tokens.
@Entity
@Table(name = "recuperacion_contrasena")
public class RecuperacionContrasena {

    // Identificador único de la solicitud de recuperación.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_recuperacion")
    private Long idRecuperacion;

    // Usuario titular de la solicitud de recuperación.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario", nullable = false)
    private Usuario usuario;

    // Almacena exclusivamente el hash SHA-256 del token.
    // El token original nunca se almacena en la base de datos.
    @Column(
            name = "token_hash",
            nullable = false,
            unique = true,
            length = 64,
            columnDefinition = "CHAR(64)"
    )
    private String tokenHash;

    // Fecha de creación de la solicitud.
    // Se establece desde Java utilizando el reloj del servicio.
    // No puede modificarse después de insertar el registro.
    @Column(
            name = "fecha_solicitud",
            nullable = false,
            updatable = false
    )
    private LocalDateTime fechaSolicitud;

    // Fecha límite para utilizar el token de recuperación.
    @Column(name = "fecha_expiracion", nullable = false)
    private LocalDateTime fechaExpiracion;

    // Fecha en que el token fue utilizado correctamente.
    // Permanece nula mientras el token no haya sido consumido.
    @Column(name = "fecha_uso")
    private LocalDateTime fechaUso;

    // Fecha en que el token fue invalidado.
    // Permanece nula mientras no haya sido invalidado.
    @Column(name = "fecha_invalidacion")
    private LocalDateTime fechaInvalidacion;

    // Constructor vacío requerido por JPA.
    public RecuperacionContrasena() {
    }

    // Obtiene el identificador de la recuperación.
    public Long getIdRecuperacion() {
        return idRecuperacion;
    }

    // Establece el identificador de la recuperación.
    public void setIdRecuperacion(Long idRecuperacion) {
        this.idRecuperacion = idRecuperacion;
    }

    // Obtiene el usuario asociado a la recuperación.
    public Usuario getUsuario() {
        return usuario;
    }

    // Establece el usuario titular de la recuperación.
    public void setUsuario(Usuario usuario) {
        this.usuario = usuario;
    }

    // Obtiene el hash SHA-256 almacenado.
    public String getTokenHash() {
        return tokenHash;
    }

    // Establece el hash del token de recuperación.
    public void setTokenHash(String tokenHash) {
        this.tokenHash = tokenHash;
    }

    // Obtiene la fecha de creación de la solicitud.
    public LocalDateTime getFechaSolicitud() {
        return fechaSolicitud;
    }

    // Establece la fecha de creación antes de persistir la entidad.
    public void setFechaSolicitud(LocalDateTime fechaSolicitud) {
        this.fechaSolicitud = fechaSolicitud;
    }

    // Obtiene la fecha de expiración del token.
    public LocalDateTime getFechaExpiracion() {
        return fechaExpiracion;
    }

    // Establece la fecha de expiración del token.
    public void setFechaExpiracion(LocalDateTime fechaExpiracion) {
        this.fechaExpiracion = fechaExpiracion;
    }

    // Obtiene la fecha en que fue utilizado el token.
    public LocalDateTime getFechaUso() {
        return fechaUso;
    }

    // Establece la fecha de utilización del token.
    public void setFechaUso(LocalDateTime fechaUso) {
        this.fechaUso = fechaUso;
    }

    // Obtiene la fecha de invalidación del token.
    public LocalDateTime getFechaInvalidacion() {
        return fechaInvalidacion;
    }

    // Establece la fecha de invalidación del token.
    public void setFechaInvalidacion(
            LocalDateTime fechaInvalidacion) {

        this.fechaInvalidacion = fechaInvalidacion;
    }
}