package com.panclick.ventas.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.panclick.usuarios.model.Usuario;
import com.panclick.pedidos.model.Pedido;

// Representa la tabla pagos.
@Entity
@Table(name = "pagos")
public class Pago {

    // Clave primaria generada automáticamente por MySQL.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_pago")
    private Long idPago;

    // El pago pertenece a un pedido o a una venta presencial.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_pedido")
    private Pedido pedido;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_venta")
    private Venta venta;

    // Método utilizado para realizar el pago.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_metodo_pago", nullable = false)
    private MetodoPago metodoPago;

    // Pago anterior que fue sustituido por el actual.
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_pago_anterior", unique = true)
    private Pago pagoAnterior;

    // Usuarios responsables del registro y confirmación del pago.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario_que_registra", nullable = false)
    private Usuario usuarioQueRegistra;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario_que_confirma")
    private Usuario usuarioQueConfirma;

    // Conserva los datos originales del método utilizado.
    @Column(name = "nombre_metodo_pago", nullable = false, length = 80)
    private String nombreMetodoPago;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_metodo_pago", nullable = false)
    private TipoMetodoPago tipoMetodoPago;

    // Estado del pago: pendiente de confirmación, confirmado o anulado.
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_actual", nullable = false)
    private EstadoRegistroPago estadoActual =
            EstadoRegistroPago.PENDIENTE_CONFIRMACION;

    // Valores monetarios almacenados con precisión decimal.
    @Column(name = "valor_pago", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal valorPago;

    @Column(name = "valor_efectivo_entregado", precision = 15, scale = 2)
    private BigDecimal valorEfectivoEntregado;

    @Column(name = "valor_cambio_entregado", precision = 15, scale = 2)
    private BigDecimal valorCambioEntregado;

    // Referencia y evidencia del pago electrónico.
    @Column(name = "referencia_transaccion", length = 150)
    private String referenciaTransaccion;

    @Column(name = "motivo_sin_referencia", length = 500)
    private String motivoSinReferencia;

    @Column(name = "evidencia_externa", length = 500)
    private String evidenciaExterna;

    // Usuario que autoriza un pago sin referencia de transacción.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario_autoriza_sin_referencia")
    private Usuario usuarioAutorizaSinReferencia;

    // Columna generada por MySQL para evitar referencias confirmadas duplicadas.
    @Column(name = "referencia_confirmada", length = 150,
            insertable = false, updatable = false)
    private String referenciaConfirmada;

    // Fechas de recepción, registro y confirmación del pago.
    @Column(name = "fecha_recepcion_pago")
    private LocalDateTime fechaRecepcionPago;

    @Column(name = "fecha_registro", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaRegistro;

    @Column(name = "fecha_confirmacion")
    private LocalDateTime fechaConfirmacion;

    // Usuario, fecha y motivo asociados a la anulación.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario_que_anula")
    private Usuario usuarioQueAnula;

    @Column(name = "fecha_anulacion")
    private LocalDateTime fechaAnulacion;

    @Column(name = "motivo_anulacion", length = 500)
    private String motivoAnulacion;

    // Información adicional relacionada con el pago.
    @Column(name = "observaciones", length = 1000)
    private String observaciones;

    // Fecha de actualización administrada automáticamente por MySQL.
    @Column(name = "fecha_ultima_actualizacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaUltimaActualizacion;

    // Constructor vacío requerido por JPA.
    public Pago() {
    }

    // Getters y Setters para consultar y modificar los atributos.

    public Long getIdPago() {
        return idPago;
    }

    public void setIdPago(Long idPago) {
        this.idPago = idPago;
    }

    public Pedido getPedido() {
        return pedido;
    }

    public void setPedido(Pedido pedido) {
        this.pedido = pedido;
    }

    public Venta getVenta() {
        return venta;
    }

    public void setVenta(Venta venta) {
        this.venta = venta;
    }

    public MetodoPago getMetodoPago() {
        return metodoPago;
    }

    public void setMetodoPago(MetodoPago metodoPago) {
        this.metodoPago = metodoPago;
    }

    public Pago getPagoAnterior() {
        return pagoAnterior;
    }

    public void setPagoAnterior(Pago pagoAnterior) {
        this.pagoAnterior = pagoAnterior;
    }

    public Usuario getUsuarioQueRegistra() {
        return usuarioQueRegistra;
    }

    public void setUsuarioQueRegistra(Usuario usuarioQueRegistra) {
        this.usuarioQueRegistra = usuarioQueRegistra;
    }

    public Usuario getUsuarioQueConfirma() {
        return usuarioQueConfirma;
    }

    public void setUsuarioQueConfirma(Usuario usuarioQueConfirma) {
        this.usuarioQueConfirma = usuarioQueConfirma;
    }

    public String getNombreMetodoPago() {
        return nombreMetodoPago;
    }

    public void setNombreMetodoPago(String nombreMetodoPago) {
        this.nombreMetodoPago = nombreMetodoPago;
    }

    public TipoMetodoPago getTipoMetodoPago() {
        return tipoMetodoPago;
    }

    public void setTipoMetodoPago(TipoMetodoPago tipoMetodoPago) {
        this.tipoMetodoPago = tipoMetodoPago;
    }

    public EstadoRegistroPago getEstadoActual() {
        return estadoActual;
    }

    public void setEstadoActual(EstadoRegistroPago estadoActual) {
        this.estadoActual = estadoActual;
    }

    public BigDecimal getValorPago() {
        return valorPago;
    }

    public void setValorPago(BigDecimal valorPago) {
        this.valorPago = valorPago;
    }

    public BigDecimal getValorEfectivoEntregado() {
        return valorEfectivoEntregado;
    }

    public void setValorEfectivoEntregado(BigDecimal valorEfectivoEntregado) {
        this.valorEfectivoEntregado = valorEfectivoEntregado;
    }

    public BigDecimal getValorCambioEntregado() {
        return valorCambioEntregado;
    }

    public void setValorCambioEntregado(BigDecimal valorCambioEntregado) {
        this.valorCambioEntregado = valorCambioEntregado;
    }

    public String getReferenciaTransaccion() {
        return referenciaTransaccion;
    }

    public void setReferenciaTransaccion(String referenciaTransaccion) {
        this.referenciaTransaccion = referenciaTransaccion;
    }

    public String getMotivoSinReferencia() {
        return motivoSinReferencia;
    }

    public void setMotivoSinReferencia(String motivoSinReferencia) {
        this.motivoSinReferencia = motivoSinReferencia;
    }

    public String getEvidenciaExterna() {
        return evidenciaExterna;
    }

    public void setEvidenciaExterna(String evidenciaExterna) {
        this.evidenciaExterna = evidenciaExterna;
    }

    public Usuario getUsuarioAutorizaSinReferencia() {
        return usuarioAutorizaSinReferencia;
    }

    public void setUsuarioAutorizaSinReferencia(
            Usuario usuarioAutorizaSinReferencia) {
        this.usuarioAutorizaSinReferencia = usuarioAutorizaSinReferencia;
    }

    // Referencia generada por MySQL, únicamente de consulta.
    public String getReferenciaConfirmada() {
        return referenciaConfirmada;
    }

    public LocalDateTime getFechaRecepcionPago() {
        return fechaRecepcionPago;
    }

    public void setFechaRecepcionPago(LocalDateTime fechaRecepcionPago) {
        this.fechaRecepcionPago = fechaRecepcionPago;
    }

    public LocalDateTime getFechaRegistro() {
        return fechaRegistro;
    }

    public LocalDateTime getFechaConfirmacion() {
        return fechaConfirmacion;
    }

    public void setFechaConfirmacion(LocalDateTime fechaConfirmacion) {
        this.fechaConfirmacion = fechaConfirmacion;
    }

    public Usuario getUsuarioQueAnula() {
        return usuarioQueAnula;
    }

    public void setUsuarioQueAnula(Usuario usuarioQueAnula) {
        this.usuarioQueAnula = usuarioQueAnula;
    }

    public LocalDateTime getFechaAnulacion() {
        return fechaAnulacion;
    }

    public void setFechaAnulacion(LocalDateTime fechaAnulacion) {
        this.fechaAnulacion = fechaAnulacion;
    }

    public String getMotivoAnulacion() {
        return motivoAnulacion;
    }

    public void setMotivoAnulacion(String motivoAnulacion) {
        this.motivoAnulacion = motivoAnulacion;
    }

    public String getObservaciones() {
        return observaciones;
    }

    public void setObservaciones(String observaciones) {
        this.observaciones = observaciones;
    }

    public LocalDateTime getFechaUltimaActualizacion() {
        return fechaUltimaActualizacion;
    }
}