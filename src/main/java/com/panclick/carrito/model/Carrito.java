package com.panclick.carrito.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

import com.panclick.usuarios.model.Usuario;

// Representa la tabla carritos
@Entity
@Table(name = "carritos")
public class Carrito {

    // Identificador del carrito
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_carrito")
    private Long idCarrito;

    // Usuario propietario
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario", nullable = false)
    private Usuario usuario;

    // Estado actual del carrito
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_actual", nullable = false)
    private EstadoCarrito estadoActual = EstadoCarrito.ACTIVO;

    // Columna generada por MySQL
    @Column(name = "usuario_con_carrito_activo",
            insertable = false, updatable = false, unique = true)
    private Long usuarioConCarritoActivo;

    // Fechas administradas por MySQL
    @Column(name = "fecha_de_creacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaDeCreacion;

    @Column(name = "fecha_ultima_actualizacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaUltimaActualizacion;

    // Constructor vacío
    public Carrito() {
    }

    // Getters y Setters

    public Long getIdCarrito() {
        return idCarrito;
    }

    public void setIdCarrito(Long idCarrito) {
        this.idCarrito = idCarrito;
    }

    public Usuario getUsuario() {
        return usuario;
    }

    public void setUsuario(Usuario usuario) {
        this.usuario = usuario;
    }

    public EstadoCarrito getEstadoActual() {
        return estadoActual;
    }

    public void setEstadoActual(EstadoCarrito estadoActual) {
        this.estadoActual = estadoActual;
    }

    public Long getUsuarioConCarritoActivo() {
        return usuarioConCarritoActivo;
    }

    public LocalDateTime getFechaDeCreacion() {
        return fechaDeCreacion;
    }

    public LocalDateTime getFechaUltimaActualizacion() {
        return fechaUltimaActualizacion;
    }
}