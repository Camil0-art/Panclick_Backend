package com.panclick.pedidos.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.panclick.catalogo.model.Categoria;
import com.panclick.catalogo.model.Producto;
import com.panclick.configuracion.model.ConfiguracionTributaria;
import com.panclick.configuracion.model.ClasificacionTributaria;

// Representa las líneas comerciales vigentes e históricas de un pedido.
@Entity
@Table(name = "detalle_del_pedido")
public class DetallePedido {

    // IDENTIFICADOR

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_detalle_pedido")
    private Long idDetallePedido;

    // RELACIONES

    // Pedido al cual pertenece el detalle.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_pedido", nullable = false)
    private Pedido pedido;

    // Producto incluido en el pedido.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_producto", nullable = false)
    private Producto producto;

    // Identidad histórica de la categoría al confirmar la línea.
    // No debe sustituirse por la categoría actual del producto.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_categoria", nullable = false)
    private Categoria categoria;

    // Configuración tributaria utilizada en la operación.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "id_configuracion_tributaria",
        nullable = false
    )
    private ConfiguracionTributaria configuracionTributaria;

    // INFORMACIÓN HISTÓRICA

    @Column(name = "nombre_producto", nullable = false, length = 100)
    private String nombreProducto;

    @Column(name = "nombre_categoria", nullable = false, length = 80)
    private String nombreCategoria;

    @Column(name = "cantidad_de_productos", nullable = false)
    private Integer cantidadDeProductos;

    // INFORMACIÓN ECONÓMICA

    // Precio unitario conservado al confirmar la línea.
    @Column(
        name = "precio_unitario",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal precioUnitario;

    @Column(
        name = "subtotal",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal subtotal;

    @Column(
        name = "descuento_aplicado",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal descuentoAplicado = BigDecimal.ZERO;

    // INFORMACIÓN TRIBUTARIA

    @Enumerated(EnumType.STRING)
    @Column(name = "clasificacion_tributaria", nullable = false)
    private ClasificacionTributaria clasificacionTributaria;

    @Column(name = "porcentaje_impuesto", precision = 7, scale = 4)
    private BigDecimal porcentajeImpuesto;

    @Column(
        name = "base_tributaria",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal baseTributaria;

    @Column(
        name = "valor_impuesto",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal valorImpuesto = BigDecimal.ZERO;

    @Column(
        name = "total_detalle",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal totalDetalle;

    // VIGENCIA HISTÓRICA

    // Solo las líneas vigentes participan en los importes actuales.
    @Column(name = "esta_vigente", nullable = false)
    private Boolean estaVigente = true;

    // Fecha en la cual una modificación sustituyó esta línea.
    @Column(name = "fecha_invalidacion")
    private LocalDateTime fechaInvalidacion;

    // Justificación de la sustitución.
    @Column(name = "motivo_invalidacion", length = 500)
    private String motivoInvalidacion;

    // FECHAS DE AUDITORÍA

    // Fechas administradas automáticamente por MySQL.
    @Column(
        name = "fecha_de_creacion",
        nullable = false,
        insertable = false,
        updatable = false
    )
    private LocalDateTime fechaDeCreacion;

    @Column(
        name = "fecha_ultima_actualizacion",
        nullable = false,
        insertable = false,
        updatable = false
    )
    private LocalDateTime fechaUltimaActualizacion;

    // CONSTRUCTOR

    // Constructor requerido por JPA.
    public DetallePedido() {
    }

    // OPERACIONES DE VIGENCIA

    // Invalida una línea sin eliminar su información comercial.
    // Conserva las referencias históricas de promociones y ventas.
    public void invalidar(LocalDateTime fecha, String motivo) {

        if (!Boolean.TRUE.equals(estaVigente)) {
            throw new IllegalStateException(
                "El detalle del pedido ya fue invalidado"
            );
        }

        if (fecha == null) {
            throw new IllegalArgumentException(
                "La fecha de invalidación es obligatoria"
            );
        }

        if (fechaDeCreacion != null
                && fecha.isBefore(fechaDeCreacion)) {

            throw new IllegalArgumentException(
                "La invalidación no puede ser anterior a la creación"
            );
        }

        if (motivo == null || motivo.isBlank()) {
            throw new IllegalArgumentException(
                "El motivo de invalidación es obligatorio"
            );
        }

        String motivoNormalizado = motivo.strip();

        if (motivoNormalizado.codePointCount(
                0, motivoNormalizado.length()) > 500) {

            throw new IllegalArgumentException(
                "El motivo no puede superar los 500 caracteres"
            );
        }

        this.estaVigente = false;
        this.fechaInvalidacion = fecha;
        this.motivoInvalidacion = motivoNormalizado;
    }

    // GETTERS Y SETTERS

    public Long getIdDetallePedido() {
        return idDetallePedido;
    }

    public void setIdDetallePedido(Long idDetallePedido) {
        this.idDetallePedido = idDetallePedido;
    }

    public Pedido getPedido() {
        return pedido;
    }

    public void setPedido(Pedido pedido) {
        this.pedido = pedido;
    }

    public Producto getProducto() {
        return producto;
    }

    public void setProducto(Producto producto) {
        this.producto = producto;
    }

    // Obtiene la categoría histórica de la línea.
    public Categoria getCategoria() {
        return categoria;
    }

    // Asigna la categoría correspondiente a la instantánea comercial.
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

    public String getNombreProducto() {
        return nombreProducto;
    }

    public void setNombreProducto(String nombreProducto) {
        this.nombreProducto = nombreProducto;
    }

    public String getNombreCategoria() {
        return nombreCategoria;
    }

    public void setNombreCategoria(String nombreCategoria) {
        this.nombreCategoria = nombreCategoria;
    }

    public Integer getCantidadDeProductos() {
        return cantidadDeProductos;
    }

    public void setCantidadDeProductos(Integer cantidadDeProductos) {
        this.cantidadDeProductos = cantidadDeProductos;
    }

    public BigDecimal getPrecioUnitario() {
        return precioUnitario;
    }

    public void setPrecioUnitario(BigDecimal precioUnitario) {
        this.precioUnitario = precioUnitario;
    }

    public BigDecimal getSubtotal() {
        return subtotal;
    }

    public void setSubtotal(BigDecimal subtotal) {
        this.subtotal = subtotal;
    }

    public BigDecimal getDescuentoAplicado() {
        return descuentoAplicado;
    }

    public void setDescuentoAplicado(BigDecimal descuentoAplicado) {
        this.descuentoAplicado = descuentoAplicado;
    }

    public ClasificacionTributaria getClasificacionTributaria() {
        return clasificacionTributaria;
    }

    public void setClasificacionTributaria(
            ClasificacionTributaria clasificacionTributaria) {

        this.clasificacionTributaria = clasificacionTributaria;
    }

    public BigDecimal getPorcentajeImpuesto() {
        return porcentajeImpuesto;
    }

    public void setPorcentajeImpuesto(BigDecimal porcentajeImpuesto) {
        this.porcentajeImpuesto = porcentajeImpuesto;
    }

    public BigDecimal getBaseTributaria() {
        return baseTributaria;
    }

    public void setBaseTributaria(BigDecimal baseTributaria) {
        this.baseTributaria = baseTributaria;
    }

    public BigDecimal getValorImpuesto() {
        return valorImpuesto;
    }

    public void setValorImpuesto(BigDecimal valorImpuesto) {
        this.valorImpuesto = valorImpuesto;
    }

    public BigDecimal getTotalDetalle() {
        return totalDetalle;
    }

    public void setTotalDetalle(BigDecimal totalDetalle) {
        this.totalDetalle = totalDetalle;
    }

    // Consulta si la línea pertenece al pedido vigente.
    public Boolean getEstaVigente() {
        return estaVigente;
    }

    // Obtiene la fecha de sustitución de la línea.
    public LocalDateTime getFechaInvalidacion() {
        return fechaInvalidacion;
    }

    // Obtiene la justificación de la sustitución.
    public String getMotivoInvalidacion() {
        return motivoInvalidacion;
    }

    public LocalDateTime getFechaDeCreacion() {
        return fechaDeCreacion;
    }

    public LocalDateTime getFechaUltimaActualizacion() {
        return fechaUltimaActualizacion;
    }
}