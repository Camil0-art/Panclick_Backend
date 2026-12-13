package com.panclick.usuarios.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

// Representa la tabla verificaciones_correo
@Entity
@Table(name = "verificaciones_correo")
public class VerificacionCorreo {

    // Identificador de la verificación
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_verificacion")
    private Long idVerificacion;

    // Usuario que solicita la verificación
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario", nullable = false)
    private Usuario usuario;

    // Correo electrónico que se desea verificar
    @Column(name = "correo_a_verificar", nullable = false, length = 254)
    private String correoAVerificar;

    // Motivo de la verificación
    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_verificacion", nullable = false)
    private TipoVerificacion tipoVerificacion;

    // Hash SHA-256 del token
    @Column(name = "token_hash", nullable = false,
            unique = true, length = 64,
            columnDefinition = "CHAR(64)")
    private String tokenHash;

    // Fecha de solicitud administrada por MySQL
    @Column(name = "fecha_solicitud", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaSolicitud;

    // Fecha límite para utilizar el token
    @Column(name = "fecha_expiracion", nullable = false)
    private LocalDateTime fechaExpiracion;

    // Fecha en que se utilizó el token
    @Column(name = "fecha_uso")
    private LocalDateTime fechaUso;

    // Fecha en que se invalidó el token
    @Column(name = "fecha_invalidacion")
    private LocalDateTime fechaInvalidacion;

    // Constructor requerido por JPA
    public VerificacionCorreo() {
    }

    // Getters y setters

    public Long getIdVerificacion() {
        return idVerificacion;
    }

    public void setIdVerificacion(Long idVerificacion) {
        this.idVerificacion = idVerificacion;
    }

    public Usuario getUsuario() {
        return usuario;
    }

    public void setUsuario(Usuario usuario) {
        this.usuario = usuario;
    }

    public String getCorreoAVerificar() {
        return correoAVerificar;
    }

    public void setCorreoAVerificar(String correoAVerificar) {
        this.correoAVerificar = correoAVerificar;
    }

    public TipoVerificacion getTipoVerificacion() {
        return tipoVerificacion;
    }

    public void setTipoVerificacion(TipoVerificacion tipoVerificacion) {
        this.tipoVerificacion = tipoVerificacion;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public void setTokenHash(String tokenHash) {
        this.tokenHash = tokenHash;
    }

    public LocalDateTime getFechaSolicitud() {
        return fechaSolicitud;
    }

    public LocalDateTime getFechaExpiracion() {
        return fechaExpiracion;
    }

    public void setFechaExpiracion(LocalDateTime fechaExpiracion) {
        this.fechaExpiracion = fechaExpiracion;
    }

    public LocalDateTime getFechaUso() {
        return fechaUso;
    }

    public void setFechaUso(LocalDateTime fechaUso) {
        this.fechaUso = fechaUso;
    }

    public LocalDateTime getFechaInvalidacion() {
        return fechaInvalidacion;
    }

    public void setFechaInvalidacion(LocalDateTime fechaInvalidacion) {
        this.fechaInvalidacion = fechaInvalidacion;
    }
}