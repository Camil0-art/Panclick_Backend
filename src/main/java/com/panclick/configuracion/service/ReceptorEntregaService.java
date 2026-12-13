package com.panclick.configuracion.service;

import org.springframework.stereotype.Service;

import com.panclick.configuracion.dto.DatosEntrega.Receptor;
import com.panclick.configuracion.dto.DatosEntrega.Seleccion;
import com.panclick.pedidos.model.ModalidadEntrega;

// Valida y normaliza los datos del receptor
// según la modalidad de entrega seleccionada.
@Service
public class ReceptorEntregaService {

    // CONSTRUCTOR

    // Constructor del servicio de validación sin dependencias externas.
    public ReceptorEntregaService() {
    }

    // Valida los datos obligatorios y las condiciones
    // particulares de recogida y domicilio.
    public Receptor validar(Seleccion datos) {

        if (datos == null || datos.modalidad() == null) {
            throw new IllegalArgumentException(
                "La modalidad de entrega es obligatoria"
            );
        }

        String nombre = ReglasConfiguracion.texto(
            datos.nombreReceptor(),
            2,
            200,
            "Nombre del receptor"
        );

        String telefono = ReglasConfiguracion.telefono(
            datos.telefonoReceptor()
        );

        if (datos.modalidad() == ModalidadEntrega.RECOGIDA) {

            // Una recogida no debe almacenar datos de domicilio.
            if (tieneContenido(datos.municipio())
                    || tieneContenido(datos.barrio())
                    || tieneContenido(datos.direccion())
                    || tieneContenido(datos.referenciasEntrega())) {

                throw new IllegalArgumentException(
                    "La recogida no admite datos de domicilio"
                );
            }

            return new Receptor(
                nombre,
                telefono,
                null,
                null,
                null,
                null
            );
        }

        // El domicilio requiere los datos necesarios
        // para identificar el lugar de entrega.
        String municipio = ReglasConfiguracion.texto(
            datos.municipio(),
            1,
            100,
            "Municipio"
        );

        String barrio = ReglasConfiguracion.texto(
            datos.barrio(),
            1,
            100,
            "Barrio"
        );

        String direccion = ReglasConfiguracion.texto(
            datos.direccion(),
            1,
            200,
            "Dirección"
        );

        String referencias = ReglasConfiguracion.textoOpcional(
            datos.referenciasEntrega(),
            500,
            "Referencias de entrega"
        );

        return new Receptor(
            nombre,
            telefono,
            municipio,
            barrio,
            direccion,
            referencias
        );
    }

    // Comprueba si un campo opcional contiene información.
    private boolean tieneContenido(String valor) {

        return valor != null && !valor.isBlank();
    }
}