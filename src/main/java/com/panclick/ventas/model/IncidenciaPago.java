package com.panclick.ventas.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.panclick.pedidos.model.Pedido;
import com.panclick.usuarios.model.Usuario;

// Representa los problemas financieros identificados
// durante la gestión de pedidos y ventas.
@Entity
@Table(name = "incidencias_de_pago")
public class IncidenciaPago {

    // IDENTIFICADOR

    // Identificador único de la incidencia.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_incidencia_pago")
    private Long idIncidenciaPago;

    // RELACIONES COMERCIALES

    // Pedido relacionado con la incidencia.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_pedido")
    private Pedido pedido;

    // Venta relacionada con la incidencia.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_venta")
    private Venta venta;

    // Pago relacionado con el problema identificado.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_pago_relacionado")
    private Pago pagoRelacionado;

    // USUARIOS RESPONSABLES

    // Usuario que registra la incidencia.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "id_usuario_que_registra",
        nullable = false
    )
    private Usuario usuarioQueRegistra;

    // Usuario encargado de revisar el problema.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario_que_revisa")
    private Usuario usuarioQueRevisa;

    // Usuario responsable de resolver la incidencia.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario_que_resuelve")
    private Usuario usuarioQueResuelve;

    // CLASIFICACIÓN Y ESTADO

    // Identifica el tipo de problema financiero.
    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_incidencia", nullable = false)
    private TipoIncidenciaPago tipoIncidencia;

    // Etapa actual del proceso de gestión.
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_actual", nullable = false)
    private EstadoIncidenciaPago estadoActual =
        EstadoIncidenciaPago.ABIERTA;

    // INFORMACIÓN ECONÓMICA INICIAL

    // Importe total de la operación comercial afectada.
    @Column(
        name = "total_operacion",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal totalOperacion;

    // Dinero neto recibido al identificar la incidencia.
    @Column(
        name = "valor_neto_recibido",
        nullable = false,
        precision = 15,
        scale = 2
    )
    private BigDecimal valorNetoRecibido;

    // Diferencia económica calculada automáticamente por MySQL.
    @Column(
        name = "valor_faltante",
        precision = 15,
        scale = 2,
        insertable = false,
        updatable = false
    )
    private BigDecimal valorFaltante;

    // DESCRIPCIÓN DEL PROBLEMA

    // Motivo principal de la incidencia.
    @Column(name = "motivo", nullable = false, length = 500)
    private String motivo;

    // Descripción detallada del problema identificado.
    @Column(
        name = "descripcion_incidencia",
        nullable = false,
        length = 2000
    )
    private String descripcionIncidencia;

    // Observaciones obtenidas durante la investigación.
    @Column(name = "observaciones_revision", length = 2000)
    private String observacionesRevision;

    // Descripción de la solución aplicada.
    @Column(name = "descripcion_resolucion", length = 2000)
    private String descripcionResolucion;

    // INFORMACIÓN ECONÓMICA FINAL

    // Dinero neto recibido al resolver la incidencia.
    @Column(
        name = "valor_neto_al_resolver",
        precision = 15,
        scale = 2
    )
    private BigDecimal valorNetoAlResolver;

    // Faltante restante calculado automáticamente por MySQL.
    @Column(
        name = "valor_faltante_al_resolver",
        precision = 15,
        scale = 2,
        insertable = false,
        updatable = false
    )
    private BigDecimal valorFaltanteAlResolver;

    // FECHAS DE AUDITORÍA

    // Fecha de registro administrada por MySQL.
    @Column(
        name = "fecha_registro",
        nullable = false,
        insertable = false,
        updatable = false
    )
    private LocalDateTime fechaRegistro;

    // Momento en que comenzó la revisión.
    @Column(name = "fecha_inicio_revision")
    private LocalDateTime fechaInicioRevision;

    // Momento en que finalizó la resolución.
    @Column(name = "fecha_resolucion")
    private LocalDateTime fechaResolucion;

    // Fecha de última actualización administrada por MySQL.
    @Column(
        name = "fecha_ultima_actualizacion",
        nullable = false,
        insertable = false,
        updatable = false
    )
    private LocalDateTime fechaUltimaActualizacion;

    // CONTROL DE INCIDENCIAS ACTIVAS

    // Identificador generado por MySQL mientras el pedido
    // tenga una incidencia abierta o en revisión.
    @Column(
        name = "pedido_con_incidencia_activa",
        insertable = false,
        updatable = false
    )
    private Long pedidoConIncidenciaActiva;

    // Identificador generado por MySQL mientras la venta
    // tenga una incidencia abierta o en revisión.
    @Column(
        name = "venta_con_incidencia_activa",
        insertable = false,
        updatable = false
    )
    private Long ventaConIncidenciaActiva;

    // CONSTRUCTOR

    // Constructor requerido por JPA para recuperar incidencias.
    public IncidenciaPago() {
    }

    // GETTERS Y SETTERS

    // Obtiene el identificador de la incidencia.
    public Long getIdIncidenciaPago() {
        return idIncidenciaPago;
    }

    // Establece el identificador de la incidencia.
    public void setIdIncidenciaPago(Long idIncidenciaPago) {
        this.idIncidenciaPago = idIncidenciaPago;
    }

    // Obtiene el pedido relacionado.
    public Pedido getPedido() {
        return pedido;
    }

    // Asocia la incidencia con el pedido afectado.
    public void setPedido(Pedido pedido) {
        this.pedido = pedido;
    }

    // Obtiene la venta relacionada.
    public Venta getVenta() {
        return venta;
    }

    // Asocia la incidencia con la venta afectada.
    public void setVenta(Venta venta) {
        this.venta = venta;
    }

    // Obtiene el pago relacionado con el problema.
    public Pago getPagoRelacionado() {
        return pagoRelacionado;
    }

    // Identifica el pago asociado con la incidencia.
    public void setPagoRelacionado(Pago pagoRelacionado) {
        this.pagoRelacionado = pagoRelacionado;
    }

    // Obtiene el usuario que registró la incidencia.
    public Usuario getUsuarioQueRegistra() {
        return usuarioQueRegistra;
    }

    // Registra al responsable de identificar el problema.
    public void setUsuarioQueRegistra(
            Usuario usuarioQueRegistra) {

        this.usuarioQueRegistra = usuarioQueRegistra;
    }

    // Obtiene el responsable de la revisión.
    public Usuario getUsuarioQueRevisa() {
        return usuarioQueRevisa;
    }

    // Asigna al usuario encargado de investigar la incidencia.
    public void setUsuarioQueRevisa(
            Usuario usuarioQueRevisa) {

        this.usuarioQueRevisa = usuarioQueRevisa;
    }

    // Obtiene el responsable de resolver la incidencia.
    public Usuario getUsuarioQueResuelve() {
        return usuarioQueResuelve;
    }

    // Registra al usuario que ejecutó la resolución.
    public void setUsuarioQueResuelve(
            Usuario usuarioQueResuelve) {

        this.usuarioQueResuelve = usuarioQueResuelve;
    }

    // Obtiene la clasificación del problema.
    public TipoIncidenciaPago getTipoIncidencia() {
        return tipoIncidencia;
    }

    // Establece el tipo de incidencia identificada.
    public void setTipoIncidencia(
            TipoIncidenciaPago tipoIncidencia) {

        this.tipoIncidencia = tipoIncidencia;
    }

    // Obtiene el estado actual de la incidencia.
    public EstadoIncidenciaPago getEstadoActual() {
        return estadoActual;
    }

    // Actualiza el estado después de validar la transición.
    public void setEstadoActual(
            EstadoIncidenciaPago estadoActual) {

        this.estadoActual = estadoActual;
    }

    // Obtiene el importe de la operación afectada.
    public BigDecimal getTotalOperacion() {
        return totalOperacion;
    }

    // Conserva el importe al identificar el problema.
    public void setTotalOperacion(
            BigDecimal totalOperacion) {

        this.totalOperacion = totalOperacion;
    }

    // Obtiene el dinero neto recibido inicialmente.
    public BigDecimal getValorNetoRecibido() {
        return valorNetoRecibido;
    }

    // Registra el importe neto al identificar la incidencia.
    public void setValorNetoRecibido(
            BigDecimal valorNetoRecibido) {

        this.valorNetoRecibido = valorNetoRecibido;
    }

    // Obtiene la diferencia económica calculada por MySQL.
    public BigDecimal getValorFaltante() {
        return valorFaltante;
    }

    // Obtiene el motivo principal de la incidencia.
    public String getMotivo() {
        return motivo;
    }

    // Registra la justificación del problema.
    public void setMotivo(String motivo) {
        this.motivo = motivo;
    }

    // Obtiene la descripción detallada de la incidencia.
    public String getDescripcionIncidencia() {
        return descripcionIncidencia;
    }

    // Registra la información del problema identificado.
    public void setDescripcionIncidencia(
            String descripcionIncidencia) {

        this.descripcionIncidencia =
            descripcionIncidencia;
    }

    // Obtiene las observaciones de la revisión.
    public String getObservacionesRevision() {
        return observacionesRevision;
    }

    // Conserva los resultados de la investigación.
    public void setObservacionesRevision(
            String observacionesRevision) {

        this.observacionesRevision =
            observacionesRevision;
    }

    // Obtiene la descripción de la solución aplicada.
    public String getDescripcionResolucion() {
        return descripcionResolucion;
    }

    // Registra la solución implementada.
    public void setDescripcionResolucion(
            String descripcionResolucion) {

        this.descripcionResolucion =
            descripcionResolucion;
    }

    // Obtiene el dinero neto recibido al resolver la incidencia.
    public BigDecimal getValorNetoAlResolver() {
        return valorNetoAlResolver;
    }

    // Conserva el importe neto al finalizar la resolución.
    public void setValorNetoAlResolver(
            BigDecimal valorNetoAlResolver) {

        this.valorNetoAlResolver = valorNetoAlResolver;
    }

    // Obtiene el faltante restante calculado por MySQL.
    public BigDecimal getValorFaltanteAlResolver() {
        return valorFaltanteAlResolver;
    }

    // Obtiene la fecha de registro de la incidencia.
    public LocalDateTime getFechaRegistro() {
        return fechaRegistro;
    }

    // Obtiene la fecha de inicio de la revisión.
    public LocalDateTime getFechaInicioRevision() {
        return fechaInicioRevision;
    }

    // Registra el momento en que comenzó la investigación.
    public void setFechaInicioRevision(
            LocalDateTime fechaInicioRevision) {

        this.fechaInicioRevision = fechaInicioRevision;
    }

    // Obtiene la fecha de resolución.
    public LocalDateTime getFechaResolucion() {
        return fechaResolucion;
    }

    // Registra el momento en que finalizó la resolución.
    public void setFechaResolucion(
            LocalDateTime fechaResolucion) {

        this.fechaResolucion = fechaResolucion;
    }

    // Obtiene la última actualización registrada por MySQL.
    public LocalDateTime getFechaUltimaActualizacion() {
        return fechaUltimaActualizacion;
    }

    // Obtiene el identificador generado para un pedido afectado.
    public Long getPedidoConIncidenciaActiva() {
        return pedidoConIncidenciaActiva;
    }

    // Obtiene el identificador generado para una venta afectada.
    public Long getVentaConIncidenciaActiva() {
        return ventaConIncidenciaActiva;
    }
}