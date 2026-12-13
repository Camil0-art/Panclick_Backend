package com.panclick.ventas.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

import com.panclick.usuarios.model.Usuario;

// Representa la tabla metodos_de_pago.
@Entity
@Table(name = "metodos_de_pago")
public class MetodoPago {

    // Clave primaria generada automáticamente por MySQL.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_metodo_pago")
    private Long idMetodoPago;

    // Usuario responsable de administrar el método de pago.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario_responsable", nullable = false)
    private Usuario usuarioResponsable;

    // Nombre único y descripción del método de pago.
    @Column(name = "nombre", nullable = false, unique = true, length = 80)
    private String nombre;

    @Column(name = "descripcion", length = 500)
    private String descripcion;

    // Clasifica el método como EFECTIVO o ELECTRONICO.
    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_metodo", nullable = false)
    private TipoMetodoPago tipoMetodo;

    // Información del receptor e instrucciones para realizar el pago.
    @Column(name = "nombre_titular", length = 150)
    private String nombreTitular;

    @Column(name = "identificador_receptor", length = 150)
    private String identificadorReceptor;

    @Column(name = "instrucciones_pago", length = 1000)
    private String instruccionesPago;

    // Disponibilidad del método según la modalidad de compra.
    @Column(name = "disponible_presencial", nullable = false)
    private Boolean disponiblePresencial = true;

    @Column(name = "disponible_recogida", nullable = false)
    private Boolean disponibleRecogida = true;

    @Column(name = "disponible_domicilio", nullable = false)
    private Boolean disponibleDomicilio = true;

    // Permite habilitar o deshabilitar el método de pago.
    @Column(name = "esta_activo", nullable = false)
    private Boolean estaActivo = true;

    // Fechas de auditoría administradas automáticamente por MySQL.
    @Column(name = "fecha_de_creacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaDeCreacion;

    @Column(name = "fecha_ultima_actualizacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaUltimaActualizacion;

    // Constructor vacío requerido por JPA.
    public MetodoPago() {
    }

    // Getters y Setters para consultar y modificar los atributos.

    public Long getIdMetodoPago() {
        return idMetodoPago;
    }

    public void setIdMetodoPago(Long idMetodoPago) {
        this.idMetodoPago = idMetodoPago;
    }

    public Usuario getUsuarioResponsable() {
        return usuarioResponsable;
    }

    public void setUsuarioResponsable(Usuario usuarioResponsable) {
        this.usuarioResponsable = usuarioResponsable;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public String getDescripcion() {
        return descripcion;
    }

    public void setDescripcion(String descripcion) {
        this.descripcion = descripcion;
    }

    public TipoMetodoPago getTipoMetodo() {
        return tipoMetodo;
    }

    public void setTipoMetodo(TipoMetodoPago tipoMetodo) {
        this.tipoMetodo = tipoMetodo;
    }

    public String getNombreTitular() {
        return nombreTitular;
    }

    public void setNombreTitular(String nombreTitular) {
        this.nombreTitular = nombreTitular;
    }

    public String getIdentificadorReceptor() {
        return identificadorReceptor;
    }

    public void setIdentificadorReceptor(String identificadorReceptor) {
        this.identificadorReceptor = identificadorReceptor;
    }

    public String getInstruccionesPago() {
        return instruccionesPago;
    }

    public void setInstruccionesPago(String instruccionesPago) {
        this.instruccionesPago = instruccionesPago;
    }

    public Boolean getDisponiblePresencial() {
        return disponiblePresencial;
    }

    public void setDisponiblePresencial(Boolean disponiblePresencial) {
        this.disponiblePresencial = disponiblePresencial;
    }

    public Boolean getDisponibleRecogida() {
        return disponibleRecogida;
    }

    public void setDisponibleRecogida(Boolean disponibleRecogida) {
        this.disponibleRecogida = disponibleRecogida;
    }

    public Boolean getDisponibleDomicilio() {
        return disponibleDomicilio;
    }

    public void setDisponibleDomicilio(Boolean disponibleDomicilio) {
        this.disponibleDomicilio = disponibleDomicilio;
    }

    public Boolean getEstaActivo() {
        return estaActivo;
    }

    public void setEstaActivo(Boolean estaActivo) {
        this.estaActivo = estaActivo;
    }

    // Las fechas de auditoría únicamente permiten su consulta.
    public LocalDateTime getFechaDeCreacion() {
        return fechaDeCreacion;
    }

    public LocalDateTime getFechaUltimaActualizacion() {
        return fechaUltimaActualizacion;
    }
}