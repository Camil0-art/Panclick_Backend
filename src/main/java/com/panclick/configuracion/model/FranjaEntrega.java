package com.panclick.configuracion.model;

import jakarta.persistence.*;
import java.time.LocalTime;
import java.time.LocalDateTime;

import com.panclick.usuarios.model.Usuario;

// Representa la tabla franjas_de_entrega
@Entity
@Table(
    name = "franjas_de_entrega",
    uniqueConstraints = @UniqueConstraint(
        name = "uq_franja_entrega",
        columnNames = {
            "id_horario",
            "id_configuracion_entrega",
            "hora_inicio",
            "hora_fin"
        }
    )
)
public class FranjaEntrega {

    // Identificador de la franja
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_franja_entrega")
    private Long idFranjaEntrega;

    // Horario de atención
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_horario", nullable = false)
    private HorarioAtencion horario;

    // Configuración de entrega
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_configuracion_entrega", nullable = false)
    private ConfiguracionEntrega configuracionEntrega;

    // Usuario responsable
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario_responsable", nullable = false)
    private Usuario usuarioResponsable;

    // Horas de la franja
    @Column(name = "hora_inicio", nullable = false)
    private LocalTime horaInicio;

    @Column(name = "hora_fin", nullable = false)
    private LocalTime horaFin;

    // Capacidad máxima
    @Column(name = "cupo_maximo", nullable = false)
    private Integer cupoMaximo;

    // Estado de la franja
    @Column(name = "esta_activa", nullable = false)
    private Boolean estaActiva = true;

    // Fechas administradas por MySQL
    @Column(name = "fecha_de_creacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaDeCreacion;

    @Column(name = "fecha_ultima_actualizacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaUltimaActualizacion;

    // Constructor vacío
    public FranjaEntrega() {
    }

    // Getters y Setters

    public Long getIdFranjaEntrega() {
        return idFranjaEntrega;
    }

    public void setIdFranjaEntrega(Long idFranjaEntrega) {
        this.idFranjaEntrega = idFranjaEntrega;
    }

    public HorarioAtencion getHorario() {
        return horario;
    }

    public void setHorario(HorarioAtencion horario) {
        this.horario = horario;
    }

    public ConfiguracionEntrega getConfiguracionEntrega() {
        return configuracionEntrega;
    }

    public void setConfiguracionEntrega(
            ConfiguracionEntrega configuracionEntrega) {
        this.configuracionEntrega = configuracionEntrega;
    }

    public Usuario getUsuarioResponsable() {
        return usuarioResponsable;
    }

    public void setUsuarioResponsable(Usuario usuarioResponsable) {
        this.usuarioResponsable = usuarioResponsable;
    }

    public LocalTime getHoraInicio() {
        return horaInicio;
    }

    public void setHoraInicio(LocalTime horaInicio) {
        this.horaInicio = horaInicio;
    }

    public LocalTime getHoraFin() {
        return horaFin;
    }

    public void setHoraFin(LocalTime horaFin) {
        this.horaFin = horaFin;
    }

    public Integer getCupoMaximo() {
        return cupoMaximo;
    }

    public void setCupoMaximo(Integer cupoMaximo) {
        this.cupoMaximo = cupoMaximo;
    }

    public Boolean getEstaActiva() {
        return estaActiva;
    }

    public void setEstaActiva(Boolean estaActiva) {
        this.estaActiva = estaActiva;
    }

    public LocalDateTime getFechaDeCreacion() {
        return fechaDeCreacion;
    }

    public LocalDateTime getFechaUltimaActualizacion() {
        return fechaUltimaActualizacion;
    }
}