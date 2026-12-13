package com.panclick.ventas.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.panclick.pedidos.model.Pedido;
import com.panclick.usuarios.model.Usuario;

// Representa una obligación económica de devolución
// originada por un pedido o una venta.
@Entity
@Table(name = "devoluciones")
public class Devolucion {

    // IDENTIFICADOR

    // Identificador único generado por MySQL.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_devolucion")
    private Long idDevolucion;

    // RELACIONES COMERCIALES

    // Pedido que origina la devolución, cuando corresponde.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_pedido")
    private Pedido pedido;

    // Venta que origina la devolución, cuando corresponde.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_venta")
    private Venta venta;

    // Pago original relacionado con el dinero que se devuelve.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_pago_original")
    private Pago pagoOriginal;

    // Método utilizado para realizar la devolución.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_metodo_pago")
    private MetodoPago metodoPago;

    // USUARIOS RESPONSABLES

    // Usuario que registra la obligación de devolución.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "id_usuario_que_registra",
        nullable = false
    )
    private Usuario usuarioQueRegistra;

    // Usuario que confirma la devolución realizada.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario_que_realiza")
    private Usuario usuarioQueRealiza;

    // Usuario responsable de una anulación autorizada.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario_que_anula")
    private Usuario usuarioQueAnula;

    // ESTADO Y ORIGEN

    // Estado actual de la obligación económica.
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_actual", nullable = false)
    private EstadoDevolucion estadoActual =
        EstadoDevolucion.PENDIENTE;

    // Operación que genera la devolución.
    @Enumerated(EnumType.STRING)
    @Column(name = "origen_devolucion", nullable = false)
    private OrigenDevolucion origenDevolucion;

    // INFORMACIÓN ECONÓMICA

    // Importe que debe devolverse al cliente.
    @Column(
        name = "valor_devolucion",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal valorDevolucion;

    // Justificación de la obligación de devolución.
    @Column(name = "motivo", nullable = false, length = 500)
    private String motivo;

    // INFORMACIÓN HISTÓRICA DEL MÉTODO

    // Nombre del método utilizado durante la devolución.
    @Column(name = "nombre_metodo_pago", length = 80)
    private String nombreMetodoPago;

    // Clasificación histórica del método utilizado.
    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_metodo_pago")
    private TipoMetodoPago tipoMetodoPago;

    // Referencia de la transacción electrónica.
    @Column(name = "referencia_transaccion", length = 150)
    private String referenciaTransaccion;

    // MÉTODO ALTERNATIVO

    // Justificación para utilizar un método diferente al original.
    @Column(name = "motivo_metodo_alternativo", length = 500)
    private String motivoMetodoAlternativo;

    // Fecha de aceptación del método alternativo.
    @Column(name = "fecha_aceptacion_metodo_alternativo")
    private LocalDateTime fechaAceptacionMetodoAlternativo;

    // EVIDENCIA

    // Referencia a la evidencia que respalda la devolución.
    @Column(name = "evidencia_devolucion", length = 500)
    private String evidenciaDevolucion;

    // Referencia generada por MySQL para controlar duplicados.
    @Column(
        name = "referencia_realizada",
        length = 150,
        insertable = false,
        updatable = false
    )
    private String referenciaRealizada;

    // FECHAS DE AUDITORÍA

    // Fecha de registro administrada por MySQL.
    @Column(
        name = "fecha_registro",
        nullable = false,
        insertable = false,
        updatable = false
    )
    private LocalDateTime fechaRegistro;

    // Momento en que se realizó efectivamente la devolución.
    @Column(name = "fecha_realizacion")
    private LocalDateTime fechaRealizacion;

    // Momento en que se anuló el registro.
    @Column(name = "fecha_anulacion")
    private LocalDateTime fechaAnulacion;

    // Justificación de la anulación.
    @Column(name = "motivo_anulacion", length = 500)
    private String motivoAnulacion;

    // Fecha de última actualización administrada por MySQL.
    @Column(
        name = "fecha_ultima_actualizacion",
        nullable = false,
        insertable = false,
        updatable = false
    )
    private LocalDateTime fechaUltimaActualizacion;

    // CONSTRUCTOR

    // Constructor requerido por JPA para recuperar devoluciones.
    public Devolucion() {
    }

    // GETTERS Y SETTERS

    // Obtiene el identificador de la devolución.
    public Long getIdDevolucion() {
        return idDevolucion;
    }

    // Establece el identificador de la devolución.
    public void setIdDevolucion(Long idDevolucion) {
        this.idDevolucion = idDevolucion;
    }

    // Obtiene el pedido relacionado.
    public Pedido getPedido() {
        return pedido;
    }

    // Asocia la devolución con su pedido de origen.
    public void setPedido(Pedido pedido) {
        this.pedido = pedido;
    }

    // Obtiene la venta relacionada.
    public Venta getVenta() {
        return venta;
    }

    // Asocia la devolución con su venta de origen.
    public void setVenta(Venta venta) {
        this.venta = venta;
    }

    // Obtiene el pago original.
    public Pago getPagoOriginal() {
        return pagoOriginal;
    }

    // Identifica el pago relacionado con la devolución.
    public void setPagoOriginal(Pago pagoOriginal) {
        this.pagoOriginal = pagoOriginal;
    }

    // Obtiene el método utilizado para devolver el dinero.
    public MetodoPago getMetodoPago() {
        return metodoPago;
    }

    // Asigna el método autorizado para realizar la devolución.
    public void setMetodoPago(MetodoPago metodoPago) {
        this.metodoPago = metodoPago;
    }

    // Obtiene el usuario que registró la devolución.
    public Usuario getUsuarioQueRegistra() {
        return usuarioQueRegistra;
    }

    // Registra al responsable de crear la obligación económica.
    public void setUsuarioQueRegistra(
            Usuario usuarioQueRegistra) {

        this.usuarioQueRegistra = usuarioQueRegistra;
    }

    // Obtiene el usuario que realizó la devolución.
    public Usuario getUsuarioQueRealiza() {
        return usuarioQueRealiza;
    }

    // Identifica al responsable de confirmar el dinero devuelto.
    public void setUsuarioQueRealiza(
            Usuario usuarioQueRealiza) {

        this.usuarioQueRealiza = usuarioQueRealiza;
    }

    // Obtiene el responsable de la anulación.
    public Usuario getUsuarioQueAnula() {
        return usuarioQueAnula;
    }

    // Registra al usuario autorizado para anular la devolución.
    public void setUsuarioQueAnula(
            Usuario usuarioQueAnula) {

        this.usuarioQueAnula = usuarioQueAnula;
    }

    // Obtiene el estado actual de la devolución.
    public EstadoDevolucion getEstadoActual() {
        return estadoActual;
    }

    // Actualiza el estado después de validar la transición.
    public void setEstadoActual(
            EstadoDevolucion estadoActual) {

        this.estadoActual = estadoActual;
    }

    // Obtiene el origen comercial de la devolución.
    public OrigenDevolucion getOrigenDevolucion() {
        return origenDevolucion;
    }

    // Clasifica la operación que origina la devolución.
    public void setOrigenDevolucion(
            OrigenDevolucion origenDevolucion) {

        this.origenDevolucion = origenDevolucion;
    }

    // Obtiene el importe de la devolución.
    public BigDecimal getValorDevolucion() {
        return valorDevolucion;
    }

    // Establece el valor calculado por el servicio financiero.
    public void setValorDevolucion(
            BigDecimal valorDevolucion) {

        this.valorDevolucion = valorDevolucion;
    }

    // Obtiene la justificación de la devolución.
    public String getMotivo() {
        return motivo;
    }

    // Registra el motivo de la obligación económica.
    public void setMotivo(String motivo) {
        this.motivo = motivo;
    }

    // Obtiene el nombre histórico del método.
    public String getNombreMetodoPago() {
        return nombreMetodoPago;
    }

    // Conserva el nombre utilizado durante la devolución.
    public void setNombreMetodoPago(
            String nombreMetodoPago) {

        this.nombreMetodoPago = nombreMetodoPago;
    }

    // Obtiene el tipo histórico del método.
    public TipoMetodoPago getTipoMetodoPago() {
        return tipoMetodoPago;
    }

    // Conserva la clasificación del método utilizado.
    public void setTipoMetodoPago(
            TipoMetodoPago tipoMetodoPago) {

        this.tipoMetodoPago = tipoMetodoPago;
    }

    // Obtiene la referencia de la transacción electrónica.
    public String getReferenciaTransaccion() {
        return referenciaTransaccion;
    }

    // Registra la referencia de la devolución electrónica.
    public void setReferenciaTransaccion(
            String referenciaTransaccion) {

        this.referenciaTransaccion = referenciaTransaccion;
    }

    // Obtiene la justificación del método alternativo.
    public String getMotivoMetodoAlternativo() {
        return motivoMetodoAlternativo;
    }

    // Justifica el uso de un método diferente al original.
    public void setMotivoMetodoAlternativo(
            String motivoMetodoAlternativo) {

        this.motivoMetodoAlternativo =
            motivoMetodoAlternativo;
    }

    // Obtiene la fecha de aceptación del método alternativo.
    public LocalDateTime
            getFechaAceptacionMetodoAlternativo() {

        return fechaAceptacionMetodoAlternativo;
    }

    // Conserva la fecha en que se aceptó el método alternativo.
    public void setFechaAceptacionMetodoAlternativo(
            LocalDateTime fechaAceptacionMetodoAlternativo) {

        this.fechaAceptacionMetodoAlternativo =
            fechaAceptacionMetodoAlternativo;
    }

    // Obtiene la referencia de la evidencia registrada.
    public String getEvidenciaDevolucion() {
        return evidenciaDevolucion;
    }

    // Asocia la evidencia que respalda el dinero devuelto.
    public void setEvidenciaDevolucion(
            String evidenciaDevolucion) {

        this.evidenciaDevolucion = evidenciaDevolucion;
    }

    // Obtiene la referencia generada automáticamente por MySQL.
    public String getReferenciaRealizada() {
        return referenciaRealizada;
    }

    // Obtiene la fecha de registro de la devolución.
    public LocalDateTime getFechaRegistro() {
        return fechaRegistro;
    }

    // Obtiene la fecha efectiva de realización.
    public LocalDateTime getFechaRealizacion() {
        return fechaRealizacion;
    }

    // Registra el momento en que se devolvió el dinero.
    public void setFechaRealizacion(
            LocalDateTime fechaRealizacion) {

        this.fechaRealizacion = fechaRealizacion;
    }

    // Obtiene la fecha de anulación.
    public LocalDateTime getFechaAnulacion() {
        return fechaAnulacion;
    }

    // Registra el momento de la anulación autorizada.
    public void setFechaAnulacion(
            LocalDateTime fechaAnulacion) {

        this.fechaAnulacion = fechaAnulacion;
    }

    // Obtiene el motivo de la anulación.
    public String getMotivoAnulacion() {
        return motivoAnulacion;
    }

    // Conserva la justificación de la anulación.
    public void setMotivoAnulacion(
            String motivoAnulacion) {

        this.motivoAnulacion = motivoAnulacion;
    }

    // Obtiene la última actualización registrada por MySQL.
    public LocalDateTime getFechaUltimaActualizacion() {
        return fechaUltimaActualizacion;
    }
}