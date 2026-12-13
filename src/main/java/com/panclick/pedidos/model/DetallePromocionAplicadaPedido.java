package com.panclick.pedidos.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

// Identifica las unidades de cada línea del pedido
// que participaron en un grupo promocional específico.
@Entity
@Table(
    name = "detalle_promociones_aplicadas_pedido",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uq_detalle_grupo_promocion",
            columnNames = {
                "id_promocion_aplicada",
                "numero_grupo",
                "id_detalle_pedido"
            }
        )
    }
)
public class DetallePromocionAplicadaPedido {

    // IDENTIFICADOR

    // Identificador único del detalle promocional.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_detalle_promocion_aplicada")
    private Long idDetallePromocionAplicada;

    // RELACIONES

    // Aplicación promocional a la que pertenece el grupo.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "id_promocion_aplicada",
        nullable = false
    )
    private PromocionAplicadaPedido promocionAplicada;

    // Línea del pedido que aportó unidades al grupo.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_detalle_pedido", nullable = false)
    private DetallePedido detallePedido;

    // INFORMACIÓN DEL GRUPO

    // Número que identifica el grupo dentro de la aplicación.
    @Column(name = "numero_grupo", nullable = false)
    private Integer numeroGrupo;

    // Cantidad de unidades aportadas por la línea.
    @Column(name = "cantidad_unidades", nullable = false)
    private Integer cantidadUnidades;

    // VALORES COMERCIALES

    // Precio histórico individual de las unidades participantes.
    @Column(
        name = "precio_unitario_original",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal precioUnitarioOriginal;

    // Valor de las unidades antes de recibir el descuento.
    @Column(
        name = "subtotal_original",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal subtotalOriginal;

    // Parte del descuento asignada a las unidades de la línea.
    @Column(
        name = "descuento_asignado",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal descuentoAsignado;

    // Valor final de las unidades después del descuento.
    @Column(
        name = "total_con_descuento",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal totalConDescuento;

    // FECHA DE AUDITORÍA

    // Fecha de registro administrada automáticamente por MySQL.
    @Column(
        name = "fecha_de_creacion",
        nullable = false,
        insertable = false,
        updatable = false
    )
    private LocalDateTime fechaDeCreacion;

    // CONSTRUCTOR

    // Constructor requerido por JPA para recuperar la entidad.
    public DetallePromocionAplicadaPedido() {
    }

    // GETTERS Y SETTERS

    // Obtiene el identificador del detalle promocional.
    public Long getIdDetallePromocionAplicada() {
        return idDetallePromocionAplicada;
    }

    // Establece el identificador del detalle promocional.
    public void setIdDetallePromocionAplicada(
            Long idDetallePromocionAplicada) {

        this.idDetallePromocionAplicada =
            idDetallePromocionAplicada;
    }

    // Obtiene la promoción aplicada al pedido.
    public PromocionAplicadaPedido getPromocionAplicada() {
        return promocionAplicada;
    }

    // Asocia el detalle con su aplicación promocional.
    public void setPromocionAplicada(
            PromocionAplicadaPedido promocionAplicada) {

        this.promocionAplicada = promocionAplicada;
    }

    // Obtiene la línea del pedido participante.
    public DetallePedido getDetallePedido() {
        return detallePedido;
    }

    // Asocia las unidades beneficiadas con su línea original.
    public void setDetallePedido(DetallePedido detallePedido) {
        this.detallePedido = detallePedido;
    }

    // Obtiene el número del grupo promocional.
    public Integer getNumeroGrupo() {
        return numeroGrupo;
    }

    // Identifica el grupo al que pertenecen las unidades.
    public void setNumeroGrupo(Integer numeroGrupo) {
        this.numeroGrupo = numeroGrupo;
    }

    // Obtiene la cantidad de unidades participantes.
    public Integer getCantidadUnidades() {
        return cantidadUnidades;
    }

    // Establece las unidades utilizadas por el grupo.
    public void setCantidadUnidades(Integer cantidadUnidades) {
        this.cantidadUnidades = cantidadUnidades;
    }

    // Obtiene el precio individual histórico.
    public BigDecimal getPrecioUnitarioOriginal() {
        return precioUnitarioOriginal;
    }

    // Conserva el precio original de las unidades.
    public void setPrecioUnitarioOriginal(
            BigDecimal precioUnitarioOriginal) {

        this.precioUnitarioOriginal = precioUnitarioOriginal;
    }

    // Obtiene el subtotal antes del descuento.
    public BigDecimal getSubtotalOriginal() {
        return subtotalOriginal;
    }

    // Establece el valor original de las unidades participantes.
    public void setSubtotalOriginal(
            BigDecimal subtotalOriginal) {

        this.subtotalOriginal = subtotalOriginal;
    }

    // Obtiene el descuento asignado a la línea.
    public BigDecimal getDescuentoAsignado() {
        return descuentoAsignado;
    }

    // Registra el descuento distribuido por el motor.
    public void setDescuentoAsignado(
            BigDecimal descuentoAsignado) {

        this.descuentoAsignado = descuentoAsignado;
    }

    // Obtiene el importe final de las unidades beneficiadas.
    public BigDecimal getTotalConDescuento() {
        return totalConDescuento;
    }

    // Establece el subtotal después del descuento asignado.
    public void setTotalConDescuento(
            BigDecimal totalConDescuento) {

        this.totalConDescuento = totalConDescuento;
    }

    // Obtiene la fecha de creación registrada por MySQL.
    public LocalDateTime getFechaDeCreacion() {
        return fechaDeCreacion;
    }
}