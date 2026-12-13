package com.panclick.catalogo.controller;

import java.util.List;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import com.panclick.catalogo.dto.DatosCatalogo.*;
import com.panclick.catalogo.service.AdministracionCatalogoService;

// API administrativa. Las consultas públicas conservan sus DTO originales.
@RestController
@RequestMapping("/api/admin/catalogo")
public class AdministracionCatalogoController {
    private final AdministracionCatalogoService servicio;
    public AdministracionCatalogoController(AdministracionCatalogoService servicio) { this.servicio = servicio; }

    @GetMapping("/categorias")
    public List<CategoriaAdmin> categorias() { return servicio.categorias(); }

    @PostMapping("/categorias") @ResponseStatus(HttpStatus.CREATED)
    public CategoriaAdmin crearCategoria(@Valid @RequestBody CategoriaDatos datos) { return servicio.guardarCategoria(null, datos); }

    @PutMapping("/categorias/{id}")
    public CategoriaAdmin editarCategoria(@PathVariable Long id, @Valid @RequestBody CategoriaDatos datos) {
        return servicio.guardarCategoria(id, datos);
    }

    @GetMapping("/productos")
    public List<ProductoAdmin> productos() { return servicio.productos(); }

    @PostMapping("/productos") @ResponseStatus(HttpStatus.CREATED)
    public ProductoAdmin crearProducto(@Valid @RequestBody AltaProducto datos) { return servicio.crear(datos); }

    @PutMapping("/productos/{id}")
    public ProductoAdmin editarProducto(@PathVariable Long id, @Valid @RequestBody ProductoDatos datos) {
        return servicio.editar(id, datos);
    }
}
