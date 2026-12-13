package com.panclick.usuarios.dto;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

// Aplica límites antes de consultar MySQL y mantiene estable el orden entre páginas.
public final class PaginaConsulta {
    private PaginaConsulta() {}

    public static PageRequest de(int pagina, int cantidad, String propiedad) {
        if (pagina < 0 || cantidad < 1 || cantidad > 100 || (long) pagina * cantidad > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Paginación inválida");
        }
        return PageRequest.of(pagina, cantidad, Sort.by(propiedad).descending());
    }
}
