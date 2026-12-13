package com.panclick.ventas.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.panclick.catalogo.model.Promocion;
import com.panclick.catalogo.model.TipoPromocion;
import com.panclick.pedidos.model.PromocionAplicadaPedido;

// Conserva las condiciones históricas de las promociones
// utilizadas en una venta presencial o en línea.
@Entity
@Table(name = "promociones_aplicadas_venta")
public class PromocionAplicadaVenta {

    // IDENTIFICADOR

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_promocion_aplicada_venta")
    private Long idPromocionAplicadaVenta;

    // RELACIONES

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_venta", nullable = false)
    private Venta venta;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_promocion", nullable = false)
    private Promocion promocion;

    // Aplicación original cuando la venta procede de un pedido.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_promocion_aplicada_pedido")
    private PromocionAplicadaPedido promocionAplicadaPedido;

    // CONDICIONES HISTÓRICAS

    @Column(name = "nombre_promocion", nullable = false, length = 100)
    private String nombrePromocion;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_promocion", nullable = false)
    private TipoPromocion tipoPromocion;

    @Column(name = "cantidad_requerida", nullable = false)
    private Integer cantidadRequerida;

    @Column(name = "precio_unitario_original", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal precioUnitarioOriginal;

    @Column(name = "precio_promocional", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal precioPromocional;

    @Column(name = "prioridad_aplicada", nullable = false)
    private Integer prioridadAplicada;

    // CANTIDADES BENEFICIADAS

    @Column(name = "cantidad_grupos", nullable = false)
    private Integer cantidadGrupos;

    @Column(name = "cantidad_unidades_beneficiadas", nullable = false)
    private Integer cantidadUnidadesBeneficiadas;

    // VALORES COMERCIALES

    @Column(name = "subtotal_sin_promocion", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal subtotalSinPromocion;

    @Column(name = "total_con_promocion", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal totalConPromocion;

    @Column(name = "descuento_total", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal descuentoTotal;

    // FECHA DE AUDITORÍA

    @Column(name = "fecha_de_creacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaDeCreacion;

    // CONSTRUCTOR

    // Constructor requerido por JPA.
    public PromocionAplicadaVenta() {
    }

    // GETTERS Y SETTERS

    // Obtiene el identificador de la aplicación.
    public Long getIdPromocionAplicadaVenta() {
        return idPromocionAplicadaVenta;
    }

    // Establece el identificador de la aplicación.
    public void setIdPromocionAplicadaVenta(Long idPromocionAplicadaVenta) {
        this.idPromocionAplicadaVenta = idPromocionAplicadaVenta;
    }

    // Obtiene la venta beneficiada.
    public Venta getVenta() {
        return venta;
    }

    // Asocia la promoción con su venta.
    public void setVenta(Venta venta) {
        this.venta = venta;
    }

    // Obtiene la promoción original del catálogo.
    public Promocion getPromocion() {
        return promocion;
    }

    // Conserva la relación con la promoción original.
    public void setPromocion(Promocion promocion) {
        this.promocion = promocion;
    }

    // Obtiene la aplicación promocional del pedido.
    public PromocionAplicadaPedido getPromocionAplicadaPedido() {
        return promocionAplicadaPedido;
    }

    // Vincula el beneficio de la venta con su origen histórico.
    public void setPromocionAplicadaPedido(
            PromocionAplicadaPedido promocionAplicadaPedido) {
        this.promocionAplicadaPedido = promocionAplicadaPedido;
    }

    // Obtiene el nombre histórico de la promoción.
    public String getNombrePromocion() {
        return nombrePromocion;
    }

    // Conserva el nombre utilizado en la operación.
    public void setNombrePromocion(String nombrePromocion) {
        this.nombrePromocion = nombrePromocion;
    }

    // Obtiene el tipo de promoción.
    public TipoPromocion getTipoPromocion() {
        return tipoPromocion;
    }

    // Conserva la clasificación promocional aplicada.
    public void setTipoPromocion(TipoPromocion tipoPromocion) {
        this.tipoPromocion = tipoPromocion;
    }

    // Obtiene las unidades necesarias por grupo.
    public Integer getCantidadRequerida() {
        return cantidadRequerida;
    }

    // Registra la cantidad requerida históricamente.
    public void setCantidadRequerida(Integer cantidadRequerida) {
        this.cantidadRequerida = cantidadRequerida;
    }

    // Obtiene el precio individual original.
    public BigDecimal getPrecioUnitarioOriginal() {
        return precioUnitarioOriginal;
    }

    // Conserva el precio base de las unidades beneficiadas.
    public void setPrecioUnitarioOriginal(BigDecimal precioUnitarioOriginal) {
        this.precioUnitarioOriginal = precioUnitarioOriginal;
    }

    // Obtiene el precio fijo del grupo.
    public BigDecimal getPrecioPromocional() {
        return precioPromocional;
    }

    // Registra el precio promocional aplicado.
    public void setPrecioPromocional(BigDecimal precioPromocional) {
        this.precioPromocional = precioPromocional;
    }

    // Obtiene la prioridad histórica.
    public Integer getPrioridadAplicada() {
        return prioridadAplicada;
    }

    // Conserva el orden de aplicación utilizado.
    public void setPrioridadAplicada(Integer prioridadAplicada) {
        this.prioridadAplicada = prioridadAplicada;
    }

    // Obtiene el número de grupos beneficiados.
    public Integer getCantidadGrupos() {
        return cantidadGrupos;
    }

    // Registra los grupos completos aplicados.
    public void setCantidadGrupos(Integer cantidadGrupos) {
        this.cantidadGrupos = cantidadGrupos;
    }

    // Obtiene las unidades beneficiadas.
    public Integer getCantidadUnidadesBeneficiadas() {
        return cantidadUnidadesBeneficiadas;
    }

    // Registra las unidades utilizadas por la promoción.
    public void setCantidadUnidadesBeneficiadas(
            Integer cantidadUnidadesBeneficiadas) {
        this.cantidadUnidadesBeneficiadas = cantidadUnidadesBeneficiadas;
    }

    // Obtiene el subtotal original.
    public BigDecimal getSubtotalSinPromocion() {
        return subtotalSinPromocion;
    }

    // Conserva el importe antes de aplicar la promoción.
    public void setSubtotalSinPromocion(BigDecimal subtotalSinPromocion) {
        this.subtotalSinPromocion = subtotalSinPromocion;
    }

    // Obtiene el total promocional.
    public BigDecimal getTotalConPromocion() {
        return totalConPromocion;
    }

    // Registra el importe después del descuento.
    public void setTotalConPromocion(BigDecimal totalConPromocion) {
        this.totalConPromocion = totalConPromocion;
    }

    // Obtiene el descuento total de la aplicación.
    public BigDecimal getDescuentoTotal() {
        return descuentoTotal;
    }

    // Conserva el ahorro obtenido durante la venta.
    public void setDescuentoTotal(BigDecimal descuentoTotal) {
        this.descuentoTotal = descuentoTotal;
    }

    // Obtiene la fecha de creación registrada por MySQL.
    public LocalDateTime getFechaDeCreacion() {
        return fechaDeCreacion;
    }
}