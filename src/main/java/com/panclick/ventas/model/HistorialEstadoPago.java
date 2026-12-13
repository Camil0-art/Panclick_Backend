package com.panclick.ventas.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

import com.panclick.usuarios.model.Usuario;

// Conserva la trazabilidad de los registros de pago
// y sus cambios de estado.
@Entity
@Table(name = "historial_estados_pago")
public class HistorialEstadoPago {

    // IDENTIFICADOR

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_historial_estado_pago")
    private Long idHistorialEstadoPago;

    // RELACIONES

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_pago", nullable = false)
    private Pago pago;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario_responsable", nullable = false)
    private Usuario usuarioResponsable;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_pago_anterior")
    private Pago pagoAnterior;

    // INFORMACIÓN DEL CAMBIO

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_anterior")
    private EstadoRegistroPago estadoAnterior;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_nuevo", nullable = false)
    private EstadoRegistroPago estadoNuevo;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_cambio", nullable = false)
    private TipoCambioEstadoPago tipoCambio;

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
    public HistorialEstadoPago() {
    }

    // GETTERS Y SETTERS

    // Obtiene el identificador del historial.
    public Long getIdHistorialEstadoPago() {
        return idHistorialEstadoPago;
    }

    // Establece el identificador del historial.
    public void setIdHistorialEstadoPago(Long idHistorialEstadoPago) {
        this.idHistorialEstadoPago = idHistorialEstadoPago;
    }

    // Obtiene el pago asociado.
    public Pago getPago() {
        return pago;
    }

    // Vincula el historial con su registro de pago.
    public void setPago(Pago pago) {
        this.pago = pago;
    }

    // Obtiene al responsable del cambio.
    public Usuario getUsuarioResponsable() {
        return usuarioResponsable;
    }

    // Registra al usuario que realizó la operación.
    public void setUsuarioResponsable(Usuario usuarioResponsable) {
        this.usuarioResponsable = usuarioResponsable;
    }

    // Obtiene el pago anterior relacionado.
    public Pago getPagoAnterior() {
        return pagoAnterior;
    }

    // Conserva la relación histórica con el pago anterior.
    public void setPagoAnterior(Pago pagoAnterior) {
        this.pagoAnterior = pagoAnterior;
    }

    // Obtiene el estado anterior del registro.
    public EstadoRegistroPago getEstadoAnterior() {
        return estadoAnterior;
    }

    // Registra el estado previo a la operación.
    public void setEstadoAnterior(EstadoRegistroPago estadoAnterior) {
        this.estadoAnterior = estadoAnterior;
    }

    // Obtiene el estado resultante del cambio.
    public EstadoRegistroPago getEstadoNuevo() {
        return estadoNuevo;
    }

    // Registra el estado posterior a la operación.
    public void setEstadoNuevo(EstadoRegistroPago estadoNuevo) {
        this.estadoNuevo = estadoNuevo;
    }

    // Obtiene la clasificación del cambio.
    public TipoCambioEstadoPago getTipoCambio() {
        return tipoCambio;
    }

    // Identifica la naturaleza de la operación registrada.
    public void setTipoCambio(TipoCambioEstadoPago tipoCambio) {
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

    // Conserva información complementaria de uso interno.
    public void setObservacionesInternas(String observacionesInternas) {
        this.observacionesInternas = observacionesInternas;
    }

    // Obtiene la fecha del cambio registrada por MySQL.
    public LocalDateTime getFechaCambio() {
        return fechaCambio;
    }
}