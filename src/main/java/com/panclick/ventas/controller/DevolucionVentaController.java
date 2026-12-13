package com.panclick.ventas.controller;

import jakarta.validation.Valid;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;

import org.springframework.security.access.prepost.PreAuthorize;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.panclick.ventas.dto.DatosDevolucionVenta;
import com.panclick.ventas.service.ConfirmacionDevolucionVentaService;

// Expone las consultas y confirmaciones de devoluciones
// correspondientes a ventas presenciales.
@RestController
@RequestMapping("/api/ventas/{idVenta}/devoluciones")
@PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR')")
public class DevolucionVentaController {

    // DEPENDENCIAS

    private final ConfirmacionDevolucionVentaService
        devoluciones;

    // CONSTRUCTOR

    // Inyecta el servicio encargado de gestionar
    // las confirmaciones financieras.
    public DevolucionVentaController(
            ConfirmacionDevolucionVentaService devoluciones) {

        this.devoluciones = devoluciones;
    }

    // CONSULTA DE DEVOLUCIONES

    // Recupera las obligaciones pendientes, realizadas
    // y anuladas junto con el saldo de la venta.
    @GetMapping
    public ResponseEntity<DatosDevolucionVenta.Consulta>
            consultar(

                @PathVariable
                Long idVenta) {

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(
                devoluciones.consultar(idVenta)
            );
    }

    // CONFIRMACIÓN DE DEVOLUCIÓN

    // Registra la realización efectiva de una
    // obligación económica previamente creada.
    @PostMapping("/{idDevolucion}/confirmacion")
    public ResponseEntity<DatosDevolucionVenta.Resultado>
            confirmar(

                @PathVariable
                Long idVenta,

                @PathVariable
                Long idDevolucion,

                @Valid
                @RequestBody
                DatosDevolucionVenta.Confirmacion datos) {

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(
                devoluciones.confirmar(
                    idVenta,
                    idDevolucion,
                    datos
                )
            );
    }
}