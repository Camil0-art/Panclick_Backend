package com.panclick.usuarios.model;

import jakarta.persistence.*;

// Representa la tabla roles de la base de datos
@Entity
@Table(name = "roles")
public class Rol {


    // ATRIBUTOS

    // Identificador único y autoincremental del rol
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_rol")
    private Long idRol;

    // Nombre obligatorio y único del rol
    @Column(name = "nombre", nullable = false, unique = true, length = 30)
    private String nombre;

    // Descripción opcional del rol
    @Column(name = "descripcion", length = 150)
    private String descripcion;


    // CONSTRUCTOR

    // Constructor vacío requerido por JPA
    public Rol() {
    }


    // GETTERS Y SETTERS
    // Getter: obtiene el valor de un atributo.
    // Setter: modifica el valor de un atributo.


    // Obtiene el identificador del rol
    public Long getIdRol() {
        return idRol;
    }

    // Modifica el identificador del rol
    public void setIdRol(Long idRol) {
        this.idRol = idRol;
    }

    // Obtiene el nombre del rol
    public String getNombre() {
        return nombre;
    }

    // Modifica el nombre del rol
    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    // Obtiene la descripción del rol
    public String getDescripcion() {
        return descripcion;
    }

    // Modifica la descripción del rol
    public void setDescripcion(String descripcion) {
        this.descripcion = descripcion;
    }
}