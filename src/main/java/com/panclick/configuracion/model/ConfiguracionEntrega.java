package com.panclick.configuracion.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.panclick.usuarios.model.Usuario;
import com.panclick.pedidos.model.ModalidadEntrega;

// Representa la tabla configuracion_entrega
@Entity
@Table(name = "configuracion_entrega")
public class ConfiguracionEntrega {

    // Identificador de la configuración
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_configuracion_entrega")
    private Long idConfiguracionEntrega;

    // Usuario responsable
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario_responsable", nullable = false)
    private Usuario usuarioResponsable;

    // Configuración tributaria de la entrega
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_configuracion_tributaria")
    private ConfiguracionTributaria configuracionTributaria;

    // Modalidad de entrega
    @Enumerated(EnumType.STRING)
    @Column(name = "modalidad_entrega", nullable = false, unique = true)
    private ModalidadEntrega modalidadEntrega;

    // Tarifa y valor mínimo
    @Column(name = "tarifa_entrega", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal tarifaEntrega;

    @Column(name = "valor_minimo_pedido", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal valorMinimoPedido;

    // Anticipación del pedido
    @Column(name = "anticipacion_minima_minutos", nullable = false)
    private Integer anticipacionMinimaMinutos;

    @Column(name = "anticipacion_maxima_dias", nullable = false)
    private Integer anticipacionMaximaDias;

    // Estado de la configuración
    @Column(name = "esta_activa", nullable = false)
    private Boolean estaActiva = false;

    // Fechas administradas por MySQL
    @Column(name = "fecha_de_creacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaDeCreacion;

    @Column(name = "fecha_ultima_actualizacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaUltimaActualizacion;

    // Constructor vacío
    public ConfiguracionEntrega() {
    }

    // Getters y Setters

    public Long getIdConfiguracionEntrega() {
        return idConfiguracionEntrega;
    }

    public void setIdConfiguracionEntrega(Long idConfiguracionEntrega) {
        this.idConfiguracionEntrega = idConfiguracionEntrega;
    }

    public Usuario getUsuarioResponsable() {
        return usuarioResponsable;
    }

    public void setUsuarioResponsable(Usuario usuarioResponsable) {
        this.usuarioResponsable = usuarioResponsable;
    }

    public ConfiguracionTributaria getConfiguracionTributaria() {
        return configuracionTributaria;
    }

    public void setConfiguracionTributaria(
            ConfiguracionTributaria configuracionTributaria) {
        this.configuracionTributaria = configuracionTributaria;
    }

    public ModalidadEntrega getModalidadEntrega() {
        return modalidadEntrega;
    }

    public void setModalidadEntrega(ModalidadEntrega modalidadEntrega) {
        this.modalidadEntrega = modalidadEntrega;
    }

    public BigDecimal getTarifaEntrega() {
        return tarifaEntrega;
    }

    public void setTarifaEntrega(BigDecimal tarifaEntrega) {
        this.tarifaEntrega = tarifaEntrega;
    }

    public BigDecimal getValorMinimoPedido() {
        return valorMinimoPedido;
    }

    public void setValorMinimoPedido(BigDecimal valorMinimoPedido) {
        this.valorMinimoPedido = valorMinimoPedido;
    }

    public Integer getAnticipacionMinimaMinutos() {
        return anticipacionMinimaMinutos;
    }

    public void setAnticipacionMinimaMinutos(
            Integer anticipacionMinimaMinutos) {
        this.anticipacionMinimaMinutos = anticipacionMinimaMinutos;
    }

    public Integer getAnticipacionMaximaDias() {
        return anticipacionMaximaDias;
    }

    public void setAnticipacionMaximaDias(Integer anticipacionMaximaDias) {
        this.anticipacionMaximaDias = anticipacionMaximaDias;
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