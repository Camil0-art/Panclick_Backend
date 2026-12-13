package com.panclick.catalogo.service;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.catalogo.dto.ProductoDTO;
import com.panclick.catalogo.model.Producto;
import com.panclick.catalogo.repository.ProductoRepository;

// Lógica del negocio relacionada con los productos
@Service
public class ProductoService {

    private final ProductoRepository productoRepository;

    // Inyección de dependencias
    public ProductoService(ProductoRepository productoRepository) {
        this.productoRepository = productoRepository;
    }

    // Consultar productos con filtros y ordenamiento
    @Transactional(readOnly = true)
    public List<ProductoDTO> consultarProductos(
            Long idCategoria, String nombre, String orden) {

        String nombreBusqueda = normalizarBusqueda(nombre);

        Sort sort = obtenerOrdenamiento(orden);

        return productoRepository
                .consultarProductos(idCategoria, nombreBusqueda, sort)
                .stream()
                .map(this::convertirADTO)
                .toList();
    }

    // Normalizar y proteger los caracteres de búsqueda
    private String normalizarBusqueda(String nombre) {

        if (nombre == null) {
            return "";
        }

        return nombre.strip()
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
    }

    // Determinar el ordenamiento
    private Sort obtenerOrdenamiento(String orden) {

        if (orden == null || orden.isBlank()) {
            return Sort.by(Sort.Direction.ASC, "idProducto");
        }

        return switch (orden) {

            case "nombre" ->
                Sort.by(Sort.Direction.ASC, "nombre")
                    .and(Sort.by("idProducto"));

            case "menor-precio" ->
                Sort.by(Sort.Direction.ASC, "precioDeVenta")
                    .and(Sort.by("idProducto"));

            case "mayor-precio" ->
                Sort.by(Sort.Direction.DESC, "precioDeVenta")
                    .and(Sort.by("idProducto"));

            default ->
                Sort.by(Sort.Direction.ASC, "idProducto");
        };
    }

    // Convertir la entidad en información pública
    private ProductoDTO convertirADTO(Producto producto) {

        return new ProductoDTO(
            producto.getIdProducto(),
            producto.getCategoria().getIdCategoria(),
            producto.getCategoria().getNombre(),
            producto.getNombre(),
            producto.getDescripcion(),
            producto.getPrecioDeVenta(),
            producto.getImagenUrl(),
            producto.getCantidadDisponible() > 0
        );
    }
}