package com.panclick.ventas.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.panclick.pedidos.model.Pedido;
import com.panclick.usuarios.model.Usuario;
import com.panclick.configuracion.model.ConfiguracionTributaria;
import com.panclick.configuracion.model.ClasificacionTributaria;

// Representa una venta presencial o generada por un pedido,
// conservando sus condiciones comerciales y tributarias.
@Entity
@Table(name = "ventas")
public class Venta {

    // IDENTIFICADOR

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_venta")
    private Long idVenta;

    // RELACIONES

    // Pedido de origen de una venta en línea.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_pedido")
    private Pedido pedido;

    // Cliente identificado durante la operación comercial.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario_cliente")
    private Usuario usuarioCliente;

    // Responsable de registrar la venta.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario_responsable", nullable = false)
    private Usuario usuarioResponsable;

    // Venta anterior sustituida mediante una corrección.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_venta_anterior")
    private Venta ventaAnterior;

    // CLASIFICACIÓN Y ESTADO

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_venta", nullable = false)
    private TipoVenta tipoVenta;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_actual", nullable = false)
    private EstadoVenta estadoActual = EstadoVenta.REGISTRADA;

    // Columna generada que impide duplicar ventas válidas por pedido.
    @Column(
        name = "pedido_con_venta_registrada",
        insertable = false,
        updatable = false
    )
    private Long pedidoConVentaRegistrada;

    // VALORES COMERCIALES

    @Column(name = "subtotal_productos", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal subtotalProductos;

    @Column(name = "total_descuentos", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal totalDescuentos = BigDecimal.ZERO;

    @Column(name = "tarifa_entrega", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal tarifaEntrega = BigDecimal.ZERO;

    // INFORMACIÓN TRIBUTARIA

    @Column(name = "total_base_gravada", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal totalBaseGravada = BigDecimal.ZERO;

    @Column(name = "total_base_exenta", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal totalBaseExenta = BigDecimal.ZERO;

    @Column(name = "total_base_excluida", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal totalBaseExcluida = BigDecimal.ZERO;

    @Column(name = "total_impuestos", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal totalImpuestos = BigDecimal.ZERO;

    // Configuración tributaria utilizada para cobrar la entrega.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_configuracion_tributaria_entrega")
    private ConfiguracionTributaria configuracionTributariaEntrega;

    @Enumerated(EnumType.STRING)
    @Column(name = "clasificacion_tributaria_entrega")
    private ClasificacionTributaria clasificacionTributariaEntrega;

    @Column(name = "porcentaje_impuesto_entrega",
            precision = 7, scale = 4)
    private BigDecimal porcentajeImpuestoEntrega;

    @Column(name = "base_tributaria_entrega", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal baseTributariaEntrega = BigDecimal.ZERO;

    @Column(name = "impuesto_entrega", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal impuestoEntrega = BigDecimal.ZERO;

    // TOTAL Y FECHA COMERCIAL

    @Column(name = "total_venta", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal totalVenta;

    @Column(name = "fecha_venta", nullable = false)
    private LocalDateTime fechaVenta;

    // INFORMACIÓN DE ANULACIÓN

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario_que_anula")
    private Usuario usuarioQueAnula;

    @Column(name = "fecha_anulacion")
    private LocalDateTime fechaAnulacion;

    @Column(name = "motivo_anulacion", length = 500)
    private String motivoAnulacion;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_anulacion")
    private TipoAnulacionVenta tipoAnulacion;

    // FECHAS DE AUDITORÍA

    @Column(name = "fecha_de_creacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaDeCreacion;

    @Column(name = "fecha_ultima_actualizacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaUltimaActualizacion;

    // CONSTRUCTOR

    // Permite que JPA cree y recupere instancias de la entidad.
    public Venta() {
    }

    // GETTERS Y SETTERS

    // Obtiene el identificador de la venta.
    public Long getIdVenta() {
        return idVenta;
    }

    // Establece el identificador de la venta.
    public void setIdVenta(Long idVenta) {
        this.idVenta = idVenta;
    }

    // Obtiene el pedido de origen.
    public Pedido getPedido() {
        return pedido;
    }

    // Asocia la venta con su pedido.
    public void setPedido(Pedido pedido) {
        this.pedido = pedido;
    }

    // Obtiene el cliente relacionado.
    public Usuario getUsuarioCliente() {
        return usuarioCliente;
    }

    // Identifica al cliente de la operación.
    public void setUsuarioCliente(Usuario usuarioCliente) {
        this.usuarioCliente = usuarioCliente;
    }

    // Obtiene el responsable del registro.
    public Usuario getUsuarioResponsable() {
        return usuarioResponsable;
    }

    // Registra al responsable de la venta.
    public void setUsuarioResponsable(Usuario usuarioResponsable) {
        this.usuarioResponsable = usuarioResponsable;
    }

    // Obtiene la venta sustituida.
    public Venta getVentaAnterior() {
        return ventaAnterior;
    }

    // Vincula una venta sustitutiva con la anterior.
    public void setVentaAnterior(Venta ventaAnterior) {
        this.ventaAnterior = ventaAnterior;
    }

    // Obtiene el canal comercial de la venta.
    public TipoVenta getTipoVenta() {
        return tipoVenta;
    }

    // Clasifica la venta como presencial o en línea.
    public void setTipoVenta(TipoVenta tipoVenta) {
        this.tipoVenta = tipoVenta;
    }

    // Obtiene el estado comercial actual.
    public EstadoVenta getEstadoActual() {
        return estadoActual;
    }

    // Actualiza el estado después de validar la operación.
    public void setEstadoActual(EstadoVenta estadoActual) {
        this.estadoActual = estadoActual;
    }

    // Obtiene el identificador generado por MySQL.
    public Long getPedidoConVentaRegistrada() {
        return pedidoConVentaRegistrada;
    }

    // Obtiene el subtotal antes de descuentos.
    public BigDecimal getSubtotalProductos() {
        return subtotalProductos;
    }

    // Registra el subtotal calculado de los productos.
    public void setSubtotalProductos(BigDecimal subtotalProductos) {
        this.subtotalProductos = subtotalProductos;
    }

    // Obtiene los descuentos aplicados.
    public BigDecimal getTotalDescuentos() {
        return totalDescuentos;
    }

    // Conserva el descuento total de la venta.
    public void setTotalDescuentos(BigDecimal totalDescuentos) {
        this.totalDescuentos = totalDescuentos;
    }

    // Obtiene el costo histórico de entrega.
    public BigDecimal getTarifaEntrega() {
        return tarifaEntrega;
    }

    // Registra la tarifa cobrada por la entrega.
    public void setTarifaEntrega(BigDecimal tarifaEntrega) {
        this.tarifaEntrega = tarifaEntrega;
    }

    // Obtiene la base tributaria gravada.
    public BigDecimal getTotalBaseGravada() {
        return totalBaseGravada;
    }

    // Registra el total de bases gravadas.
    public void setTotalBaseGravada(BigDecimal totalBaseGravada) {
        this.totalBaseGravada = totalBaseGravada;
    }

    // Obtiene la base tributaria exenta.
    public BigDecimal getTotalBaseExenta() {
        return totalBaseExenta;
    }

    // Registra el total de bases exentas.
    public void setTotalBaseExenta(BigDecimal totalBaseExenta) {
        this.totalBaseExenta = totalBaseExenta;
    }

    // Obtiene la base tributaria excluida.
    public BigDecimal getTotalBaseExcluida() {
        return totalBaseExcluida;
    }

    // Registra el total de bases excluidas.
    public void setTotalBaseExcluida(BigDecimal totalBaseExcluida) {
        this.totalBaseExcluida = totalBaseExcluida;
    }

    // Obtiene el total de impuestos incluidos.
    public BigDecimal getTotalImpuestos() {
        return totalImpuestos;
    }

    // Conserva los impuestos calculados para la operación.
    public void setTotalImpuestos(BigDecimal totalImpuestos) {
        this.totalImpuestos = totalImpuestos;
    }

    // Obtiene la configuración tributaria de entrega.
    public ConfiguracionTributaria getConfiguracionTributariaEntrega() {
        return configuracionTributariaEntrega;
    }

    // Conserva la configuración tributaria utilizada.
    public void setConfiguracionTributariaEntrega(
            ConfiguracionTributaria configuracionTributariaEntrega) {
        this.configuracionTributariaEntrega =
            configuracionTributariaEntrega;
    }

    // Obtiene la clasificación tributaria histórica de entrega.
    public ClasificacionTributaria getClasificacionTributariaEntrega() {
        return clasificacionTributariaEntrega;
    }

    // Registra la clasificación aplicada a la entrega.
    public void setClasificacionTributariaEntrega(
            ClasificacionTributaria clasificacionTributariaEntrega) {
        this.clasificacionTributariaEntrega =
            clasificacionTributariaEntrega;
    }

    // Obtiene el porcentaje de impuesto de entrega.
    public BigDecimal getPorcentajeImpuestoEntrega() {
        return porcentajeImpuestoEntrega;
    }

    // Conserva el porcentaje tributario aplicado.
    public void setPorcentajeImpuestoEntrega(
            BigDecimal porcentajeImpuestoEntrega) {
        this.porcentajeImpuestoEntrega = porcentajeImpuestoEntrega;
    }

    // Obtiene la base tributaria de entrega.
    public BigDecimal getBaseTributariaEntrega() {
        return baseTributariaEntrega;
    }

    // Registra la base calculada para la entrega.
    public void setBaseTributariaEntrega(
            BigDecimal baseTributariaEntrega) {
        this.baseTributariaEntrega = baseTributariaEntrega;
    }

    // Obtiene el impuesto incluido en la entrega.
    public BigDecimal getImpuestoEntrega() {
        return impuestoEntrega;
    }

    // Registra el impuesto correspondiente a la entrega.
    public void setImpuestoEntrega(BigDecimal impuestoEntrega) {
        this.impuestoEntrega = impuestoEntrega;
    }

    // Obtiene el importe final de la venta.
    public BigDecimal getTotalVenta() {
        return totalVenta;
    }

    // Registra el importe calculado por el servicio.
    public void setTotalVenta(BigDecimal totalVenta) {
        this.totalVenta = totalVenta;
    }

    // Obtiene la fecha efectiva de la venta.
    public LocalDateTime getFechaVenta() {
        return fechaVenta;
    }

    // Registra la fecha comercial de la operación.
    public void setFechaVenta(LocalDateTime fechaVenta) {
        this.fechaVenta = fechaVenta;
    }

    // Obtiene al responsable de la anulación.
    public Usuario getUsuarioQueAnula() {
        return usuarioQueAnula;
    }

    // Registra al administrador que autoriza la anulación.
    public void setUsuarioQueAnula(Usuario usuarioQueAnula) {
        this.usuarioQueAnula = usuarioQueAnula;
    }

    // Obtiene la fecha de anulación.
    public LocalDateTime getFechaAnulacion() {
        return fechaAnulacion;
    }

    // Registra el momento de la anulación autorizada.
    public void setFechaAnulacion(LocalDateTime fechaAnulacion) {
        this.fechaAnulacion = fechaAnulacion;
    }

    // Obtiene la justificación de la anulación.
    public String getMotivoAnulacion() {
        return motivoAnulacion;
    }

    // Conserva el motivo de la invalidación comercial.
    public void setMotivoAnulacion(String motivoAnulacion) {
        this.motivoAnulacion = motivoAnulacion;
    }

    // Obtiene la clasificación de la anulación.
    public TipoAnulacionVenta getTipoAnulacion() {
        return tipoAnulacion;
    }

    // Identifica la causa de la anulación.
    public void setTipoAnulacion(TipoAnulacionVenta tipoAnulacion) {
        this.tipoAnulacion = tipoAnulacion;
    }

    // Obtiene la fecha de creación registrada por MySQL.
    public LocalDateTime getFechaDeCreacion() {
        return fechaDeCreacion;
    }

    // Obtiene la fecha de última actualización.
    public LocalDateTime getFechaUltimaActualizacion() {
        return fechaUltimaActualizacion;
    }
}