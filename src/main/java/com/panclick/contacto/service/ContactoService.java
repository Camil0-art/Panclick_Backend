package com.panclick.contacto.service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.panclick.contacto.dto.DatosContacto.Solicitud;
import com.panclick.contacto.dto.DatosContacto.Respuesta;

// Gestiona la preparación de mensajes de contacto.
//
// No almacena información en MySQL,
// no registra el contenido de los mensajes
// y no realiza envíos automáticos.
@Service
public class ContactoService {

    // DIRECCION DE WHATSAPP

    private static final String URL_WHATSAPP =
            "https://wa.me/";

    // DEPENDENCIAS

    private final ReglasContacto reglas;

    private final String numeroWhatsApp;

    // Constructor para recibir las reglas de validación
    // y el número comercial configurado externamente.
    public ContactoService(
            ReglasContacto reglas,

            @Value("${panclick.contacto.whatsapp:}")
            String numeroWhatsApp) {

        this.reglas = reglas;

        this.numeroWhatsApp = numeroWhatsApp.strip();
    }

    // PREPARACION DEL CONTACTO

    // Valida los datos y construye un enlace
    // que permite al usuario continuar en WhatsApp.
    public Respuesta preparar(Solicitud solicitud) {

        // Verifica la configuración del canal comercial.
        validarNumeroComercial();

        // Normaliza y valida los datos recibidos.
        Solicitud datos = reglas.validar(solicitud);

        // Construye el mensaje con los datos autorizados.
        String mensaje = construirMensaje(datos);

        // Codifica los caracteres especiales
        // para impedir alterar los parámetros de la URL.
        String mensajeCodificado = URLEncoder.encode(
                mensaje,
                StandardCharsets.UTF_8
        ).replace("+", "%20");

        // Utiliza exclusivamente el destino
        // configurado por el sistema.
        String enlace = URL_WHATSAPP
                + numeroWhatsApp
                + "?text="
                + mensajeCodificado;

        // El usuario debe confirmar manualmente
        // el envío dentro de WhatsApp.
        return new Respuesta(
                enlace,
                "Mensaje preparado. Continúa en WhatsApp "
                + "para revisar y realizar el envío."
        );
    }

    // CONSTRUCCION DEL MENSAJE

    // Organiza la información del formulario
    // en un mensaje legible para el establecimiento.
    private String construirMensaje(Solicitud datos) {

        return """
                Hola, equipo de Leydi Pan.

                Me comunico mediante Panclick.

                Nombre: %s
                Correo: %s
                Celular: %s
                Asunto: %s

                Mensaje:
                %s
                """.formatted(
                        datos.nombre(),
                        datos.correo(),
                        datos.celular(),
                        datos.asunto(),
                        datos.mensaje()
                );
    }

    // VALIDACION DE LA CONFIGURACION

    // Comprueba que exista un número comercial
    // colombiano en formato internacional.
    private void validarNumeroComercial() {

        if (!numeroWhatsApp.matches("^573[0-9]{9}$")) {

            throw new IllegalStateException(
                    "El canal de contacto no está configurado"
            );
        }
    }
}