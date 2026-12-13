package com.panclick.usuarios.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

// Representa la tabla usuarios
@Entity
@Table(name = "usuarios")
public class Usuario {

    // Identificador del usuario
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_usuario")
    private Long idUsuario;

    // Rol asignado al usuario
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_rol", nullable = false)
    private Rol rol;

    // Usuario responsable de asignar el rol
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario_que_asigna_rol")
    private Usuario usuarioQueAsignaRol;

    // Datos personales
    @Column(name = "nombre", nullable = false, length = 100)
    private String nombre;

    @Column(name = "apellido", nullable = false, length = 100)
    private String apellido;

    @Column(name = "correo", nullable = false, unique = true, length = 254)
    private String correo;

    @Column(name = "telefono", nullable = false, length = 10)
    private String telefono;

    // Hash de la contraseña
    @Column(name = "hash_contrasena", nullable = false, length = 255)
    private String hashContrasena;

    // Estado de la cuenta
    @Column(name = "esta_activo", nullable = false)
    private Boolean estaActivo = true;

    // Verificación del correo
    @Column(name = "correo_verificado", nullable = false)
    private Boolean correoVerificado = false;

    @Column(name = "fecha_verificacion_correo")
    private LocalDateTime fechaVerificacionCorreo;

    // Declaración de mayoría de edad
    @Column(name = "declara_mayoria_de_edad", nullable = false)
    private Boolean declaraMayoriaDeEdad = false;

    @Column(name = "fecha_declaracion_mayoria_edad")
    private LocalDateTime fechaDeclaracionMayoriaEdad;

    @Enumerated(EnumType.STRING)
    @Column(name = "medio_declaracion_mayoria_edad")
    private MedioDeclaracionMayoriaEdad medioDeclaracionMayoriaEdad;

    // Fechas administradas por MySQL
    @Column(name = "fecha_de_creacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaDeCreacion;

    @Column(name = "fecha_ultima_actualizacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaUltimaActualizacion;

    // Constructor requerido por JPA
    public Usuario() {
    }

    // Getters y setters

    public Long getIdUsuario() {
        return idUsuario;
    }

    public void setIdUsuario(Long idUsuario) {
        this.idUsuario = idUsuario;
    }

    public Rol getRol() {
        return rol;
    }

    public void setRol(Rol rol) {
        this.rol = rol;
    }

    public Usuario getUsuarioQueAsignaRol() {
        return usuarioQueAsignaRol;
    }

    public void setUsuarioQueAsignaRol(Usuario usuarioQueAsignaRol) {
        this.usuarioQueAsignaRol = usuarioQueAsignaRol;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public String getApellido() {
        return apellido;
    }

    public void setApellido(String apellido) {
        this.apellido = apellido;
    }

    public String getCorreo() {
        return correo;
    }

    public void setCorreo(String correo) {
        this.correo = correo;
    }

    public String getTelefono() {
        return telefono;
    }

    public void setTelefono(String telefono) {
        this.telefono = telefono;
    }

    public String getHashContrasena() {
        return hashContrasena;
    }

    public void setHashContrasena(String hashContrasena) {
        this.hashContrasena = hashContrasena;
    }

    public Boolean getEstaActivo() {
        return estaActivo;
    }

    public void setEstaActivo(Boolean estaActivo) {
        this.estaActivo = estaActivo;
    }

    public Boolean getCorreoVerificado() {
        return correoVerificado;
    }

    public void setCorreoVerificado(Boolean correoVerificado) {
        this.correoVerificado = correoVerificado;
    }

    public LocalDateTime getFechaVerificacionCorreo() {
        return fechaVerificacionCorreo;
    }

    public void setFechaVerificacionCorreo(LocalDateTime fechaVerificacionCorreo) {
        this.fechaVerificacionCorreo = fechaVerificacionCorreo;
    }

    public Boolean getDeclaraMayoriaDeEdad() {
        return declaraMayoriaDeEdad;
    }

    public void setDeclaraMayoriaDeEdad(Boolean declaraMayoriaDeEdad) {
        this.declaraMayoriaDeEdad = declaraMayoriaDeEdad;
    }

    public LocalDateTime getFechaDeclaracionMayoriaEdad() {
        return fechaDeclaracionMayoriaEdad;
    }

    public void setFechaDeclaracionMayoriaEdad(LocalDateTime fechaDeclaracionMayoriaEdad) {
        this.fechaDeclaracionMayoriaEdad = fechaDeclaracionMayoriaEdad;
    }

    public MedioDeclaracionMayoriaEdad getMedioDeclaracionMayoriaEdad() {
        return medioDeclaracionMayoriaEdad;
    }

    public void setMedioDeclaracionMayoriaEdad(MedioDeclaracionMayoriaEdad medioDeclaracionMayoriaEdad) {
        this.medioDeclaracionMayoriaEdad = medioDeclaracionMayoriaEdad;
    }

    public LocalDateTime getFechaDeCreacion() {
        return fechaDeCreacion;
    }

    public LocalDateTime getFechaUltimaActualizacion() {
        return fechaUltimaActualizacion;
    }
}