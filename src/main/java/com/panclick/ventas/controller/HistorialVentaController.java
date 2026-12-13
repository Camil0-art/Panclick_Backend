package com.panclick.ventas.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;

import org.springframework.security.access.prepost.PreAuthorize;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.panclick.ventas.dto.DatosHistorialVenta;
import com.panclick.ventas.service.ConsultaHistorialVentaService;

// Expone la consulta del historial comercial
// de las ventas registradas en Panclick.
@RestController
@RequestMapping("/api/ventas")
@PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR')")
public class HistorialVentaController {

    // DEPENDENCIAS

    private final ConsultaHistorialVentaService
        historiales;

    // CONSTRUCTOR

    // Inyecta el servicio encargado de recuperar
    // la trazabilidad histórica de las ventas.
    public HistorialVentaController(
            ConsultaHistorialVentaService historiales) {

        this.historiales = historiales;
    }

    // CONSULTA DEL HISTORIAL

    // Recupera los cambios de estado correspondientes
    // a una venta previamente autorizada.
    @GetMapping("/{idVenta}/historial")
    public ResponseEntity<DatosHistorialVenta.Consulta>
            consultar(

                @PathVariable
                Long idVenta) {

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(
                historiales.consultar(idVenta)
            );
    }
}