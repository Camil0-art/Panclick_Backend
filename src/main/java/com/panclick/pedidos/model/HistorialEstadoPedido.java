package com.panclick.pedidos.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

import com.panclick.usuarios.model.Usuario;

// Conserva la trazabilidad de los cambios de estado
// realizados durante el ciclo de vida de un pedido.
@Entity
@Table(name = "historial_estados_pedido")
public class HistorialEstadoPedido {

    // IDENTIFICADOR

    // Identificador único del registro histórico.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_historial_estado")
    private Long idHistorialEstado;

    // RELACIONES

    // Pedido sobre el cual se realizó el cambio.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_pedido", nullable = false)
    private Pedido pedido;

    // Usuario que ejecutó la operación.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "id_usuario_responsable",
        nullable = false
    )
    private Usuario usuarioResponsable;

    // INFORMACIÓN DEL CAMBIO

    // Estado previo a la operación.
    // Es nulo únicamente durante el registro inicial.
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_anterior")
    private EstadoPedido estadoAnterior;

    // Estado obtenido después de ejecutar la operación.
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_nuevo", nullable = false)
    private EstadoPedido estadoNuevo;

    // Clasificación de la transición realizada.
    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_cambio", nullable = false)
    private TipoCambioEstadoPedido tipoCambio;

    // Rol que tenía el responsable al realizar el cambio.
    @Enumerated(EnumType.STRING)
    @Column(name = "rol_responsable", nullable = false)
    private RolResponsablePedido rolResponsable;

    // JUSTIFICACIÓN

    // Motivo del cambio, obligatorio en operaciones excepcionales.
    @Column(name = "motivo", length = 500)
    private String motivo;

    // Información complementaria de uso administrativo interno.
    @Column(name = "observaciones_internas", length = 1000)
    private String observacionesInternas;

    // FECHA DE AUDITORÍA

    // Momento del cambio registrado automáticamente por MySQL.
    @Column(
        name = "fecha_cambio",
        nullable = false,
        insertable = false,
        updatable = false
    )
    private LocalDateTime fechaCambio;

    // CONSTRUCTOR

    // Constructor requerido por JPA para recuperar el historial.
    public HistorialEstadoPedido() {
    }

    // GETTERS Y SETTERS

    // Obtiene el identificador del registro histórico.
    public Long getIdHistorialEstado() {
        return idHistorialEstado;
    }

    // Establece el identificador del registro histórico.
    public void setIdHistorialEstado(Long idHistorialEstado) {
        this.idHistorialEstado = idHistorialEstado;
    }

    // Obtiene el pedido asociado con el cambio.
    public Pedido getPedido() {
        return pedido;
    }

    // Asocia el historial con el pedido correspondiente.
    public void setPedido(Pedido pedido) {
        this.pedido = pedido;
    }

    // Obtiene el usuario que realizó la operación.
    public Usuario getUsuarioResponsable() {
        return usuarioResponsable;
    }

    // Registra al responsable del cambio de estado.
    public void setUsuarioResponsable(
            Usuario usuarioResponsable) {

        this.usuarioResponsable = usuarioResponsable;
    }

    // Obtiene el estado anterior del pedido.
    public EstadoPedido getEstadoAnterior() {
        return estadoAnterior;
    }

    // Conserva el estado previo a la transición.
    public void setEstadoAnterior(EstadoPedido estadoAnterior) {
        this.estadoAnterior = estadoAnterior;
    }

    // Obtiene el estado resultante del cambio.
    public EstadoPedido getEstadoNuevo() {
        return estadoNuevo;
    }

    // Registra el nuevo estado del pedido.
    public void setEstadoNuevo(EstadoPedido estadoNuevo) {
        this.estadoNuevo = estadoNuevo;
    }

    // Obtiene la clasificación de la transición.
    public TipoCambioEstadoPedido getTipoCambio() {
        return tipoCambio;
    }

    // Identifica la naturaleza del cambio realizado.
    public void setTipoCambio(
            TipoCambioEstadoPedido tipoCambio) {

        this.tipoCambio = tipoCambio;
    }

    // Obtiene el rol histórico del responsable.
    public RolResponsablePedido getRolResponsable() {
        return rolResponsable;
    }

    // Conserva el rol que tenía el usuario durante la operación.
    public void setRolResponsable(
            RolResponsablePedido rolResponsable) {

        this.rolResponsable = rolResponsable;
    }

    // Obtiene la justificación del cambio.
    public String getMotivo() {
        return motivo;
    }

    // Establece el motivo de la transición.
    public void setMotivo(String motivo) {
        this.motivo = motivo;
    }

    // Obtiene las observaciones administrativas.
    public String getObservacionesInternas() {
        return observacionesInternas;
    }

    // Registra información complementaria de uso interno.
    public void setObservacionesInternas(
            String observacionesInternas) {

        this.observacionesInternas = observacionesInternas;
    }

    // Obtiene la fecha del cambio registrada por MySQL.
    public LocalDateTime getFechaCambio() {
        return fechaCambio;
    }
}