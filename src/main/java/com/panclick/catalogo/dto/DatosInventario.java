package com.panclick.catalogo.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import jakarta.validation.constraints.*;
import com.panclick.catalogo.model.*;

// Las cantidades exactas son información operativa del administrador y del vendedor.
public final class DatosInventario {
    private DatosInventario() {}

    public record Existencia(Long idProducto, String nombre, int cantidadDisponible, int minimo, boolean activo) {
        public static Existencia de(Producto p) {
            return new Existencia(p.getIdProducto(), p.getNombre(), p.getCantidadDisponible(),
                    p.getCantidadMinimaInventario(), p.getEstaActivo());
        }
    }

    // Restringe el origen de los movimientos manuales en el contrato de entrada.
    public enum TipoManual { ENTRADA, AJUSTE_ENTRADA, AJUSTE_SALIDA }
    public record Solicitud(@NotNull @Positive Long idProducto, @NotNull TipoManual tipo,
            @NotNull BigDecimal cantidad, @NotBlank String motivo) implements DatosCatalogo.Entrada {}

    public record Movimiento(Long idMovimiento, Long idProducto, Long idResponsable, TipoMovimientoInventario tipo,
            int cantidad, int anterior, int resultante, String motivo, LocalDateTime fecha) {
        public static Movimiento de(MovimientoInventario m) {
            return new Movimiento(m.getIdMovimiento(), m.getProducto().getIdProducto(),
                    m.getUsuarioResponsable().getIdUsuario(), m.getTipoMovimiento(), m.getCantidad(),
                    m.getCantidadAnterior(), m.getCantidadResultante(), m.getMotivo(), m.getFechaMovimiento());
        }
    }
}
