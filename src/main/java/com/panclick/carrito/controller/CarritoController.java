package com.panclick.carrito.controller;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import com.panclick.carrito.dto.DatosCarrito.*;
import com.panclick.carrito.service.CarritoService;

// API del carrito propio. Las rutas nunca reciben un propietario o un identificador de carrito.
@RestController
@RequestMapping("/api/carrito")
public class CarritoController {
    private final CarritoService servicio;
    public CarritoController(CarritoService servicio) { this.servicio = servicio; }

    // Consultar las líneas, su disponibilidad y la cotización vigente.
    @GetMapping
    public Resumen consultar() { return servicio.consultar(); }

    // Agregar unidades a la cantidad previa del mismo producto.
    @PostMapping("/productos/{id}")
    public Resumen agregar(@PathVariable Long id, @Valid @RequestBody Cantidad datos) {
        return servicio.agregar(id, datos);
    }

    // Establecer la nueva cantidad completa de una línea.
    @PutMapping("/productos/{id}")
    public Resumen modificar(@PathVariable Long id, @Valid @RequestBody Cantidad datos) {
        return servicio.modificar(id, datos);
    }

    // Retirar una línea del carrito activo.
    @DeleteMapping("/productos/{id}")
    public Resumen eliminar(@PathVariable Long id, @RequestBody(required = false) Object cuerpo) {
        exigirSinCuerpo(cuerpo);
        return servicio.eliminar(id);
    }

    // Retirar todas las líneas del carrito propio.
    @DeleteMapping
    public Resumen vaciar(@RequestBody(required = false) Object cuerpo) {
        exigirSinCuerpo(cuerpo);
        return servicio.vaciar();
    }

    private void exigirSinCuerpo(Object cuerpo) {
        if (cuerpo != null) throw new IllegalArgumentException("La eliminación no admite atributos");
    }
}
