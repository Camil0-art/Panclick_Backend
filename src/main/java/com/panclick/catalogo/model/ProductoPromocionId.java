package com.panclick.catalogo.model;

import jakarta.persistence.*;
import java.io.Serializable;
import java.util.Objects;

// Clave primaria compuesta de productos_de_promocion
@Embeddable
public class ProductoPromocionId implements Serializable {

    private static final long serialVersionUID = 1L;

    @Column(name = "id_promocion")
    private Long idPromocion;

    @Column(name = "id_producto")
    private Long idProducto;

    // Constructores
    public ProductoPromocionId() {
    }

    public ProductoPromocionId(Long idPromocion, Long idProducto) {
        this.idPromocion = idPromocion;
        this.idProducto = idProducto;
    }

    // Getters y Setters

    public Long getIdPromocion() {
        return idPromocion;
    }

    public void setIdPromocion(Long idPromocion) {
        this.idPromocion = idPromocion;
    }

    public Long getIdProducto() {
        return idProducto;
    }

    public void setIdProducto(Long idProducto) {
        this.idProducto = idProducto;
    }

    // Comparar claves compuestas
    @Override
    public boolean equals(Object objeto) {

        if (this == objeto) {
            return true;
        }

        if (!(objeto instanceof ProductoPromocionId otraClave)) {
            return false;
        }

        return Objects.equals(idPromocion, otraClave.idPromocion)
                && Objects.equals(idProducto, otraClave.idProducto);
    }

    @Override
    public int hashCode() {
        return Objects.hash(idPromocion, idProducto);
    }
}