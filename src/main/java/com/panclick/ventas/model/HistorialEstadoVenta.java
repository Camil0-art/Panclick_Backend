package com.panclick.ventas.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

import com.panclick.usuarios.model.Usuario;

// Conserva la trazabilidad del registro, anulación
// y sustitución de las ventas.
@Entity
@Table(name = "historial_estados_venta")
public class HistorialEstadoVenta {

    // IDENTIFICADOR

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_historial_estado_venta")
    private Long idHistorialEstadoVenta;

    // RELACIONES

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_venta", nullable = false)
    private Venta venta;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario_responsable", nullable = false)
    private Usuario usuarioResponsable;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_venta_anterior")
    private Venta ventaAnterior;

    // INFORMACIÓN DEL CAMBIO

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_anterior")
    private EstadoVenta estadoAnterior;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_nuevo", nullable = false)
    private EstadoVenta estadoNuevo;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_cambio", nullable = false)
    private TipoCambioEstadoVenta tipoCambio;

    @Enumerated(EnumType.STRING)
    @Column(name = "rol_responsable", nullable = false)
    private RolResponsableComercial rolResponsable;

    // JUSTIFICACIÓN

    @Column(name = "motivo", length = 500)
    private String motivo;

    @Column(name = "observaciones_internas", length = 1000)
    private String observacionesInternas;

    // FECHA DE AUDITORÍA

    @Column(name = "fecha_cambio", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaCambio;

    // CONSTRUCTOR

    // Constructor requerido por JPA.
    public HistorialEstadoVenta() {
    }

    // GETTERS Y SETTERS

    // Obtiene el identificador del historial.
    public Long getIdHistorialEstadoVenta() {
        return idHistorialEstadoVenta;
    }

    // Establece el identificador del historial.
    public void setIdHistorialEstadoVenta(Long idHistorialEstadoVenta) {
        this.idHistorialEstadoVenta = idHistorialEstadoVenta;
    }

    // Obtiene la venta relacionada.
    public Venta getVenta() {
        return venta;
    }

    // Vincula el historial con su venta.
    public void setVenta(Venta venta) {
        this.venta = venta;
    }

    // Obtiene al responsable de la operación.
    public Usuario getUsuarioResponsable() {
        return usuarioResponsable;
    }

    // Registra al usuario que ejecutó el cambio.
    public void setUsuarioResponsable(Usuario usuarioResponsable) {
        this.usuarioResponsable = usuarioResponsable;
    }

    // Obtiene la venta anterior sustituida.
    public Venta getVentaAnterior() {
        return ventaAnterior;
    }

    // Conserva la relación con la venta sustituida.
    public void setVentaAnterior(Venta ventaAnterior) {
        this.ventaAnterior = ventaAnterior;
    }

    // Obtiene el estado previo a la operación.
    public EstadoVenta getEstadoAnterior() {
        return estadoAnterior;
    }

    // Registra el estado anterior, nulo durante la creación.
    public void setEstadoAnterior(EstadoVenta estadoAnterior) {
        this.estadoAnterior = estadoAnterior;
    }

    // Obtiene el estado resultante.
    public EstadoVenta getEstadoNuevo() {
        return estadoNuevo;
    }

    // Registra el estado posterior a la operación.
    public void setEstadoNuevo(EstadoVenta estadoNuevo) {
        this.estadoNuevo = estadoNuevo;
    }

    // Obtiene la clasificación del cambio.
    public TipoCambioEstadoVenta getTipoCambio() {
        return tipoCambio;
    }

    // Identifica el registro, anulación o sustitución.
    public void setTipoCambio(TipoCambioEstadoVenta tipoCambio) {
        this.tipoCambio = tipoCambio;
    }

    // Obtiene el rol histórico del responsable.
    public RolResponsableComercial getRolResponsable() {
        return rolResponsable;
    }

    // Conserva el rol utilizado durante la operación.
    public void setRolResponsable(
            RolResponsableComercial rolResponsable) {
        this.rolResponsable = rolResponsable;
    }

    // Obtiene la justificación del cambio.
    public String getMotivo() {
        return motivo;
    }

    // Registra el motivo de la operación.
    public void setMotivo(String motivo) {
        this.motivo = motivo;
    }

    // Obtiene las observaciones administrativas.
    public String getObservacionesInternas() {
        return observacionesInternas;
    }

    // Registra información complementaria de uso interno.
    public void setObservacionesInternas(String observacionesInternas) {
        this.observacionesInternas = observacionesInternas;
    }

    // Obtiene la fecha registrada por MySQL.
    public LocalDateTime getFechaCambio() {
        return fechaCambio;
    }
}