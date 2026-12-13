package com.panclick.pedidos.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.panclick.usuarios.model.Usuario;

// Conserva los cambios realizados sobre pedidos pendientes,
// incluyendo condiciones anteriores, nuevas y su aceptación.
@Entity
@Table(name = "historial_modificaciones_pedido")
public class HistorialModificacionPedido {

    // IDENTIFICADOR

    // Identificador único de la modificación registrada.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_historial_modificacion")
    private Long idHistorialModificacion;

    // RELACIONES

    // Pedido sobre el cual se realizó la modificación.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_pedido", nullable = false)
    private Pedido pedido;

    // Usuario responsable de ejecutar la modificación.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "id_usuario_responsable",
        nullable = false
    )
    private Usuario usuarioResponsable;

    // CLASIFICACIÓN HISTÓRICA

    // Rol que tenía el responsable durante la operación.
    @Enumerated(EnumType.STRING)
    @Column(name = "rol_responsable", nullable = false)
    private RolResponsablePedido rolResponsable;

    // Identifica los datos afectados por la modificación.
    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_modificacion", nullable = false)
    private TipoModificacionPedido tipoModificacion;

    // Estado permitido al registrar una modificación ordinaria.
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_pedido", nullable = false)
    private EstadoPedidoModificable estadoPedido =
        EstadoPedidoModificable.PENDIENTE;

    // INFORMACIÓN HISTÓRICA EN JSON

    // Representación de las condiciones anteriores del pedido.
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(
        name = "datos_anteriores",
        nullable = false,
        columnDefinition = "JSON"
    )
    private Map<String, Object> datosAnteriores;

    // Representación de las condiciones posteriores al cambio.
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(
        name = "datos_nuevos",
        nullable = false,
        columnDefinition = "JSON"
    )
    private Map<String, Object> datosNuevos;

    // VALORES COMERCIALES ANTERIORES

    // Subtotal de productos antes de la modificación.
    @Column(
        name = "subtotal_anterior",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal subtotalAnterior;

    // Descuentos aplicados antes de la modificación.
    @Column(
        name = "descuentos_anteriores",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal descuentosAnteriores;

    // Costo de entrega anterior.
    @Column(
        name = "tarifa_entrega_anterior",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal tarifaEntregaAnterior;

    // Importe total del pedido antes del cambio.
    @Column(
        name = "total_anterior",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal totalAnterior;

    // VALORES COMERCIALES NUEVOS

    // Subtotal de productos después de la modificación.
    @Column(
        name = "subtotal_nuevo",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal subtotalNuevo;

    // Descuentos recalculados después del cambio.
    @Column(
        name = "descuentos_nuevos",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal descuentosNuevos;

    // Costo de entrega después de la modificación.
    @Column(
        name = "tarifa_entrega_nueva",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal tarifaEntregaNueva;

    // Importe total del pedido después del cambio.
    @Column(
        name = "total_nuevo",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal totalNuevo;

    // INFORMACIÓN FINANCIERA

    // Diferencia entre el total nuevo y el anterior.
    // MySQL calcula automáticamente este valor.
    @Column(
        name = "diferencia_total",
        precision = 15,
        scale = 2,
        insertable = false,
        updatable = false
    )
    private BigDecimal diferenciaTotal;

    // Pagos confirmados menos devoluciones realizadas
    // antes de registrar la modificación.
    @Column(
        name = "valor_neto_recibido",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal valorNetoRecibido = BigDecimal.ZERO;

    // Saldo pendiente calculado automáticamente por MySQL.
    @Column(
        name = "saldo_pendiente",
        precision = 15,
        scale = 2,
        insertable = false,
        updatable = false
    )
    private BigDecimal saldoPendiente;

    // Excedente que debe devolverse al cliente.
    // No representa una devolución ya realizada.
    @Column(
        name = "excedente_por_devolver",
        precision = 15,
        scale = 2,
        insertable = false,
        updatable = false
    )
    private BigDecimal excedentePorDevolver;

    // JUSTIFICACIÓN

    // Motivo obligatorio de la modificación.
    @Column(name = "motivo", nullable = false, length = 500)
    private String motivo;

    // EVIDENCIA DE ACEPTACIÓN

    // Usuario identificado como responsable de la aceptación.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "id_usuario_que_acepta",
        nullable = false
    )
    private Usuario usuarioQueAcepta;

    // Momento en que se aceptaron las nuevas condiciones.
    @Column(name = "fecha_aceptacion", nullable = false)
    private LocalDateTime fechaAceptacion;

    // FECHA DE AUDITORÍA

    // Fecha de registro administrada automáticamente por MySQL.
    @Column(
        name = "fecha_modificacion",
        nullable = false,
        insertable = false,
        updatable = false
    )
    private LocalDateTime fechaModificacion;

    // CONSTRUCTOR

    // Constructor requerido por JPA para recuperar el historial.
    public HistorialModificacionPedido() {
    }

    // GETTERS Y SETTERS

    // Obtiene el identificador de la modificación.
    public Long getIdHistorialModificacion() {
        return idHistorialModificacion;
    }

    // Establece el identificador del registro histórico.
    public void setIdHistorialModificacion(
            Long idHistorialModificacion) {

        this.idHistorialModificacion =
            idHistorialModificacion;
    }

    // Obtiene el pedido modificado.
    public Pedido getPedido() {
        return pedido;
    }

    // Asocia la modificación con su pedido.
    public void setPedido(Pedido pedido) {
        this.pedido = pedido;
    }

    // Obtiene el usuario responsable de la modificación.
    public Usuario getUsuarioResponsable() {
        return usuarioResponsable;
    }

    // Registra al usuario que ejecutó la operación.
    public void setUsuarioResponsable(
            Usuario usuarioResponsable) {

        this.usuarioResponsable = usuarioResponsable;
    }

    // Obtiene el rol histórico del responsable.
    public RolResponsablePedido getRolResponsable() {
        return rolResponsable;
    }

    // Conserva el rol utilizado durante la modificación.
    public void setRolResponsable(
            RolResponsablePedido rolResponsable) {

        this.rolResponsable = rolResponsable;
    }

    // Obtiene la clasificación de la modificación.
    public TipoModificacionPedido getTipoModificacion() {
        return tipoModificacion;
    }

    // Identifica los datos afectados por la operación.
    public void setTipoModificacion(
            TipoModificacionPedido tipoModificacion) {

        this.tipoModificacion = tipoModificacion;
    }

    // Obtiene el estado histórico del pedido modificado.
    public EstadoPedidoModificable getEstadoPedido() {
        return estadoPedido;
    }

    // Obtiene las condiciones anteriores del pedido.
    public Map<String, Object> getDatosAnteriores() {
        return datosAnteriores;
    }

    // Registra la representación histórica anterior al cambio.
    public void setDatosAnteriores(
            Map<String, Object> datosAnteriores) {

        this.datosAnteriores = datosAnteriores;
    }

    // Obtiene las nuevas condiciones del pedido.
    public Map<String, Object> getDatosNuevos() {
        return datosNuevos;
    }

    // Registra la representación histórica posterior al cambio.
    public void setDatosNuevos(
            Map<String, Object> datosNuevos) {

        this.datosNuevos = datosNuevos;
    }

    // Obtiene el subtotal anterior de los productos.
    public BigDecimal getSubtotalAnterior() {
        return subtotalAnterior;
    }

    // Conserva el subtotal previo a la modificación.
    public void setSubtotalAnterior(
            BigDecimal subtotalAnterior) {

        this.subtotalAnterior = subtotalAnterior;
    }

    // Obtiene los descuentos anteriores.
    public BigDecimal getDescuentosAnteriores() {
        return descuentosAnteriores;
    }

    // Conserva los descuentos aplicados previamente.
    public void setDescuentosAnteriores(
            BigDecimal descuentosAnteriores) {

        this.descuentosAnteriores = descuentosAnteriores;
    }

    // Obtiene el costo anterior de entrega.
    public BigDecimal getTarifaEntregaAnterior() {
        return tarifaEntregaAnterior;
    }

    // Registra la tarifa de entrega previa al cambio.
    public void setTarifaEntregaAnterior(
            BigDecimal tarifaEntregaAnterior) {

        this.tarifaEntregaAnterior = tarifaEntregaAnterior;
    }

    // Obtiene el importe total anterior.
    public BigDecimal getTotalAnterior() {
        return totalAnterior;
    }

    // Conserva el total previo a la modificación.
    public void setTotalAnterior(BigDecimal totalAnterior) {
        this.totalAnterior = totalAnterior;
    }

    // Obtiene el subtotal nuevo de los productos.
    public BigDecimal getSubtotalNuevo() {
        return subtotalNuevo;
    }

    // Registra el subtotal recalculado.
    public void setSubtotalNuevo(BigDecimal subtotalNuevo) {
        this.subtotalNuevo = subtotalNuevo;
    }

    // Obtiene los descuentos posteriores al cambio.
    public BigDecimal getDescuentosNuevos() {
        return descuentosNuevos;
    }

    // Registra los descuentos recalculados.
    public void setDescuentosNuevos(
            BigDecimal descuentosNuevos) {

        this.descuentosNuevos = descuentosNuevos;
    }

    // Obtiene la nueva tarifa de entrega.
    public BigDecimal getTarifaEntregaNueva() {
        return tarifaEntregaNueva;
    }

    // Registra el costo de entrega posterior al cambio.
    public void setTarifaEntregaNueva(
            BigDecimal tarifaEntregaNueva) {

        this.tarifaEntregaNueva = tarifaEntregaNueva;
    }

    // Obtiene el nuevo importe total del pedido.
    public BigDecimal getTotalNuevo() {
        return totalNuevo;
    }

    // Registra el total comercial recalculado.
    public void setTotalNuevo(BigDecimal totalNuevo) {
        this.totalNuevo = totalNuevo;
    }

    // Obtiene la diferencia económica calculada por MySQL.
    public BigDecimal getDiferenciaTotal() {
        return diferenciaTotal;
    }

    // Obtiene el valor neto recibido antes de la modificación.
    public BigDecimal getValorNetoRecibido() {
        return valorNetoRecibido;
    }

    // Registra los pagos confirmados menos devoluciones realizadas.
    public void setValorNetoRecibido(
            BigDecimal valorNetoRecibido) {

        this.valorNetoRecibido = valorNetoRecibido;
    }

    // Obtiene el saldo pendiente calculado por MySQL.
    public BigDecimal getSaldoPendiente() {
        return saldoPendiente;
    }

    // Obtiene el excedente que debe devolverse al cliente.
    public BigDecimal getExcedentePorDevolver() {
        return excedentePorDevolver;
    }

    // Obtiene la justificación de la modificación.
    public String getMotivo() {
        return motivo;
    }

    // Establece el motivo obligatorio del cambio.
    public void setMotivo(String motivo) {
        this.motivo = motivo;
    }

    // Obtiene el usuario asociado con la aceptación.
    public Usuario getUsuarioQueAcepta() {
        return usuarioQueAcepta;
    }

    // Registra al usuario cuya aceptación fue comprobada.
    public void setUsuarioQueAcepta(
            Usuario usuarioQueAcepta) {

        this.usuarioQueAcepta = usuarioQueAcepta;
    }

    // Obtiene la fecha de aceptación de las nuevas condiciones.
    public LocalDateTime getFechaAceptacion() {
        return fechaAceptacion;
    }

    // Conserva el momento en que se produjo la aceptación.
    public void setFechaAceptacion(
            LocalDateTime fechaAceptacion) {

        this.fechaAceptacion = fechaAceptacion;
    }

    // Obtiene la fecha de modificación registrada por MySQL.
    public LocalDateTime getFechaModificacion() {
        return fechaModificacion;
    }
}