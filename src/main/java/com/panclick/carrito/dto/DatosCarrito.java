package com.panclick.carrito.dto;

import java.math.BigDecimal;
import java.util.List;
import jakarta.validation.constraints.NotNull;
import com.panclick.catalogo.dto.DatosCatalogo.Entrada;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.panclick.catalogo.service.MotorPromociones;

// El cliente solo envía cantidad. Los importes y las promociones proceden del backend.
public final class DatosCarrito {
    private DatosCarrito() {}

    public record Cantidad(@NotNull BigDecimal cantidad) implements Entrada {
        // Evita truncar fracciones o desbordar el INT del detalle.
        public int unidades() {
            if (cantidad == null || cantidad.signum() <= 0 || cantidad.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) > 0)
                throw new IllegalArgumentException("La cantidad debe ser un entero positivo");
            try {
                return cantidad.intValueExact();
            } catch (ArithmeticException e) {
                throw new IllegalArgumentException("La cantidad debe ser entera");
            }
        }
    }

    public enum Disponibilidad { DISPONIBLE, PRODUCTO_INACTIVO, CATEGORIA_INACTIVA, STOCK_INSUFICIENTE }

    // P-16: los importes mantienen BigDecimal en Java y viajan como cadenas decimales exactas.
    public record Articulo(Long idProducto, String nombre, int cantidad,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal precioUnitario,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal subtotalSinDescuento, Disponibilidad disponibilidad) {}

    // Una línea no disponible se conserva para que el cliente pueda corregirla o retirarla.
    public record Resumen(List<Articulo> articulos, Importes importes) {}
    public record Importes(@JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal subtotal,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal descuento,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal total, List<Grupo> promociones, List<Sobrante> sobrantes) {
        // Traduce el cálculo existente al contrato HTTP sin recalcular descuentos por producto.
        public static Importes de(MotorPromociones.Calculo calculo) {
            var grupos = calculo.aplicaciones().stream().map(Grupo::de).toList();
            var sueltas = calculo.sobrantes().stream()
                    .map(s -> new Sobrante(s.idProducto(), s.cantidad(), s.precioUnitario())).toList();
            return new Importes(calculo.subtotal(), calculo.subtotal().subtract(calculo.total()), calculo.total(), grupos, sueltas);
        }
    }

    public record Sobrante(Long idProducto, int cantidad, @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal precioUnitario) {}
    public record Uso(Long idProducto, int unidades, @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal descuento) {}
    public record Grupo(Long idPromocion, String nombre, int prioridad, int cantidadRequerida, long grupos,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal precioGrupo,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal descuento, List<Uso> detalles) {
        private static Grupo de(MotorPromociones.Aplicacion aplicacion) {
            var usos = aplicacion.detalles().stream().map(d -> new Uso(d.idProducto(), d.unidades(), d.descuento())).toList();
            return new Grupo(aplicacion.idPromocion(), aplicacion.nombre(), aplicacion.prioridad(), aplicacion.cantidadRequerida(),
                    aplicacion.grupos(), aplicacion.precioGrupo(), aplicacion.descuento(), usos);
        }
    }
}
