package com.panclick.catalogo.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.panclick.configuracion.model.ConfiguracionTributaria;

// Representa la tabla productos
@Entity
@Table(
    name = "productos",
    uniqueConstraints = @UniqueConstraint(
        name = "uq_producto_categoria_nombre",
        columnNames = {"id_categoria", "nombre"}
    )
)
public class Producto {

    // Identificador del producto
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_producto")
    private Long idProducto;

    // Categoría del producto
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_categoria", nullable = false)
    private Categoria categoria;

    // Configuración tributaria
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_configuracion_tributaria", nullable = false)
    private ConfiguracionTributaria configuracionTributaria;

    // Nombre y descripción
    @Column(name = "nombre", nullable = false, length = 100)
    private String nombre;

    @Column(name = "descripcion", length = 1000)
    private String descripcion;

    // Precio de venta
    @Column(name = "precio_de_venta", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal precioDeVenta;

    // Ruta de la imagen
    @Column(name = "imagen_url", length = 500)
    private String imagenUrl;

    // Control de inventario
    @Column(name = "cantidad_disponible", nullable = false)
    private Integer cantidadDisponible = 0;

    @Column(name = "cantidad_minima_inventario", nullable = false)
    private Integer cantidadMinimaInventario = 0;

    // Estado del producto
    @Column(name = "esta_activo", nullable = false)
    private Boolean estaActivo = true;

    // Fechas administradas por MySQL
    @Column(name = "fecha_de_creacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaDeCreacion;

    @Column(name = "fecha_ultima_actualizacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaUltimaActualizacion;

    // Constructor vacío
    public Producto() {
    }

    // Getters y Setters

    public Long getIdProducto() {
        return idProducto;
    }

    public void setIdProducto(Long idProducto) {
        this.idProducto = idProducto;
    }

    public Categoria getCategoria() {
        return categoria;
    }

    public void setCategoria(Categoria categoria) {
        this.categoria = categoria;
    }

    public ConfiguracionTributaria getConfiguracionTributaria() {
        return configuracionTributaria;
    }

    public void setConfiguracionTributaria(
            ConfiguracionTributaria configuracionTributaria) {
        this.configuracionTributaria = configuracionTributaria;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public String getDescripcion() {
        return descripcion;
    }

    public void setDescripcion(String descripcion) {
        this.descripcion = descripcion;
    }

    public BigDecimal getPrecioDeVenta() {
        return precioDeVenta;
    }

    public void setPrecioDeVenta(BigDecimal precioDeVenta) {
        this.precioDeVenta = precioDeVenta;
    }

    public String getImagenUrl() {
        return imagenUrl;
    }

    public void setImagenUrl(String imagenUrl) {
        this.imagenUrl = imagenUrl;
    }

    public Integer getCantidadDisponible() {
        return cantidadDisponible;
    }

    public void setCantidadDisponible(Integer cantidadDisponible) {
        this.cantidadDisponible = cantidadDisponible;
    }

    public Integer getCantidadMinimaInventario() {
        return cantidadMinimaInventario;
    }

    public void setCantidadMinimaInventario(
            Integer cantidadMinimaInventario) {
        this.cantidadMinimaInventario = cantidadMinimaInventario;
    }

    public Boolean getEstaActivo() {
        return estaActivo;
    }

    public void setEstaActivo(Boolean estaActivo) {
        this.estaActivo = estaActivo;
    }

    public LocalDateTime getFechaDeCreacion() {
        return fechaDeCreacion;
    }

    public LocalDateTime getFechaUltimaActualizacion() {
        return fechaUltimaActualizacion;
    }
}