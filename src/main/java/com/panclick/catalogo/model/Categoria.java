package com.panclick.catalogo.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

// Representa la tabla categorias
@Entity
@Table(name = "categorias")
public class Categoria {

    // Identificador de la categoría
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_categoria")
    private Long idCategoria;

    // Nombre único
    @Column(name = "nombre", nullable = false,
            unique = true, length = 80)
    private String nombre;

    // Descripción opcional
    @Column(name = "descripcion", length = 255)
    private String descripcion;

    // Estado de la categoría
    @Column(name = "activa", nullable = false)
    private Boolean activa = true;

    // Fechas administradas por MySQL
    @Column(name = "fecha_de_creacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaDeCreacion;

    @Column(name = "fecha_ultima_actualizacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaUltimaActualizacion;

    // Constructor vacío
    public Categoria() {
    }

    // Getters y Setters

    public Long getIdCategoria() {
        return idCategoria;
    }

    public void setIdCategoria(Long idCategoria) {
        this.idCategoria = idCategoria;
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

    public Boolean getActiva() {
        return activa;
    }

    public void setActiva(Boolean activa) {
        this.activa = activa;
    }

    public LocalDateTime getFechaDeCreacion() {
        return fechaDeCreacion;
    }

    public LocalDateTime getFechaUltimaActualizacion() {
        return fechaUltimaActualizacion;
    }
}