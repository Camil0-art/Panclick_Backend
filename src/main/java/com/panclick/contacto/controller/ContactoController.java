package com.panclick.contacto.controller;

import jakarta.validation.Valid;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.panclick.contacto.dto.DatosContacto.Solicitud;
import com.panclick.contacto.dto.DatosContacto.Respuesta;
import com.panclick.contacto.service.ContactoService;

// Expone el formulario público de contacto.
//
// Permite preparar un mensaje sin necesidad
// de tener una cuenta o iniciar sesión.
@RestController
@RequestMapping("/api/contacto")
public class ContactoController {

    // DEPENDENCIAS

    private final ContactoService contacto;

    // Constructor para integrar el servicio de contacto.
    public ContactoController(ContactoService contacto) {

        this.contacto = contacto;
    }

    // PREPARAR MENSAJE

    // Recibe los datos del formulario y devuelve
    // el enlace para continuar en WhatsApp.
    @PostMapping("/whatsapp")
    public ResponseEntity<Respuesta> preparar(

            @Valid
            @RequestBody
            Solicitud solicitud) {

        Respuesta respuesta = contacto.preparar(
                solicitud
        );

        // Impide almacenar en caché la respuesta,
        // debido a que contiene información personal.
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(respuesta);
    }
}