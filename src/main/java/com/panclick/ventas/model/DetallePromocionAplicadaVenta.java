package com.panclick.ventas.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

// Conserva la participación de cada línea de venta
// dentro de los grupos promocionales aplicados.
@Entity
@Table(name = "detalle_promociones_aplicadas_venta")
public class DetallePromocionAplicadaVenta {

    // IDENTIFICADOR

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_detalle_promocion_venta")
    private Long idDetallePromocionVenta;

    // RELACIONES

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_promocion_aplicada_venta", nullable = false)
    private PromocionAplicadaVenta promocionAplicadaVenta;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_detalle_venta", nullable = false)
    private DetalleVenta detalleVenta;

    // INFORMACIÓN DEL GRUPO

    @Column(name = "numero_grupo", nullable = false)
    private Integer numeroGrupo;

    @Column(name = "cantidad_unidades", nullable = false)
    private Integer cantidadUnidades;

    // VALORES COMERCIALES

    @Column(name = "precio_unitario_original", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal precioUnitarioOriginal;

    @Column(name = "subtotal_original", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal subtotalOriginal;

    @Column(name = "descuento_asignado", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal descuentoAsignado;

    @Column(name = "total_con_descuento", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal totalConDescuento;

    // FECHA DE AUDITORÍA

    @Column(name = "fecha_de_creacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaDeCreacion;

    // CONSTRUCTOR

    // Constructor requerido por JPA.
    public DetallePromocionAplicadaVenta() {
    }

    // GETTERS Y SETTERS

    // Obtiene el identificador del detalle promocional.
    public Long getIdDetallePromocionVenta() {
        return idDetallePromocionVenta;
    }

    // Establece el identificador del detalle promocional.
    public void setIdDetallePromocionVenta(Long idDetallePromocionVenta) {
        this.idDetallePromocionVenta = idDetallePromocionVenta;
    }

    // Obtiene la promoción aplicada a la venta.
    public PromocionAplicadaVenta getPromocionAplicadaVenta() {
        return promocionAplicadaVenta;
    }

    // Vincula el detalle con su aplicación promocional.
    public void setPromocionAplicadaVenta(
            PromocionAplicadaVenta promocionAplicadaVenta) {
        this.promocionAplicadaVenta = promocionAplicadaVenta;
    }

    // Obtiene la línea de venta participante.
    public DetalleVenta getDetalleVenta() {
        return detalleVenta;
    }

    // Identifica la línea que aportó unidades al grupo.
    public void setDetalleVenta(DetalleVenta detalleVenta) {
        this.detalleVenta = detalleVenta;
    }

    // Obtiene el número del grupo promocional.
    public Integer getNumeroGrupo() {
        return numeroGrupo;
    }

    // Identifica el grupo al que pertenecen las unidades.
    public void setNumeroGrupo(Integer numeroGrupo) {
        this.numeroGrupo = numeroGrupo;
    }

    // Obtiene las unidades participantes.
    public Integer getCantidadUnidades() {
        return cantidadUnidades;
    }

    // Registra las unidades aportadas por la línea.
    public void setCantidadUnidades(Integer cantidadUnidades) {
        this.cantidadUnidades = cantidadUnidades;
    }

    // Obtiene el precio individual histórico.
    public BigDecimal getPrecioUnitarioOriginal() {
        return precioUnitarioOriginal;
    }

    // Conserva el precio original de las unidades.
    public void setPrecioUnitarioOriginal(BigDecimal precioUnitarioOriginal) {
        this.precioUnitarioOriginal = precioUnitarioOriginal;
    }

    // Obtiene el subtotal antes del descuento.
    public BigDecimal getSubtotalOriginal() {
        return subtotalOriginal;
    }

    // Registra el valor original de las unidades.
    public void setSubtotalOriginal(BigDecimal subtotalOriginal) {
        this.subtotalOriginal = subtotalOriginal;
    }

    // Obtiene el descuento asignado a la línea.
    public BigDecimal getDescuentoAsignado() {
        return descuentoAsignado;
    }

    // Conserva la parte correspondiente del descuento.
    public void setDescuentoAsignado(BigDecimal descuentoAsignado) {
        this.descuentoAsignado = descuentoAsignado;
    }

    // Obtiene el importe final de las unidades beneficiadas.
    public BigDecimal getTotalConDescuento() {
        return totalConDescuento;
    }

    // Registra el importe después del descuento asignado.
    public void setTotalConDescuento(BigDecimal totalConDescuento) {
        this.totalConDescuento = totalConDescuento;
    }

    // Obtiene la fecha de creación registrada por MySQL.
    public LocalDateTime getFechaDeCreacion() {
        return fechaDeCreacion;
    }
}