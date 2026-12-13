package com.panclick.carrito.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

import com.panclick.catalogo.model.Producto;

// Representa la tabla detalle_del_carrito
@Entity
@Table(
    name = "detalle_del_carrito",
    uniqueConstraints = @UniqueConstraint(
        name = "uq_carrito_producto",
        columnNames = {"id_carrito", "id_producto"}
    )
)
public class DetalleCarrito {

    // Identificador del detalle
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_detalle_carrito")
    private Long idDetalleCarrito;

    // Carrito al que pertenece
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_carrito", nullable = false)
    private Carrito carrito;

    // Producto agregado
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_producto", nullable = false)
    private Producto producto;

    // Cantidad de productos
    @Column(name = "cantidad_de_productos", nullable = false)
    private Integer cantidadDeProductos;

    // Fechas administradas por MySQL
    @Column(name = "fecha_de_agregado", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaDeAgregado;

    @Column(name = "fecha_ultima_actualizacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaUltimaActualizacion;

    // Constructor vacío
    public DetalleCarrito() {
    }

    // Getters y Setters

    public Long getIdDetalleCarrito() {
        return idDetalleCarrito;
    }

    public void setIdDetalleCarrito(Long idDetalleCarrito) {
        this.idDetalleCarrito = idDetalleCarrito;
    }

    public Carrito getCarrito() {
        return carrito;
    }

    public void setCarrito(Carrito carrito) {
        this.carrito = carrito;
    }

    public Producto getProducto() {
        return producto;
    }

    public void setProducto(Producto producto) {
        this.producto = producto;
    }

    public Integer getCantidadDeProductos() {
        return cantidadDeProductos;
    }

    public void setCantidadDeProductos(Integer cantidadDeProductos) {
        this.cantidadDeProductos = cantidadDeProductos;
    }

    public LocalDateTime getFechaDeAgregado() {
        return fechaDeAgregado;
    }

    public LocalDateTime getFechaUltimaActualizacion() {
        return fechaUltimaActualizacion;
    }
}