package com.panclick.catalogo.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

// Representa la tabla productos_de_promocion
@Entity
@Table(name = "productos_de_promocion")
public class ProductoPromocion {

    // Clave primaria compuesta
    @EmbeddedId
    private ProductoPromocionId id = new ProductoPromocionId();

    // Promoción asociada
    @MapsId("idPromocion")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_promocion", nullable = false)
    private Promocion promocion;

    // Producto asociado
    @MapsId("idProducto")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_producto", nullable = false)
    private Producto producto;

    // Fecha administrada por MySQL
    @Column(name = "fecha_de_asociacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaDeAsociacion;

    // Constructor vacío
    public ProductoPromocion() {
    }

    // Getters y Setters

    public ProductoPromocionId getId() {
        return id;
    }

    public void setId(ProductoPromocionId id) {
        this.id = id;
    }

    public Promocion getPromocion() {
        return promocion;
    }

    public void setPromocion(Promocion promocion) {
        this.promocion = promocion;
    }

    public Producto getProducto() {
        return producto;
    }

    public void setProducto(Producto producto) {
        this.producto = producto;
    }

    public LocalDateTime getFechaDeAsociacion() {
        return fechaDeAsociacion;
    }
}