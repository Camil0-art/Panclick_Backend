package com.panclick.ventas.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

import com.panclick.usuarios.model.Usuario;

// Representa el comprobante comercial asociado con una venta
// y controla la generación, integridad y anulación de su PDF.
@Entity
@Table(name = "comprobantes_de_venta")
public class ComprobanteVenta {

    // IDENTIFICADOR

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_comprobante")
    private Long idComprobante;

    // RELACIONES

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_venta", nullable = false, unique = true)
    private Venta venta;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario_que_anula")
    private Usuario usuarioQueAnula;

    // IDENTIFICACIÓN COMERCIAL

    @Column(name = "numero_comprobante", nullable = false,
            unique = true, length = 50)
    private String numeroComprobante;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_actual", nullable = false)
    private EstadoComprobante estadoActual =
        EstadoComprobante.PENDIENTE_GENERACION;

    // INFORMACIÓN DEL ARCHIVO PDF

    // Ruta interna del archivo generado por el servidor.
    @Column(name = "ruta_archivo_pdf", length = 500)
    private String rutaArchivoPdf;

    // Huella SHA-256 utilizada para comprobar la integridad.
    @Column(name = "hash_archivo_pdf", length = 64,
            columnDefinition = "CHAR(64)")
    private String hashArchivoPdf;

    // CONTROL DE GENERACIÓN

    @Column(name = "cantidad_intentos", nullable = false)
    private Integer cantidadIntentos = 0;

    @Column(name = "fecha_ultimo_intento")
    private LocalDateTime fechaUltimoIntento;

    @Column(name = "ultimo_error_generacion", length = 500)
    private String ultimoErrorGeneracion;

    @Column(name = "fecha_generacion")
    private LocalDateTime fechaGeneracion;

    // INFORMACIÓN DE ANULACIÓN

    @Column(name = "fecha_anulacion")
    private LocalDateTime fechaAnulacion;

    @Column(name = "motivo_anulacion", length = 500)
    private String motivoAnulacion;

    // FECHAS DE AUDITORÍA

    @Column(name = "fecha_de_creacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaDeCreacion;

    @Column(name = "fecha_ultima_actualizacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaUltimaActualizacion;

    // CONSTRUCTOR

    // Constructor requerido por JPA.
    public ComprobanteVenta() {
    }

    // GETTERS Y SETTERS

    // Obtiene el identificador del comprobante.
    public Long getIdComprobante() {
        return idComprobante;
    }

    // Establece el identificador del comprobante.
    public void setIdComprobante(Long idComprobante) {
        this.idComprobante = idComprobante;
    }

    // Obtiene la venta asociada.
    public Venta getVenta() {
        return venta;
    }

    // Vincula el comprobante con su venta.
    public void setVenta(Venta venta) {
        this.venta = venta;
    }

    // Obtiene al responsable de la anulación.
    public Usuario getUsuarioQueAnula() {
        return usuarioQueAnula;
    }

    // Registra al usuario que autorizó la anulación.
    public void setUsuarioQueAnula(Usuario usuarioQueAnula) {
        this.usuarioQueAnula = usuarioQueAnula;
    }

    // Obtiene el número comercial del comprobante.
    public String getNumeroComprobante() {
        return numeroComprobante;
    }

    // Asigna el número único generado por el servidor.
    public void setNumeroComprobante(String numeroComprobante) {
        this.numeroComprobante = numeroComprobante;
    }

    // Obtiene el estado actual del comprobante.
    public EstadoComprobante getEstadoActual() {
        return estadoActual;
    }

    // Actualiza el estado después de validar la operación.
    public void setEstadoActual(EstadoComprobante estadoActual) {
        this.estadoActual = estadoActual;
    }

    // Obtiene la ubicación interna del PDF.
    public String getRutaArchivoPdf() {
        return rutaArchivoPdf;
    }

    // Registra la ruta controlada por el servidor.
    public void setRutaArchivoPdf(String rutaArchivoPdf) {
        this.rutaArchivoPdf = rutaArchivoPdf;
    }

    // Obtiene la huella de integridad del PDF.
    public String getHashArchivoPdf() {
        return hashArchivoPdf;
    }

    // Conserva la huella SHA-256 calculada.
    public void setHashArchivoPdf(String hashArchivoPdf) {
        this.hashArchivoPdf = hashArchivoPdf;
    }

    // Obtiene la cantidad de intentos de generación.
    public Integer getCantidadIntentos() {
        return cantidadIntentos;
    }

    // Actualiza el contador de intentos realizados.
    public void setCantidadIntentos(Integer cantidadIntentos) {
        this.cantidadIntentos = cantidadIntentos;
    }

    // Obtiene la fecha del último intento.
    public LocalDateTime getFechaUltimoIntento() {
        return fechaUltimoIntento;
    }

    // Registra el momento del intento de generación.
    public void setFechaUltimoIntento(LocalDateTime fechaUltimoIntento) {
        this.fechaUltimoIntento = fechaUltimoIntento;
    }

    // Obtiene la descripción controlada del último error.
    public String getUltimoErrorGeneracion() {
        return ultimoErrorGeneracion;
    }

    // Registra el error sin exponer credenciales ni datos sensibles.
    public void setUltimoErrorGeneracion(String ultimoErrorGeneracion) {
        this.ultimoErrorGeneracion = ultimoErrorGeneracion;
    }

    // Obtiene la fecha de generación exitosa.
    public LocalDateTime getFechaGeneracion() {
        return fechaGeneracion;
    }

    // Registra el momento en que se generó el PDF.
    public void setFechaGeneracion(LocalDateTime fechaGeneracion) {
        this.fechaGeneracion = fechaGeneracion;
    }

    // Obtiene la fecha de anulación.
    public LocalDateTime getFechaAnulacion() {
        return fechaAnulacion;
    }

    // Registra el momento de la invalidación.
    public void setFechaAnulacion(LocalDateTime fechaAnulacion) {
        this.fechaAnulacion = fechaAnulacion;
    }

    // Obtiene la justificación de la anulación.
    public String getMotivoAnulacion() {
        return motivoAnulacion;
    }

    // Conserva el motivo de la invalidación del comprobante.
    public void setMotivoAnulacion(String motivoAnulacion) {
        this.motivoAnulacion = motivoAnulacion;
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