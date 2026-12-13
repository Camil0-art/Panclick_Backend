package com.panclick.ventas.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.panclick.catalogo.model.Producto;
import com.panclick.catalogo.model.Categoria;
import com.panclick.configuracion.model.ConfiguracionTributaria;
import com.panclick.configuracion.model.ClasificacionTributaria;
import com.panclick.pedidos.model.DetallePedido;

// Conserva los productos vendidos, cantidades, precios,
// descuentos e información tributaria histórica.
@Entity
@Table(name = "detalle_de_venta")
public class DetalleVenta {

    // IDENTIFICADOR

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_detalle_venta")
    private Long idDetalleVenta;

    // RELACIONES

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_venta", nullable = false)
    private Venta venta;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_producto", nullable = false)
    private Producto producto;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_categoria", nullable = false)
    private Categoria categoria;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_configuracion_tributaria", nullable = false)
    private ConfiguracionTributaria configuracionTributaria;

    // Línea de origen cuando la venta procede de un pedido.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_detalle_pedido")
    private DetallePedido detallePedido;

    // INFORMACIÓN HISTÓRICA

    @Column(name = "nombre_producto", nullable = false, length = 100)
    private String nombreProducto;

    @Column(name = "nombre_categoria", nullable = false, length = 80)
    private String nombreCategoria;

    @Column(name = "cantidad_de_productos", nullable = false)
    private Integer cantidadDeProductos;

    // VALORES COMERCIALES

    @Column(name = "precio_unitario", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal precioUnitario;

    @Column(name = "subtotal", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal subtotal;

    @Column(name = "descuento_aplicado", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal descuentoAplicado = BigDecimal.ZERO;

    // INFORMACIÓN TRIBUTARIA

    @Enumerated(EnumType.STRING)
    @Column(name = "clasificacion_tributaria", nullable = false)
    private ClasificacionTributaria clasificacionTributaria;

    @Column(name = "porcentaje_impuesto", precision = 7, scale = 4)
    private BigDecimal porcentajeImpuesto;

    @Column(name = "base_tributaria", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal baseTributaria;

    @Column(name = "valor_impuesto", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal valorImpuesto = BigDecimal.ZERO;

    @Column(name = "total_detalle", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal totalDetalle;

    // FECHA DE AUDITORÍA

    @Column(name = "fecha_de_creacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaDeCreacion;

    // CONSTRUCTOR

    // Constructor requerido por JPA.
    public DetalleVenta() {
    }

    // GETTERS Y SETTERS

    // Obtiene el identificador del detalle.
    public Long getIdDetalleVenta() {
        return idDetalleVenta;
    }

    // Establece el identificador del detalle.
    public void setIdDetalleVenta(Long idDetalleVenta) {
        this.idDetalleVenta = idDetalleVenta;
    }

    // Obtiene la venta asociada.
    public Venta getVenta() {
        return venta;
    }

    // Vincula el detalle con su venta.
    public void setVenta(Venta venta) {
        this.venta = venta;
    }

    // Obtiene el producto vendido.
    public Producto getProducto() {
        return producto;
    }

    // Identifica el producto de la operación.
    public void setProducto(Producto producto) {
        this.producto = producto;
    }

    // Obtiene la categoría asociada.
    public Categoria getCategoria() {
        return categoria;
    }

    // Conserva la categoría correspondiente a la venta.
    public void setCategoria(Categoria categoria) {
        this.categoria = categoria;
    }

    // Obtiene la configuración tributaria aplicada.
    public ConfiguracionTributaria getConfiguracionTributaria() {
        return configuracionTributaria;
    }

    // Conserva la configuración tributaria utilizada.
    public void setConfiguracionTributaria(
            ConfiguracionTributaria configuracionTributaria) {
        this.configuracionTributaria = configuracionTributaria;
    }

    // Obtiene la línea original del pedido.
    public DetallePedido getDetallePedido() {
        return detallePedido;
    }

    // Vincula el detalle vendido con su línea de origen.
    public void setDetallePedido(DetallePedido detallePedido) {
        this.detallePedido = detallePedido;
    }

    // Obtiene el nombre histórico del producto.
    public String getNombreProducto() {
        return nombreProducto;
    }

    // Conserva el nombre utilizado durante la venta.
    public void setNombreProducto(String nombreProducto) {
        this.nombreProducto = nombreProducto;
    }

    // Obtiene el nombre histórico de la categoría.
    public String getNombreCategoria() {
        return nombreCategoria;
    }

    // Conserva el nombre de la categoría durante la venta.
    public void setNombreCategoria(String nombreCategoria) {
        this.nombreCategoria = nombreCategoria;
    }

    // Obtiene la cantidad de unidades vendidas.
    public Integer getCantidadDeProductos() {
        return cantidadDeProductos;
    }

    // Registra las unidades correspondientes a la línea.
    public void setCantidadDeProductos(Integer cantidadDeProductos) {
        this.cantidadDeProductos = cantidadDeProductos;
    }

    // Obtiene el precio individual histórico.
    public BigDecimal getPrecioUnitario() {
        return precioUnitario;
    }

    // Conserva el precio utilizado en la operación.
    public void setPrecioUnitario(BigDecimal precioUnitario) {
        this.precioUnitario = precioUnitario;
    }

    // Obtiene el subtotal antes del descuento.
    public BigDecimal getSubtotal() {
        return subtotal;
    }

    // Registra el valor de las unidades antes del descuento.
    public void setSubtotal(BigDecimal subtotal) {
        this.subtotal = subtotal;
    }

    // Obtiene el descuento aplicado a la línea.
    public BigDecimal getDescuentoAplicado() {
        return descuentoAplicado;
    }

    // Conserva el descuento calculado para las unidades.
    public void setDescuentoAplicado(BigDecimal descuentoAplicado) {
        this.descuentoAplicado = descuentoAplicado;
    }

    // Obtiene la clasificación tributaria histórica.
    public ClasificacionTributaria getClasificacionTributaria() {
        return clasificacionTributaria;
    }

    // Registra la clasificación aplicada al producto.
    public void setClasificacionTributaria(
            ClasificacionTributaria clasificacionTributaria) {
        this.clasificacionTributaria = clasificacionTributaria;
    }

    // Obtiene el porcentaje tributario aplicado.
    public BigDecimal getPorcentajeImpuesto() {
        return porcentajeImpuesto;
    }

    // Conserva el porcentaje utilizado durante la venta.
    public void setPorcentajeImpuesto(BigDecimal porcentajeImpuesto) {
        this.porcentajeImpuesto = porcentajeImpuesto;
    }

    // Obtiene la base tributaria de la línea.
    public BigDecimal getBaseTributaria() {
        return baseTributaria;
    }

    // Registra la base calculada por el servicio tributario.
    public void setBaseTributaria(BigDecimal baseTributaria) {
        this.baseTributaria = baseTributaria;
    }

    // Obtiene el impuesto incluido en la línea.
    public BigDecimal getValorImpuesto() {
        return valorImpuesto;
    }

    // Conserva el impuesto calculado para las unidades.
    public void setValorImpuesto(BigDecimal valorImpuesto) {
        this.valorImpuesto = valorImpuesto;
    }

    // Obtiene el importe final de la línea.
    public BigDecimal getTotalDetalle() {
        return totalDetalle;
    }

    // Registra el importe después de descuentos.
    public void setTotalDetalle(BigDecimal totalDetalle) {
        this.totalDetalle = totalDetalle;
    }

    // Obtiene la fecha de creación registrada por MySQL.
    public LocalDateTime getFechaDeCreacion() {
        return fechaDeCreacion;
    }
}