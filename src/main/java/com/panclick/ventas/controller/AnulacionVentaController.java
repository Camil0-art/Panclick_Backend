package com.panclick.ventas.controller;

import jakarta.validation.Valid;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;

import org.springframework.security.access.prepost.PreAuthorize;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.panclick.ventas.dto.DatosAnulacionVenta;
import com.panclick.ventas.service.AnulacionVentaService;

// Expone las operaciones administrativas
// de anulación comercial de ventas.
@RestController
@RequestMapping("/api/admin/ventas")
@PreAuthorize("hasRole('ADMINISTRADOR')")
public class AnulacionVentaController {

    // DEPENDENCIAS

    private final AnulacionVentaService anulaciones;

    // CONSTRUCTOR

    // Inyecta el servicio encargado de coordinar
    // las anulaciones comerciales.
    public AnulacionVentaController(
            AnulacionVentaService anulaciones) {

        this.anulaciones = anulaciones;
    }

    // ANULACIÓN ADMINISTRATIVA

    // Recibe el motivo, tipo de anulación y las
    // unidades recuperables de la operación.
    //
    // Solo el administrador puede ejecutar
    // esta operación comercial.
    @PostMapping("/{idVenta}/anulacion")
    public ResponseEntity<DatosAnulacionVenta.Resultado>
            anular(

                @PathVariable
                Long idVenta,

                @Valid
                @RequestBody
                DatosAnulacionVenta.Solicitud solicitud) {

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(
                anulaciones.anular(
                    idVenta,
                    solicitud
                )
            );
    }
}