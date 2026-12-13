package com.panclick.catalogo.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.catalogo.dto.CategoriaDTO;
import com.panclick.catalogo.model.Categoria;
import com.panclick.catalogo.repository.CategoriaRepository;

// Lógica del negocio relacionada con las categorías
@Service
public class CategoriaService {

    private final CategoriaRepository categoriaRepository;

    // Inyección de dependencias
    public CategoriaService(CategoriaRepository categoriaRepository) {
        this.categoriaRepository = categoriaRepository;
    }

    // Consultar las categorías activas
    @Transactional(readOnly = true)
    public List<CategoriaDTO> listarCategoriasActivas() {

        return categoriaRepository.findByActivaTrue()
                .stream()
                .map(this::convertirADTO)
                .toList();
    }

    // Convertir la entidad Categoria en CategoriaDTO
    private CategoriaDTO convertirADTO(Categoria categoria) {

        return new CategoriaDTO(
            categoria.getIdCategoria(),
            categoria.getNombre()
        );
    }
}