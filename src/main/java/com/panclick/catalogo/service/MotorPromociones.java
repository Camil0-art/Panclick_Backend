package com.panclick.catalogo.service;

import java.math.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.panclick.catalogo.dto.DatosPromocion.Oferta;
import com.panclick.catalogo.repository.ProductoRepository;

// Cotiza mercancía con precios persistidos. El pedido deberá revalidar y guardar la instantánea al confirmar.
@Service
public class MotorPromociones {
    private final ProductoRepository productos;
    private final PromocionesService promociones;

    public MotorPromociones(ProductoRepository productos, PromocionesService promociones) {
        this.productos = productos;
        this.promociones = promociones;
    }

    // Cada aplicación conserva condiciones, cantidades e importes suficientes para reconstruir el descuento.
    public record Linea(Long idProducto, int cantidad, BigDecimal precioUnitario) {}
    public record Detalle(Long idProducto, int unidades, BigDecimal descuento) {}
    public record Aplicacion(Long idPromocion, String nombre, int prioridad, int cantidadRequerida,
            BigDecimal precioUnitario, BigDecimal precioGrupo, long grupos, BigDecimal descuento, List<Detalle> detalles) {}
    public record Calculo(BigDecimal subtotal, BigDecimal total, List<Aplicacion> aplicaciones, List<Linea> sobrantes) {}

    // El llamador solo entrega identificadores y cantidades. El stock se comprueba nuevamente al confirmar.
    @Transactional(readOnly = true)
    public Calculo calcular(Map<Long,Integer> cantidades) {
        if (cantidades == null || cantidades.entrySet().stream().anyMatch(e -> e.getKey() == null ||
                e.getKey() <= 0 || e.getValue() == null || e.getValue() <= 0))
            throw new IllegalArgumentException("Identificadores o cantidades inválidos");
        var lineas = new ArrayList<Linea>();
        for (var producto : productos.findAllById(cantidades.keySet())) {
            int cantidad = cantidades.get(producto.getIdProducto());
            if (!producto.getEstaActivo() || !producto.getCategoria().getActiva() || producto.getCantidadDisponible() < cantidad)
                throw new IllegalArgumentException("Producto no disponible para esta cantidad");
            lineas.add(new Linea(producto.getIdProducto(), cantidad, producto.getPrecioDeVenta()));
        }
        if (lineas.size() != cantidades.size()) throw new IllegalArgumentException("Hay productos inexistentes");
        return distribuir(lineas, promociones.vigentes());
    }

    // Cada grupo consume únicamente unidades todavía disponibles. El orden de productos es estable por identificador.
    static Calculo distribuir(List<Linea> lineas, List<Oferta> ofertas) {
        var restantes = new TreeMap<Long,Integer>();
        var precios = new TreeMap<Long,BigDecimal>();
        var subtotal = BigDecimal.ZERO;
        for (var linea : lineas) {
            restantes.put(linea.idProducto(), linea.cantidad());
            precios.put(linea.idProducto(), linea.precioUnitario());
            subtotal = subtotal.add(linea.precioUnitario().multiply(BigDecimal.valueOf(linea.cantidad())));
        }
        var aplicaciones = new ArrayList<Aplicacion>();
        var total = subtotal;
        var orden = Comparator.comparingInt(Oferta::prioridad).thenComparing(Oferta::idPromocion);
        for (var oferta : ofertas.stream().sorted(orden).toList()) {
            // El ID de producto menor se consume primero, incluso cuando las ofertas comparten productos.
            var elegibles = oferta.productos().stream().map(p -> p.idProducto()).filter(restantes::containsKey).sorted().toList();
            long unidades = elegibles.stream().mapToLong(restantes::get).sum();
            long grupos = unidades / oferta.cantidadRequerida();
            if (grupos == 0) continue;
            long asignar = grupos * oferta.cantidadRequerida();
            var usadas = new TreeMap<Long,Integer>();
            for (var id : elegibles) {
                if (asignar == 0) break;
                int tomar = (int) Math.min(asignar, restantes.get(id));
                if (tomar == 0) continue;
                usadas.put(id, tomar);
                restantes.put(id, restantes.get(id) - tomar);
                asignar -= tomar;
            }
            var descuento = oferta.ahorroPorGrupo().multiply(BigDecimal.valueOf(grupos));
            aplicaciones.add(new Aplicacion(oferta.idPromocion(), oferta.nombre(), oferta.prioridad(),
                    oferta.cantidadRequerida(), oferta.precioUnitario(), oferta.precioPromocional(), grupos, descuento,
                    repartirCentavos(usadas, descuento, grupos * oferta.cantidadRequerida())));
            total = total.subtract(descuento);
        }
        var sobrantes = restantes.entrySet().stream().filter(e -> e.getValue() > 0)
                .map(e -> new Linea(e.getKey(), e.getValue(), precios.get(e.getKey()))).toList();
        return new Calculo(subtotal, total, List.copyOf(aplicaciones), sobrantes);
    }

    // P-16. Con precio base común la proporción monetaria coincide con la proporción de unidades.
    private static List<Detalle> repartirCentavos(Map<Long,Integer> usadas, BigDecimal descuento, long unidades) {
        var centavos = descuento.movePointRight(2).toBigIntegerExact();
        var importes = new TreeMap<Long,BigInteger>();
        var restos = new HashMap<Long,BigInteger>();
        var pendientes = centavos;
        for (var entrada : usadas.entrySet()) {
            var division = centavos.multiply(BigInteger.valueOf(entrada.getValue()))
                    .divideAndRemainder(BigInteger.valueOf(unidades));
            importes.put(entrada.getKey(), division[0]);
            restos.put(entrada.getKey(), division[1]);
            pendientes = pendientes.subtract(division[0]);
        }
        var orden = Comparator.<Long,BigInteger>comparing(restos::get).reversed().thenComparingLong(Long::longValue);
        usadas.keySet().stream().sorted(orden).limit(pendientes.longValueExact())
                .forEach(id -> importes.merge(id, BigInteger.ONE, BigInteger::add));
        return usadas.entrySet().stream().map(e -> new Detalle(e.getKey(), e.getValue(),
                new BigDecimal(importes.get(e.getKey()), 2))).toList();
    }
}
