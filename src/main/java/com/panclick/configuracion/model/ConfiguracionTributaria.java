package com.panclick.configuracion.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.panclick.usuarios.model.Usuario;

// Representa la tabla configuraciones_tributarias
@Entity
@Table(
    name = "configuraciones_tributarias",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uq_configuracion_tributaria_version",
            columnNames = {"nombre", "version"}
        )
    }
)
public class ConfiguracionTributaria {

    // Identificador de la configuración
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_configuracion_tributaria")
    private Long idConfiguracionTributaria;

    // Usuario responsable
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario_responsable", nullable = false)
    private Usuario usuarioResponsable;

    // Nombre de la configuración
    @Column(name = "nombre", nullable = false, length = 100)
    private String nombre;

    // Versión de la configuración
    @Column(name = "version", nullable = false)
    private Integer version = 1;

    // Descripción
    @Column(name = "descripcion", length = 500)
    private String descripcion;

    // Clasificación tributaria
    @Enumerated(EnumType.STRING)
    @Column(name = "clasificacion_tributaria", nullable = false)
    private ClasificacionTributaria clasificacionTributaria =
            ClasificacionTributaria.PENDIENTE_VALIDACION;

    // Porcentaje del impuesto
    @Column(name = "porcentaje_impuesto", precision = 7, scale = 4)
    private BigDecimal porcentajeImpuesto;

    // Referencia normativa
    @Column(name = "referencia_normativa", length = 500)
    private String referenciaNormativa;

    // Fecha de validación
    @Column(name = "fecha_validacion")
    private LocalDateTime fechaValidacion;

    // Periodo de vigencia
    @Column(name = "fecha_inicio_vigencia")
    private LocalDateTime fechaInicioVigencia;

    @Column(name = "fecha_fin_vigencia")
    private LocalDateTime fechaFinVigencia;

    // Estado de la configuración
    @Column(name = "esta_activa", nullable = false)
    private Boolean estaActiva = false;

    // Fecha administrada por MySQL
    @Column(name = "fecha_de_creacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaDeCreacion;

    // Constructor requerido por JPA
    public ConfiguracionTributaria() {
    }

    // Getters y Setters

    public Long getIdConfiguracionTributaria() {
        return idConfiguracionTributaria;
    }

    public void setIdConfiguracionTributaria(
            Long idConfiguracionTributaria) {
        this.idConfiguracionTributaria = idConfiguracionTributaria;
    }

    public Usuario getUsuarioResponsable() {
        return usuarioResponsable;
    }

    public void setUsuarioResponsable(Usuario usuarioResponsable) {
        this.usuarioResponsable = usuarioResponsable;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public Integer getVersion() {
        return version;
    }

    public void setVersion(Integer version) {
        this.version = version;
    }

    public String getDescripcion() {
        return descripcion;
    }

    public void setDescripcion(String descripcion) {
        this.descripcion = descripcion;
    }

    public ClasificacionTributaria getClasificacionTributaria() {
        return clasificacionTributaria;
    }

    public void setClasificacionTributaria(
            ClasificacionTributaria clasificacionTributaria) {
        this.clasificacionTributaria = clasificacionTributaria;
    }

    public BigDecimal getPorcentajeImpuesto() {
        return porcentajeImpuesto;
    }

    public void setPorcentajeImpuesto(BigDecimal porcentajeImpuesto) {
        this.porcentajeImpuesto = porcentajeImpuesto;
    }

    public String getReferenciaNormativa() {
        return referenciaNormativa;
    }

    public void setReferenciaNormativa(String referenciaNormativa) {
        this.referenciaNormativa = referenciaNormativa;
    }

    public LocalDateTime getFechaValidacion() {
        return fechaValidacion;
    }

    public void setFechaValidacion(LocalDateTime fechaValidacion) {
        this.fechaValidacion = fechaValidacion;
    }

    public LocalDateTime getFechaInicioVigencia() {
        return fechaInicioVigencia;
    }

    public void setFechaInicioVigencia(
            LocalDateTime fechaInicioVigencia) {
        this.fechaInicioVigencia = fechaInicioVigencia;
    }

    public LocalDateTime getFechaFinVigencia() {
        return fechaFinVigencia;
    }

    public void setFechaFinVigencia(LocalDateTime fechaFinVigencia) {
        this.fechaFinVigencia = fechaFinVigencia;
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
}