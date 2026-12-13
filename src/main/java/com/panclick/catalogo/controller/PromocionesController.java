package com.panclick.catalogo.controller;

import java.util.List;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import com.panclick.catalogo.dto.DatosPromocion.*;
import com.panclick.catalogo.service.PromocionesService;

// Expone la oferta pública y mantiene separados los contratos de administración.
@RestController
public class PromocionesController {
    private final PromocionesService servicio;
    public PromocionesController(PromocionesService servicio) { this.servicio = servicio; }

    @GetMapping("/api/promociones")
    public List<Oferta> vigentes() { return servicio.vigentes(); }

    @GetMapping("/api/admin/promociones")
    public List<Administrativa> listar() { return servicio.listar(); }

    @PostMapping("/api/admin/promociones") @ResponseStatus(HttpStatus.CREATED)
    public Administrativa crear(@Valid @RequestBody Configuracion datos) { return servicio.guardar(null, datos); }

    @PutMapping("/api/admin/promociones/{id}")
    public Administrativa editar(@PathVariable Long id, @Valid @RequestBody Configuracion datos) {
        return servicio.guardar(id, datos);
    }
}
