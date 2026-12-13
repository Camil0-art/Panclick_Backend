package com.panclick.catalogo.controller;

import java.util.List;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import com.panclick.catalogo.dto.DatosInventario.*;
import com.panclick.catalogo.service.InventarioService;

// Ofrece consultas operativas y una única entrada para los movimientos manuales autorizados.
@RestController
@RequestMapping("/api/inventario")
public class InventarioController {
    private final InventarioService servicio;
    public InventarioController(InventarioService servicio) { this.servicio = servicio; }

    @GetMapping("/existencias")
    public List<Existencia> existencias() { return servicio.existencias(); }

    @GetMapping("/bajo")
    public List<Existencia> bajo() { return servicio.bajo(); }

    @GetMapping("/agotados")
    public List<Existencia> agotados() { return servicio.agotados(); }

    @GetMapping("/movimientos")
    public List<Movimiento> historial(@RequestParam(required = false) Long idProducto,
            @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "50") int limite) {
        return servicio.historial(idProducto, pagina, limite);
    }

    @PostMapping("/movimientos") @ResponseStatus(HttpStatus.CREATED)
    public Movimiento registrar(@Valid @RequestBody Solicitud datos) { return servicio.registrar(datos); }
}
