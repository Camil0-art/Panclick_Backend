package com.panclick.pedidos.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.panclick.catalogo.model.Promocion;
import com.panclick.catalogo.model.TipoPromocion;

// Representa las condiciones históricas de una promoción
// aplicada durante la creación o modificación de un pedido.
@Entity
@Table(name = "promociones_aplicadas_pedido")
public class PromocionAplicadaPedido {

    // IDENTIFICADOR

    // Identificador único de la aplicación promocional.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_promocion_aplicada")
    private Long idPromocionAplicada;

    // RELACIONES

    // Pedido que recibió el beneficio promocional.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_pedido", nullable = false)
    private Pedido pedido;

    // Promoción original registrada en el catálogo.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_promocion", nullable = false)
    private Promocion promocion;

    // INFORMACIÓN HISTÓRICA

    // Nombre de la promoción al momento de aplicarse.
    @Column(
        name = "nombre_promocion",
        nullable = false,
        length = 100
    )
    private String nombrePromocion;

    // Tipo de promoción utilizado en la operación.
    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_promocion", nullable = false)
    private TipoPromocion tipoPromocion;

    // Cantidad de unidades necesarias para formar un grupo.
    @Column(name = "cantidad_requerida", nullable = false)
    private Integer cantidadRequerida;

    // Precio individual de las unidades antes del descuento.
    @Column(
        name = "precio_unitario_original",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal precioUnitarioOriginal;

    // Precio fijo correspondiente a un grupo promocional.
    @Column(
        name = "precio_promocional",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal precioPromocional;

    // Prioridad que determinó el orden de aplicación.
    @Column(name = "prioridad_aplicada", nullable = false)
    private Integer prioridadAplicada;

    // CANTIDADES PROMOCIONALES

    // Número de grupos completos que recibieron el beneficio.
    @Column(name = "cantidad_grupos", nullable = false)
    private Integer cantidadGrupos;

    // Total de unidades utilizadas por la promoción.
    @Column(
        name = "cantidad_unidades_beneficiadas",
        nullable = false
    )
    private Integer cantidadUnidadesBeneficiadas;

    // VALORES COMERCIALES

    // Valor original de las unidades beneficiadas.
    @Column(
        name = "subtotal_sin_promocion",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal subtotalSinPromocion;

    // Valor de las unidades después de aplicar la promoción.
    @Column(
        name = "total_con_promocion",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal totalConPromocion;

    // Ahorro total obtenido mediante la promoción.
    @Column(
        name = "descuento_total",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal descuentoTotal;

    // VIGENCIA HISTÓRICA

    // Indica si la aplicación pertenece a la composición
    // comercial actual del pedido.
    @Column(name = "esta_vigente", nullable = false)
    private Boolean estaVigente = true;

    // Fecha de aplicación administrada por MySQL.
    @Column(
        name = "fecha_aplicacion",
        nullable = false,
        insertable = false,
        updatable = false
    )
    private LocalDateTime fechaAplicacion;

    // Momento en que la aplicación dejó de estar vigente.
    @Column(name = "fecha_invalidacion")
    private LocalDateTime fechaInvalidacion;

    // Justificación de la invalidación de la promoción.
    @Column(name = "motivo_invalidacion", length = 500)
    private String motivoInvalidacion;

    // CONSTRUCTOR

    // Constructor requerido por JPA para recuperar registros.
    public PromocionAplicadaPedido() {
    }

    // GETTERS Y SETTERS

    // Obtiene el identificador de la aplicación.
    public Long getIdPromocionAplicada() {
        return idPromocionAplicada;
    }

    // Establece el identificador de la aplicación.
    public void setIdPromocionAplicada(
            Long idPromocionAplicada) {

        this.idPromocionAplicada = idPromocionAplicada;
    }

    // Obtiene el pedido beneficiado.
    public Pedido getPedido() {
        return pedido;
    }

    // Asocia la aplicación con su pedido.
    public void setPedido(Pedido pedido) {
        this.pedido = pedido;
    }

    // Obtiene la promoción original.
    public Promocion getPromocion() {
        return promocion;
    }

    // Asocia la promoción original del catálogo.
    public void setPromocion(Promocion promocion) {
        this.promocion = promocion;
    }

    // Obtiene el nombre histórico de la promoción.
    public String getNombrePromocion() {
        return nombrePromocion;
    }

    // Conserva el nombre utilizado durante la aplicación.
    public void setNombrePromocion(String nombrePromocion) {
        this.nombrePromocion = nombrePromocion;
    }

    // Obtiene el tipo de promoción aplicada.
    public TipoPromocion getTipoPromocion() {
        return tipoPromocion;
    }

    // Establece la clasificación histórica de la promoción.
    public void setTipoPromocion(
            TipoPromocion tipoPromocion) {

        this.tipoPromocion = tipoPromocion;
    }

    // Obtiene la cantidad necesaria para formar un grupo.
    public Integer getCantidadRequerida() {
        return cantidadRequerida;
    }

    // Conserva la cantidad requerida originalmente.
    public void setCantidadRequerida(
            Integer cantidadRequerida) {

        this.cantidadRequerida = cantidadRequerida;
    }

    // Obtiene el precio individual antes del descuento.
    public BigDecimal getPrecioUnitarioOriginal() {
        return precioUnitarioOriginal;
    }

    // Establece el precio base histórico de las unidades.
    public void setPrecioUnitarioOriginal(
            BigDecimal precioUnitarioOriginal) {

        this.precioUnitarioOriginal = precioUnitarioOriginal;
    }

    // Obtiene el precio fijo de cada grupo promocional.
    public BigDecimal getPrecioPromocional() {
        return precioPromocional;
    }

    // Conserva el precio promocional aplicado.
    public void setPrecioPromocional(
            BigDecimal precioPromocional) {

        this.precioPromocional = precioPromocional;
    }

    // Obtiene la prioridad histórica de aplicación.
    public Integer getPrioridadAplicada() {
        return prioridadAplicada;
    }

    // Registra la prioridad utilizada por el motor.
    public void setPrioridadAplicada(
            Integer prioridadAplicada) {

        this.prioridadAplicada = prioridadAplicada;
    }

    // Obtiene el número de grupos promocionales.
    public Integer getCantidadGrupos() {
        return cantidadGrupos;
    }

    // Establece la cantidad de grupos completos aplicados.
    public void setCantidadGrupos(Integer cantidadGrupos) {
        this.cantidadGrupos = cantidadGrupos;
    }

    // Obtiene el total de unidades beneficiadas.
    public Integer getCantidadUnidadesBeneficiadas() {
        return cantidadUnidadesBeneficiadas;
    }

    // Registra las unidades consumidas por la promoción.
    public void setCantidadUnidadesBeneficiadas(
            Integer cantidadUnidadesBeneficiadas) {

        this.cantidadUnidadesBeneficiadas =
            cantidadUnidadesBeneficiadas;
    }

    // Obtiene el subtotal antes de aplicar el descuento.
    public BigDecimal getSubtotalSinPromocion() {
        return subtotalSinPromocion;
    }

    // Establece el valor original de las unidades.
    public void setSubtotalSinPromocion(
            BigDecimal subtotalSinPromocion) {

        this.subtotalSinPromocion = subtotalSinPromocion;
    }

    // Obtiene el importe después de aplicar la promoción.
    public BigDecimal getTotalConPromocion() {
        return totalConPromocion;
    }

    // Registra el valor final de los grupos promocionales.
    public void setTotalConPromocion(
            BigDecimal totalConPromocion) {

        this.totalConPromocion = totalConPromocion;
    }

    // Obtiene el ahorro total de la aplicación.
    public BigDecimal getDescuentoTotal() {
        return descuentoTotal;
    }

    // Establece el descuento calculado por el motor.
    public void setDescuentoTotal(BigDecimal descuentoTotal) {
        this.descuentoTotal = descuentoTotal;
    }

    // Consulta si la aplicación continúa vigente.
    public Boolean getEstaVigente() {
        return estaVigente;
    }

    // Obtiene la fecha de aplicación registrada por MySQL.
    public LocalDateTime getFechaAplicacion() {
        return fechaAplicacion;
    }

    // Obtiene la fecha en que se invalidó la aplicación.
    public LocalDateTime getFechaInvalidacion() {
        return fechaInvalidacion;
    }

    // Obtiene la justificación de la invalidación.
    public String getMotivoInvalidacion() {
        return motivoInvalidacion;
    }

    // OPERACIONES DE DOMINIO

    // Invalida una aplicación sin eliminar su información
    // histórica y mantiene coherentes sus datos de vigencia.
    public void invalidar(
            LocalDateTime fecha,
            String motivo) {

        if (!Boolean.TRUE.equals(estaVigente)) {
            throw new IllegalStateException(
                "La promoción aplicada ya fue invalidada"
            );
        }

        if (fecha == null) {
            throw new IllegalArgumentException(
                "La fecha de invalidación es obligatoria"
            );
        }

        if (fechaAplicacion != null
                && fecha.isBefore(fechaAplicacion)) {

            throw new IllegalArgumentException(
                "La invalidación no puede preceder a la aplicación"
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
                "El motivo no puede superar 500 caracteres"
            );
        }

        this.estaVigente = false;
        this.fechaInvalidacion = fecha;
        this.motivoInvalidacion = motivoNormalizado;
    }
}