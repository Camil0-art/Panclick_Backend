package com.panclick.usuarios.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

// Representa la tabla politicas_privacidad
@Entity
@Table(name = "politicas_privacidad")
public class PoliticaPrivacidad {

    // Identificador de la política
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_politica")
    private Long idPolitica;

    // Versión única de la política
    @Column(name = "version", nullable = false, unique = true, length = 20, updatable = false)
    private String version;

    // Título y contenido
    @Column(name = "titulo", nullable = false, length = 150, updatable = false)
    private String titulo;

    @Column(name = "contenido", nullable = false, updatable = false,
            columnDefinition = "LONGTEXT")
    private String contenido;

    // Clave estable del ámbito. NULL conserva el tratamiento por versión de datos históricos.
    @Column(name = "id_politica_base_consentimiento")
    private Long idPoliticaBaseConsentimiento;

    // Fecha de publicación
    @Column(name = "fecha_publicacion")
    private LocalDateTime fechaPublicacion;

    // Periodo de vigencia
    @Column(name = "fecha_inicio_vigencia")
    private LocalDateTime fechaInicioVigencia;

    @Column(name = "fecha_fin_vigencia")
    private LocalDateTime fechaFinVigencia;

    // Estado actual de la política
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_actual", nullable = false)
    private EstadoPoliticaPrivacidad estadoActual =
            EstadoPoliticaPrivacidad.BORRADOR;

    // Usuario responsable de la política
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario_responsable", nullable = false)
    private Usuario usuarioResponsable;

    // Fecha administrada por MySQL
    @Column(name = "fecha_de_creacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaDeCreacion;

    // Constructor requerido por JPA
    public PoliticaPrivacidad() {
    }

    // Getters y setters

    public Long getIdPolitica() {
        return idPolitica;
    }

    public void setIdPolitica(Long idPolitica) {
        this.idPolitica = idPolitica;
    }

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        this.version = version;
    }

    public String getTitulo() {
        return titulo;
    }

    public void setTitulo(String titulo) {
        this.titulo = titulo;
    }

    public String getContenido() {
        return contenido;
    }

    public void setContenido(String contenido) {
        this.contenido = contenido;
    }

    public Long getIdPoliticaBaseConsentimiento() {
        return idPoliticaBaseConsentimiento;
    }

    public Long obtenerAmbitoConsentimiento() {
        return idPoliticaBaseConsentimiento == null ? idPolitica : idPoliticaBaseConsentimiento;
    }

    // La base sale del borrador que se publica o del ámbito de su predecesora bloqueada.
    public void clasificarConsentimiento(PoliticaPrivacidad equivalente) {
        if (estadoActual != EstadoPoliticaPrivacidad.BORRADOR || idPolitica == null
                || idPoliticaBaseConsentimiento != null
                || (equivalente != null && (equivalente.getEstadoActual() != EstadoPoliticaPrivacidad.PUBLICADA
                        || equivalente.getIdPolitica() == null || idPolitica.equals(equivalente.getIdPolitica())))) {
            throw new IllegalStateException("No se puede clasificar el consentimiento de esta política");
        }
        idPoliticaBaseConsentimiento = equivalente == null ? idPolitica : equivalente.obtenerAmbitoConsentimiento();
    }

    public LocalDateTime getFechaPublicacion() {
        return fechaPublicacion;
    }

    public void setFechaPublicacion(LocalDateTime fechaPublicacion) {
        this.fechaPublicacion = fechaPublicacion;
    }

    public LocalDateTime getFechaInicioVigencia() {
        return fechaInicioVigencia;
    }

    public void setFechaInicioVigencia(LocalDateTime fechaInicioVigencia) {
        this.fechaInicioVigencia = fechaInicioVigencia;
    }

    public LocalDateTime getFechaFinVigencia() {
        return fechaFinVigencia;
    }

    public void setFechaFinVigencia(LocalDateTime fechaFinVigencia) {
        this.fechaFinVigencia = fechaFinVigencia;
    }

    public EstadoPoliticaPrivacidad getEstadoActual() {
        return estadoActual;
    }

    public void setEstadoActual(EstadoPoliticaPrivacidad estadoActual) {
        this.estadoActual = estadoActual;
    }

    public Usuario getUsuarioResponsable() {
        return usuarioResponsable;
    }

    public void setUsuarioResponsable(Usuario usuarioResponsable) {
        this.usuarioResponsable = usuarioResponsable;
    }

    public LocalDateTime getFechaDeCreacion() {
        return fechaDeCreacion;
    }
}
