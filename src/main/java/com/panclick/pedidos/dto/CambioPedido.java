package com.panclick.pedidos.dto;

import java.util.Map;
import com.panclick.pedidos.model.EstadoPedido;

// Peticiones para P-06. La identidad del actor siempre proviene de la sesión.
public final class CambioPedido {
    private CambioPedido() {}

    // El motivo documenta las excepciones. No permite omitir la validación del dinero recibido.
    public record Transicion(EstadoPedido destino, String motivo) {}

    // Tras iniciar preparación se exige la inspección de recuperables por producto.
    public record Cancelacion(String motivo, Map<Long, Integer> recuperables, Boolean retornoVerificado) {}

    // La respuesta solo se entrega después de confirmar la transacción.
    public record Resultado(Long idPedido, EstadoPedido estado) {}
}
