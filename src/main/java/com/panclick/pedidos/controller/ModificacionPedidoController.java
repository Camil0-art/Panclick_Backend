package com.panclick.pedidos.controller;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.panclick.pedidos.dto.DatosModificacionPedido.*;
import com.panclick.pedidos.service.ModificacionPedidoService;

// Expone las operaciones relacionadas con la modificación
// de pedidos pendientes y la aceptación de sus condiciones.
@RestController
@RequestMapping("/api/pedidos/{idPedido}/modificaciones")
public class ModificacionPedidoController {

    // DEPENDENCIAS

    private final ModificacionPedidoService modificaciones;

    // CONSTRUCTOR

    public ModificacionPedidoController(
            ModificacionPedidoService modificaciones) {

        this.modificaciones = modificaciones;
    }

    // GENERACIÓN DE PROPUESTAS

    // Permite solicitar una modificación sin alterar
    // inmediatamente el pedido ni sus existencias.
    @PostMapping("/cotizaciones")
    @PreAuthorize(
        "hasAnyRole('CLIENTE','VENDEDOR','ADMINISTRADOR')"
    )
    public ResponseEntity<Cotizacion> cotizar(
            @PathVariable Long idPedido,
            @Valid @RequestBody Solicitud solicitud,
            HttpServletRequest peticion) {

        Cotizacion resultado = modificaciones.cotizar(
            idPedido,
            solicitud,
            peticion
        );

        return ResponseEntity.ok()
            .header("Cache-Control", "no-store")
            .body(resultado);
    }

    // CONSULTA DE PROPUESTAS

    // Permite al cliente consultar las propuestas
    // correspondientes a sus propios pedidos.
    @GetMapping("/cotizaciones")
    @PreAuthorize("hasRole('CLIENTE')")
    public ResponseEntity<List<Cotizacion>> consultar(
            @PathVariable Long idPedido,
            HttpServletRequest peticion) {

        List<Cotizacion> resultado =
            modificaciones.consultar(
                idPedido,
                peticion
            );

        return ResponseEntity.ok()
            .header("Cache-Control", "no-store")
            .body(resultado);
    }

    // ACEPTACIÓN DE MODIFICACIONES

    // Solamente el cliente propietario puede aceptar
    // las condiciones comerciales de una propuesta.
    @PostMapping("/aceptacion")
    @PreAuthorize("hasRole('CLIENTE')")
    public ResponseEntity<Resultado> aceptar(
            @PathVariable Long idPedido,
            @Valid @RequestBody Aceptacion solicitud,
            HttpServletRequest peticion) {

        Resultado resultado = modificaciones.aceptar(
            idPedido,
            solicitud,
            peticion
        );

        return ResponseEntity.ok()
            .header("Cache-Control", "no-store")
            .body(resultado);
    }

    // RECHAZO DE PROPUESTAS

    // Descarta una propuesta sin modificar el pedido,
    // los pagos ni las cantidades de inventario.
    @PostMapping("/rechazo")
    @PreAuthorize("hasRole('CLIENTE')")
    public ResponseEntity<Void> rechazar(
            @PathVariable Long idPedido,
            @Valid @RequestBody Rechazo solicitud,
            HttpServletRequest peticion) {

        modificaciones.rechazar(
            idPedido,
            solicitud,
            peticion
        );

        return ResponseEntity.noContent()
            .header("Cache-Control", "no-store")
            .build();
    }
}