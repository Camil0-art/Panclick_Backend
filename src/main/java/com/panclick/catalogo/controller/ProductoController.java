package com.panclick.catalogo.controller;

import java.util.List;

import org.springframework.web.bind.annotation.*;

import com.panclick.catalogo.dto.ProductoDTO;
import com.panclick.catalogo.service.ProductoService;

// Controlador REST encargado de las solicitudes del catálogo
@RestController
@RequestMapping("/api/productos")
public class ProductoController {

    private final ProductoService productoService;

    // Inyección de dependencias
    public ProductoController(ProductoService productoService) {
        this.productoService = productoService;
    }

    // Endpoint para consultar, buscar, filtrar y ordenar productos
    @GetMapping
    public List<ProductoDTO> listarProductos(
            @RequestParam(name = "idCategoria", required = false) Long idCategoria,
            @RequestParam(name = "nombre", defaultValue = "") String nombre,
            @RequestParam(name = "orden", defaultValue = "predeterminado") String orden) {

        // Enviar los parámetros de consulta al servicio
        return productoService.consultarProductos(idCategoria, nombre, orden);
    }

    // Conservar el endpoint anterior de búsqueda por nombre
    @GetMapping("/buscar")
    public List<ProductoDTO> buscarProductos(
            @RequestParam(name = "nombre", defaultValue = "") String nombre) {

        // Buscar en todas las categorías activas
        return productoService.consultarProductos(
            null, nombre, "predeterminado"
        );
    }
}