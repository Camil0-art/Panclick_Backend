package com.panclick.ventas.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.panclick.ventas.dto.DatosMetodoPago;
import com.panclick.ventas.service.AdministracionMetodoPagoService;

// Expone las operaciones administrativas
// relacionadas con los métodos de pago.
@RestController
@RequestMapping("/api/admin/metodos-pago")
@PreAuthorize("hasRole('ADMINISTRADOR')")
public class AdministracionMetodoPagoController {

    // DEPENDENCIAS

    private final AdministracionMetodoPagoService metodos;

    // CONSTRUCTOR

    // Inyecta el servicio administrativo de métodos de pago.
    public AdministracionMetodoPagoController(
            AdministracionMetodoPagoService metodos) {

        this.metodos = metodos;
    }

    // CONSULTA GENERAL

    // Devuelve los métodos activos e inactivos.
    @GetMapping
    public ResponseEntity<List<DatosMetodoPago.Administrativo>>
            listar() {

        return ResponseEntity.ok()
            .header("Cache-Control", "no-store")
            .body(metodos.listar());
    }

    // CONSULTA INDIVIDUAL

    // Recupera la configuración de un método.
    @GetMapping("/{idMetodoPago}")
    public ResponseEntity<DatosMetodoPago.Administrativo>
            consultar(
                @PathVariable("idMetodoPago")
                Long idMetodoPago) {

        return ResponseEntity.ok()
            .header("Cache-Control", "no-store")
            .body(metodos.consultar(idMetodoPago));
    }

    // REGISTRO

    // Permite registrar un nuevo método de pago.
    @PostMapping
    public ResponseEntity<DatosMetodoPago.Administrativo>
            registrar(
                @RequestBody
                DatosMetodoPago.Configuracion datos) {

        return ResponseEntity
            .status(HttpStatus.CREATED)
            .header("Cache-Control", "no-store")
            .body(metodos.registrar(datos));
    }

    // ACTUALIZACIÓN

    // Modifica la configuración del método seleccionado.
    @PutMapping("/{idMetodoPago}")
    public ResponseEntity<DatosMetodoPago.Administrativo>
            actualizar(
                @PathVariable("idMetodoPago")
                Long idMetodoPago,

                @RequestBody
                DatosMetodoPago.Configuracion datos) {

        return ResponseEntity.ok()
            .header("Cache-Control", "no-store")
            .body(
                metodos.actualizar(
                    idMetodoPago,
                    datos
                )
            );
    }

    // ACTIVACIÓN Y DESACTIVACIÓN

    // Cambia el estado sin eliminar el método.
    @PatchMapping("/{idMetodoPago}/estado")
    public ResponseEntity<DatosMetodoPago.Administrativo>
            cambiarEstado(
                @PathVariable("idMetodoPago")
                Long idMetodoPago,

                @RequestBody
                DatosMetodoPago.Activacion datos) {

        return ResponseEntity.ok()
            .header("Cache-Control", "no-store")
            .body(
                metodos.cambiarEstado(
                    idMetodoPago,
                    datos
                )
            );
    }
}