package com.panclick.configuracion.model;

import jakarta.persistence.*;
import java.time.LocalTime;
import java.time.LocalDateTime;

import com.panclick.usuarios.model.Usuario;

// Representa la tabla horarios_de_atencion
@Entity
@Table(name = "horarios_de_atencion")
public class HorarioAtencion {

    // Identificador del horario
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_horario")
    private Long idHorario;

    // Usuario responsable
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario_responsable", nullable = false)
    private Usuario usuarioResponsable;

    // Día de la semana
    @Column(name = "numero_dia_semana", nullable = false, unique = true)
    private Short numeroDiaSemana;

    // Horas de atención
    @Column(name = "hora_de_apertura", nullable = false)
    private LocalTime horaDeApertura;

    @Column(name = "hora_de_cierre", nullable = false)
    private LocalTime horaDeCierre;

    // Estado del horario
    @Column(name = "esta_activo", nullable = false)
    private Boolean estaActivo = true;

    // Fechas administradas por MySQL
    @Column(name = "fecha_de_creacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaDeCreacion;

    @Column(name = "fecha_ultima_actualizacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaUltimaActualizacion;

    // Constructor vacío
    public HorarioAtencion() {
    }

    // Getters y Setters

    public Long getIdHorario() {
        return idHorario;
    }

    public void setIdHorario(Long idHorario) {
        this.idHorario = idHorario;
    }

    public Usuario getUsuarioResponsable() {
        return usuarioResponsable;
    }

    public void setUsuarioResponsable(Usuario usuarioResponsable) {
        this.usuarioResponsable = usuarioResponsable;
    }

    public Short getNumeroDiaSemana() {
        return numeroDiaSemana;
    }

    public void setNumeroDiaSemana(Short numeroDiaSemana) {
        this.numeroDiaSemana = numeroDiaSemana;
    }

    public LocalTime getHoraDeApertura() {
        return horaDeApertura;
    }

    public void setHoraDeApertura(LocalTime horaDeApertura) {
        this.horaDeApertura = horaDeApertura;
    }

    public LocalTime getHoraDeCierre() {
        return horaDeCierre;
    }

    public void setHoraDeCierre(LocalTime horaDeCierre) {
        this.horaDeCierre = horaDeCierre;
    }

    public Boolean getEstaActivo() {
        return estaActivo;
    }

    public void setEstaActivo(Boolean estaActivo) {
        this.estaActivo = estaActivo;
    }

    public LocalDateTime getFechaDeCreacion() {
        return fechaDeCreacion;
    }

    public LocalDateTime getFechaUltimaActualizacion() {
        return fechaUltimaActualizacion;
    }
}