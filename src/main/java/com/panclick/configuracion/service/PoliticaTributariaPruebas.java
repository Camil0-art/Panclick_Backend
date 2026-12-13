package com.panclick.configuracion.service;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

// Centraliza la autorización del servidor para usar datos fiscales pendientes (DC09).
@Component
public class PoliticaTributariaPruebas {

    // DEPENDENCIAS
    private final Environment entorno;

    // CONSTRUCTOR
    public PoliticaTributariaPruebas(Environment entorno) {
        this.entorno = entorno;
    }

    // VALIDACIONES
    // La excepción de pruebas requiere simultáneamente el perfil exclusivo y la opción explícita.
    public boolean permitePendiente() {
        String[] perfiles = entorno.getActiveProfiles();
        return perfiles.length == 1 && "pruebas".equals(perfiles[0])
            && entorno.getProperty("panclick.pruebas.permitir-tributacion-pendiente", Boolean.class, false);
    }
}
