package com.panclick.configuracion.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

import com.panclick.usuarios.model.Usuario;

// Representa los periodos especiales durante los cuales
// se suspenden una o ambas modalidades de entrega.
@Entity
@Table(name = "cierres_especiales")
public class CierreEspecial {

    // IDENTIFICADOR

    // Identificador único generado por MySQL.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_cierre_especial")
    private Long idCierreEspecial;

    // USUARIO RESPONSABLE

    // Usuario encargado de registrar o gestionar el cierre.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "id_usuario_responsable",
        nullable = false
    )
    private Usuario usuarioResponsable;

    // PERIODO DEL CIERRE

    // Fecha y hora en que comienza la suspensión.
    @Column(name = "fecha_hora_inicio", nullable = false)
    private LocalDateTime fechaHoraInicio;

    // Fecha y hora en que finaliza la suspensión.
    @Column(name = "fecha_hora_fin", nullable = false)
    private LocalDateTime fechaHoraFin;

    // ALCANCE DEL CIERRE

    // Determina las modalidades afectadas por el cierre.
    @Enumerated(EnumType.STRING)
    @Column(name = "alcance_cierre", nullable = false)
    private AlcanceCierre alcanceCierre = AlcanceCierre.TOTAL;

    // JUSTIFICACIÓN

    // Motivo por el cual se suspende temporalmente la atención.
    @Column(name = "motivo", nullable = false, length = 500)
    private String motivo;

    // ESTADO

    // Indica si el cierre debe considerarse al validar entregas.
    @Column(name = "esta_activo", nullable = false)
    private Boolean estaActivo = true;

    // FECHAS DE AUDITORÍA

    // Fecha de creación administrada automáticamente por MySQL.
    @Column(
        name = "fecha_de_creacion",
        nullable = false,
        insertable = false,
        updatable = false
    )
    private LocalDateTime fechaDeCreacion;

    // Fecha de la última modificación administrada por MySQL.
    @Column(
        name = "fecha_ultima_actualizacion",
        nullable = false,
        insertable = false,
        updatable = false
    )
    private LocalDateTime fechaUltimaActualizacion;

    // CONSTRUCTOR

    // Constructor requerido por JPA para recuperar la entidad.
    public CierreEspecial() {
    }

    // GETTERS Y SETTERS

    // Obtiene el identificador del cierre especial.
    public Long getIdCierreEspecial() {
        return idCierreEspecial;
    }

    // Establece el identificador del cierre especial.
    public void setIdCierreEspecial(Long idCierreEspecial) {
        this.idCierreEspecial = idCierreEspecial;
    }

    // Obtiene el usuario responsable del cierre.
    public Usuario getUsuarioResponsable() {
        return usuarioResponsable;
    }

    // Asigna el usuario responsable de gestionar el cierre.
    public void setUsuarioResponsable(
            Usuario usuarioResponsable) {

        this.usuarioResponsable = usuarioResponsable;
    }

    // Obtiene la fecha y hora de inicio del cierre.
    public LocalDateTime getFechaHoraInicio() {
        return fechaHoraInicio;
    }

    // Establece el momento en que comienza el cierre.
    public void setFechaHoraInicio(
            LocalDateTime fechaHoraInicio) {

        this.fechaHoraInicio = fechaHoraInicio;
    }

    // Obtiene la fecha y hora de finalización.
    public LocalDateTime getFechaHoraFin() {
        return fechaHoraFin;
    }

    // Establece el momento en que finaliza el cierre.
    public void setFechaHoraFin(
            LocalDateTime fechaHoraFin) {

        this.fechaHoraFin = fechaHoraFin;
    }

    // Obtiene las modalidades afectadas por el cierre.
    public AlcanceCierre getAlcanceCierre() {
        return alcanceCierre;
    }

    // Define las modalidades que serán suspendidas.
    public void setAlcanceCierre(
            AlcanceCierre alcanceCierre) {

        this.alcanceCierre = alcanceCierre;
    }

    // Obtiene la justificación registrada.
    public String getMotivo() {
        return motivo;
    }

    // Establece la justificación del cierre especial.
    public void setMotivo(String motivo) {
        this.motivo = motivo;
    }

    // Consulta si el cierre se encuentra habilitado.
    public Boolean getEstaActivo() {
        return estaActivo;
    }

    // Habilita o deshabilita el cierre sin eliminar su registro.
    public void setEstaActivo(Boolean estaActivo) {
        this.estaActivo = estaActivo;
    }

    // Obtiene la fecha de creación registrada por MySQL.
    public LocalDateTime getFechaDeCreacion() {
        return fechaDeCreacion;
    }

    // Obtiene la fecha de la última modificación.
    public LocalDateTime getFechaUltimaActualizacion() {
        return fechaUltimaActualizacion;
    }
}