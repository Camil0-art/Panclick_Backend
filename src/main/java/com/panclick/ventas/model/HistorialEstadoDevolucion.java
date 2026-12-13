package com.panclick.ventas.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.panclick.usuarios.model.Usuario;

// Conserva la trazabilidad de las operaciones realizadas
// durante el ciclo de vida de una devolución.
@Entity
@Table(name = "historial_estados_devolucion")
public class HistorialEstadoDevolucion {

    // IDENTIFICADOR

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_historial_devolucion")
    private Long idHistorialDevolucion;

    // RELACIONES

    // Devolución sobre la cual se realizó la operación.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_devolucion", nullable = false)
    private Devolucion devolucion;

    // Usuario que originó o ejecutó el cambio registrado.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "id_usuario_responsable",
        nullable = false
    )
    private Usuario usuarioResponsable;

    // INFORMACIÓN DEL CAMBIO

    // Estado anterior, nulo durante el registro inicial.
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_anterior")
    private EstadoDevolucion estadoAnterior;

    // Estado obtenido después de ejecutar la operación.
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_nuevo", nullable = false)
    private EstadoDevolucion estadoNuevo;

    // Clasificación de la transición realizada.
    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_cambio", nullable = false)
    private TipoCambioEstadoDevolucion tipoCambio;

    // Rol histórico del responsable de la devolución.
    // CLIENTE solo se admite durante el registro inicial pendiente.
    @Enumerated(EnumType.STRING)
    @Column(name = "rol_responsable", nullable = false)
    private RolResponsableDevolucion rolResponsable;

    // INFORMACIÓN ECONÓMICA

    // Valor histórico de la devolución durante el cambio.
    @Column(
        name = "valor_devolucion",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal valorDevolucion;

    // JUSTIFICACIÓN

    // Motivo obligatorio de la operación.
    @Column(name = "motivo", nullable = false, length = 500)
    private String motivo;

    // Información complementaria de uso interno.
    @Column(name = "observaciones_internas", length = 1000)
    private String observacionesInternas;

    // FECHA DE AUDITORÍA

    // Fecha administrada automáticamente por MySQL.
    @Column(
        name = "fecha_cambio",
        nullable = false,
        insertable = false,
        updatable = false
    )
    private LocalDateTime fechaCambio;

    // CONSTRUCTOR

    // Constructor requerido por JPA.
    public HistorialEstadoDevolucion() {
    }

    // VALIDACIONES DE INTEGRIDAD

    // Verifica la coherencia del historial antes de persistirlo.
    // La autorización y propiedad del pedido se validan en el servicio.
    @PrePersist
    @PreUpdate
    private void validarHistorial() {

        if (devolucion == null || usuarioResponsable == null) {
            throw new IllegalStateException(
                "La devolución y su responsable son obligatorios"
            );
        }

        if (tipoCambio == null
                || estadoNuevo == null
                || rolResponsable == null) {

            throw new IllegalStateException(
                "El historial requiere tipo de cambio, estado y rol"
            );
        }

        // Verifica las transiciones admitidas por MySQL.
        boolean transicionValida = switch (tipoCambio) {

            case REGISTRO_INICIAL ->
                estadoAnterior == null
                && estadoNuevo == EstadoDevolucion.PENDIENTE;

            case REALIZACION ->
                estadoAnterior == EstadoDevolucion.PENDIENTE
                && estadoNuevo == EstadoDevolucion.REALIZADA;

            case ANULACION ->
                estadoAnterior == EstadoDevolucion.PENDIENTE
                && estadoNuevo == EstadoDevolucion.ANULADA;
        };

        if (!transicionValida) {
            throw new IllegalStateException(
                "La transición de devolución no es válida"
            );
        }

        // El cliente puede originar una obligación pendiente,
        // pero no ejecutar ni anular una devolución.
        if (rolResponsable == RolResponsableDevolucion.CLIENTE
                && tipoCambio
                    != TipoCambioEstadoDevolucion.REGISTRO_INICIAL) {

            throw new IllegalStateException(
                "El cliente solo puede originar una devolución pendiente"
            );
        }

        if (valorDevolucion == null
                || valorDevolucion.signum() <= 0) {

            throw new IllegalStateException(
                "El valor de la devolución debe ser positivo"
            );
        }

        if (motivo == null || motivo.isBlank()) {
            throw new IllegalStateException(
                "El motivo del historial es obligatorio"
            );
        }

        if (motivo.codePointCount(0, motivo.length()) > 500) {
            throw new IllegalStateException(
                "El motivo no puede superar los 500 caracteres"
            );
        }

        if (observacionesInternas != null
                && observacionesInternas.codePointCount(
                    0, observacionesInternas.length()) > 1000) {

            throw new IllegalStateException(
                "Las observaciones no pueden superar los 1000 caracteres"
            );
        }
    }

    // GETTERS Y SETTERS

    public Long getIdHistorialDevolucion() {
        return idHistorialDevolucion;
    }

    public void setIdHistorialDevolucion(
            Long idHistorialDevolucion) {

        this.idHistorialDevolucion = idHistorialDevolucion;
    }

    public Devolucion getDevolucion() {
        return devolucion;
    }

    public void setDevolucion(Devolucion devolucion) {
        this.devolucion = devolucion;
    }

    public Usuario getUsuarioResponsable() {
        return usuarioResponsable;
    }

    public void setUsuarioResponsable(
            Usuario usuarioResponsable) {

        this.usuarioResponsable = usuarioResponsable;
    }

    public EstadoDevolucion getEstadoAnterior() {
        return estadoAnterior;
    }

    public void setEstadoAnterior(
            EstadoDevolucion estadoAnterior) {

        this.estadoAnterior = estadoAnterior;
    }

    public EstadoDevolucion getEstadoNuevo() {
        return estadoNuevo;
    }

    public void setEstadoNuevo(
            EstadoDevolucion estadoNuevo) {

        this.estadoNuevo = estadoNuevo;
    }

    public TipoCambioEstadoDevolucion getTipoCambio() {
        return tipoCambio;
    }

    public void setTipoCambio(
            TipoCambioEstadoDevolucion tipoCambio) {

        this.tipoCambio = tipoCambio;
    }

    // Obtiene el rol histórico del responsable.
    public RolResponsableDevolucion getRolResponsable() {
        return rolResponsable;
    }

    // Asigna el rol específico del historial de devoluciones.
    public void setRolResponsable(
            RolResponsableDevolucion rolResponsable) {

        this.rolResponsable = rolResponsable;
    }

    public BigDecimal getValorDevolucion() {
        return valorDevolucion;
    }

    public void setValorDevolucion(
            BigDecimal valorDevolucion) {

        this.valorDevolucion = valorDevolucion;
    }

    public String getMotivo() {
        return motivo;
    }

    public void setMotivo(String motivo) {
        this.motivo = motivo;
    }

    public String getObservacionesInternas() {
        return observacionesInternas;
    }

    public void setObservacionesInternas(
            String observacionesInternas) {

        this.observacionesInternas = observacionesInternas;
    }

    public LocalDateTime getFechaCambio() {
        return fechaCambio;
    }
}