package com.panclick.catalogo.controller;

import java.util.List;

import org.springframework.web.bind.annotation.*;

import com.panclick.catalogo.dto.CategoriaDTO;
import com.panclick.catalogo.service.CategoriaService;

// Controlador REST de categorías
@RestController
@RequestMapping("/api/categorias")
public class CategoriaController {

    private final CategoriaService categoriaService;

    // Inyección de dependencias
    public CategoriaController(CategoriaService categoriaService) {
        this.categoriaService = categoriaService;
    }

    // Consultar categorías activas
    @GetMapping
    public List<CategoriaDTO> listarCategorias() {
        return categoriaService.listarCategoriasActivas();
    }
}