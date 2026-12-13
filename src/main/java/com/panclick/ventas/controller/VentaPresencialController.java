package com.panclick.ventas.controller;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.security.access.prepost.PreAuthorize;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.panclick.ventas.dto.DatosVentaPresencial;
import com.panclick.ventas.service.VentaPresencialService;

// Expone las operaciones REST relacionadas
// con las ventas presenciales de Panclick.
@RestController
@RequestMapping("/api/ventas/presenciales")
@PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR')")
public class VentaPresencialController {

    // DEPENDENCIAS

    private final VentaPresencialService ventas;

    // CONSTRUCTOR

    // Inyecta el servicio encargado de calcular
    // y registrar las ventas presenciales.
    public VentaPresencialController(
            VentaPresencialService ventas) {

        this.ventas = ventas;
    }

    // COTIZACIÓN DE VENTAS

    // Recibe los productos seleccionados y devuelve
    // sus precios, descuentos e impuestos calculados.
    //
    // No registra ventas, pagos ni movimientos
    // de inventario.
    @PostMapping("/cotizaciones")
    public ResponseEntity<DatosVentaPresencial.Cotizacion>
            cotizar(
                @Valid
                @RequestBody
                DatosVentaPresencial.SolicitudCotizacion
                    solicitud) {

        DatosVentaPresencial.Cotizacion resultado =
            ventas.cotizar(solicitud);

        return ResponseEntity.ok(resultado);
    }

    // REGISTRO DE VENTAS

    // Registra una venta presencial después de validar
    // los productos, los importes y los pagos recibidos.
    //
    // Devuelve el código HTTP 201 cuando la venta
    // se registra correctamente.
    @PostMapping
    public ResponseEntity<DatosVentaPresencial.VentaRegistrada>
            registrar(
                @Valid
                @RequestBody
                DatosVentaPresencial.SolicitudRegistro
                    solicitud) {

        DatosVentaPresencial.VentaRegistrada resultado =
            ventas.registrar(solicitud);

        return ResponseEntity
            .status(HttpStatus.CREATED)
            .body(resultado);
    }
}