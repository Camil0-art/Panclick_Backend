package com.panclick.pedidos.service;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.panclick.catalogo.dto.DatosPromocion.Oferta;

import com.panclick.configuracion.service.ReglasConfiguracion;

import com.panclick.pedidos.dto.DatosComercialesPedido.*;

// Aplica promociones a líneas comerciales que pueden contener
// diferentes precios históricos para un mismo producto.
@Service
public class MotorPromocionesPedido {

    // CONSTANTES

    private static final BigDecimal CERO =
        new BigDecimal("0.00");

    // CONSTRUCTOR

    // El motor no necesita acceder directamente a MySQL.
    // Recibe las líneas y promociones previamente recuperadas.
    public MotorPromocionesPedido() {
    }

    // CÁLCULO DE PROMOCIONES

    // Aplica las promociones respetando su prioridad,
    // precio base, cantidad requerida y disponibilidad de unidades.
    public ResultadoPromociones calcular(
            List<LineaBase> lineas,
            List<Oferta> ofertas) {

        validarLineas(lineas);

        if (ofertas == null) {
            throw new IllegalArgumentException(
                "Las promociones son obligatorias"
            );
        }

        BigDecimal subtotal = CERO;

        // Conserva las unidades todavía disponibles
        // para participar en promociones.
        Map<Long, Integer> restantes = new HashMap<>();

        for (LineaBase linea : lineas) {

            restantes.put(
                linea.idLinea(),
                linea.cantidad()
            );

            subtotal = subtotal.add(
                linea.precioUnitario().multiply(
                    BigDecimal.valueOf(linea.cantidad())
                )
            );
        }

        subtotal = ReglasConfiguracion.importe(
            subtotal,
            false,
            "Subtotal de productos"
        );

        List<PromocionCalculada> aplicaciones =
            new ArrayList<>();

        BigDecimal descuentos = CERO;

        // Ordena las promociones por prioridad ascendente
        // y utiliza su identificador para resolver empates.
        var ordenPromociones =
            Comparator.comparingInt(Oferta::prioridad)
                .thenComparing(Oferta::idPromocion);

        // Ordena las líneas por producto y posteriormente
        // por identificador interno de línea.
        var ordenLineas =
            Comparator.comparing(LineaBase::idProducto)
                .thenComparing(LineaBase::idLinea);

        Set<Long> promocionesProcesadas = new HashSet<>();

        for (Oferta oferta :
                ofertas.stream().sorted(ordenPromociones).toList()) {

            validarOferta(oferta);

            if (!promocionesProcesadas.add(
                    oferta.idPromocion())) {

                throw new IllegalStateException(
                    "Existe una promoción duplicada"
                );
            }

            Set<Long> productosElegibles = new HashSet<>();

            oferta.productos().forEach(
                producto -> productosElegibles.add(
                    producto.idProducto()
                )
            );

            // Una línea solamente participa cuando pertenece
            // a la promoción y coincide con su precio base.
            List<LineaBase> elegibles = lineas.stream()
                .filter(linea ->
                    productosElegibles.contains(
                        linea.idProducto()
                    )
                )
                .filter(linea ->
                    linea.precioUnitario().compareTo(
                        oferta.precioUnitario()
                    ) == 0
                )
                .sorted(ordenLineas)
                .toList();

            long unidadesDisponibles = elegibles.stream()
                .mapToLong(linea ->
                    restantes.get(linea.idLinea())
                )
                .sum();

            long cantidadGrupos =
                unidadesDisponibles
                    / oferta.cantidadRequerida();

            if (cantidadGrupos == 0) {
                continue;
            }

            int grupos = Math.toIntExact(cantidadGrupos);

            int unidadesBeneficiadas = Math.toIntExact(
                cantidadGrupos * oferta.cantidadRequerida()
            );

            List<GrupoPromocional> gruposCalculados =
                new ArrayList<>();

            BigDecimal subtotalPromocion = CERO;
            BigDecimal descuentoPromocion = CERO;
            BigDecimal totalPromocion = CERO;

            // Construye individualmente cada grupo promocional.
            for (int indice = 0; indice < grupos; indice++) {

                GrupoPromocional grupo = construirGrupo(
                    indice + 1,
                    oferta,
                    elegibles,
                    restantes
                );

                gruposCalculados.add(grupo);

                subtotalPromocion = subtotalPromocion.add(
                    grupo.subtotalOriginal()
                );

                descuentoPromocion = descuentoPromocion.add(
                    grupo.descuento()
                );

                totalPromocion = totalPromocion.add(
                    grupo.totalConDescuento()
                );
            }

            aplicaciones.add(
                new PromocionCalculada(
                    oferta.idPromocion(),
                    oferta.nombre(),
                    oferta.prioridad(),
                    oferta.cantidadRequerida(),
                    oferta.precioUnitario(),
                    oferta.precioPromocional(),
                    grupos,
                    unidadesBeneficiadas,
                    subtotalPromocion,
                    descuentoPromocion,
                    totalPromocion,
                    gruposCalculados
                )
            );

            descuentos = descuentos.add(
                descuentoPromocion
            );
        }

        BigDecimal total = subtotal.subtract(descuentos);

        if (descuentos.signum() < 0
                || total.signum() <= 0) {

            throw new IllegalStateException(
                "Los descuentos comerciales son inconsistentes"
            );
        }

        return new ResultadoPromociones(
            subtotal,
            descuentos,
            total,
            aplicaciones
        );
    }

    // CONSTRUCCIÓN DE GRUPOS

    // Selecciona las unidades de un grupo y conserva
    // las cantidades utilizadas de cada línea comercial.
    private GrupoPromocional construirGrupo(
            int numeroGrupo,
            Oferta oferta,
            List<LineaBase> elegibles,
            Map<Long, Integer> restantes) {

        int pendientes = oferta.cantidadRequerida();

        Map<LineaBase, Integer> utilizadas =
            new LinkedHashMap<>();

        for (LineaBase linea : elegibles) {

            if (pendientes == 0) {
                break;
            }

            int disponibles = restantes.get(
                linea.idLinea()
            );

            int tomar = Math.min(
                disponibles,
                pendientes
            );

            if (tomar == 0) {
                continue;
            }

            utilizadas.put(linea, tomar);

            // Las unidades utilizadas no podrán participar
            // nuevamente en otra promoción.
            restantes.put(
                linea.idLinea(),
                disponibles - tomar
            );

            pendientes -= tomar;
        }

        if (pendientes != 0) {

            throw new IllegalStateException(
                "No fue posible completar el grupo promocional"
            );
        }

        BigDecimal subtotal =
            oferta.precioUnitario().multiply(
                BigDecimal.valueOf(
                    oferta.cantidadRequerida()
                )
            );

        BigDecimal descuento =
            subtotal.subtract(
                oferta.precioPromocional()
            );

        List<AsignacionGrupo> asignaciones =
            distribuirDescuento(
                utilizadas,
                descuento,
                oferta.cantidadRequerida()
            );

        BigDecimal descuentoAsignado = asignaciones.stream()
            .map(AsignacionGrupo::descuentoAsignado)
            .reduce(CERO, BigDecimal::add);

        BigDecimal totalAsignado = asignaciones.stream()
            .map(AsignacionGrupo::totalConDescuento)
            .reduce(CERO, BigDecimal::add);

        // Verifica que el reparto conserve exactamente
        // el descuento y el precio final de la promoción.
        if (descuentoAsignado.compareTo(descuento) != 0
                || totalAsignado.compareTo(
                    oferta.precioPromocional()
                ) != 0) {

            throw new IllegalStateException(
                "El grupo promocional presenta diferencias"
            );
        }

        return new GrupoPromocional(
            numeroGrupo,
            oferta.cantidadRequerida(),
            subtotal,
            descuento,
            oferta.precioPromocional(),
            asignaciones
        );
    }

    // DISTRIBUCIÓN DE DESCUENTOS

    // Distribuye proporcionalmente el descuento del grupo.
    // Los pesos restantes se asignan mediante el método
    // del mayor residuo y un orden determinista.
    private List<AsignacionGrupo> distribuirDescuento(
            Map<LineaBase, Integer> utilizadas,
            BigDecimal descuento,
            int cantidadGrupo) {

        BigInteger pesos = descuento.toBigIntegerExact();

        BigInteger divisor =
            BigInteger.valueOf(cantidadGrupo);

        Map<LineaBase, BigInteger> importes =
            new HashMap<>();

        Map<LineaBase, BigInteger> residuos =
            new HashMap<>();

        BigInteger pendientes = pesos;

        for (var entrada : utilizadas.entrySet()) {

            LineaBase linea = entrada.getKey();

            BigInteger cantidad =
                BigInteger.valueOf(entrada.getValue());

            BigInteger[] division = pesos
                .multiply(cantidad)
                .divideAndRemainder(divisor);

            importes.put(linea, division[0]);

            residuos.put(linea, division[1]);

            pendientes = pendientes.subtract(
                division[0]
            );
        }

        // Resuelve los residuos iguales mediante el ID
        // del producto y el ID interno de la línea.
        var orden = Comparator
            .<LineaBase, BigInteger>comparing(
                residuos::get
            )
            .reversed()
            .thenComparing(LineaBase::idProducto)
            .thenComparing(LineaBase::idLinea);

        utilizadas.keySet()
            .stream()
            .sorted(orden)
            .limit(pendientes.longValueExact())
            .forEach(linea ->
                importes.merge(
                    linea,
                    BigInteger.ONE,
                    BigInteger::add
                )
            );

        List<AsignacionGrupo> resultado =
            new ArrayList<>();

        for (var entrada : utilizadas.entrySet()) {

            LineaBase linea = entrada.getKey();

            int cantidad = entrada.getValue();

            BigDecimal subtotal =
                linea.precioUnitario().multiply(
                    BigDecimal.valueOf(cantidad)
                );

            BigDecimal descuentoLinea =
                new BigDecimal(
                    importes.get(linea)
                ).setScale(2);

            BigDecimal total =
                subtotal.subtract(descuentoLinea);

            if (total.signum() < 0) {

                throw new IllegalStateException(
                    "El descuento supera el subtotal de la línea"
                );
            }

            resultado.add(
                new AsignacionGrupo(
                    linea.idLinea(),
                    linea.idProducto(),
                    cantidad,
                    linea.precioUnitario(),
                    subtotal,
                    descuentoLinea,
                    total
                )
            );
        }

        return List.copyOf(resultado);
    }

    // VALIDACIONES

    // Comprueba la identidad, cantidad y precio de cada línea.
    private void validarLineas(List<LineaBase> lineas) {

        if (lineas == null || lineas.isEmpty()) {

            throw new IllegalArgumentException(
                "La operación requiere productos"
            );
        }

        Set<Long> identificadores = new HashSet<>();

        for (LineaBase linea : lineas) {

            if (linea == null) {

                throw new IllegalArgumentException(
                    "Existe una línea comercial inválida"
                );
            }

            ReglasConfiguracion.identificador(
                linea.idLinea(),
                "Línea comercial"
            );

            ReglasConfiguracion.identificador(
                linea.idProducto(),
                "Producto"
            );

            ReglasConfiguracion.entero(
                linea.cantidad(),
                1,
                Integer.MAX_VALUE,
                "Cantidad"
            );

            ReglasConfiguracion.importe(
                linea.precioUnitario(),
                false,
                "Precio unitario"
            );

            if (!identificadores.add(linea.idLinea())) {

                throw new IllegalArgumentException(
                    "Existe un identificador de línea duplicado"
                );
            }

            if (linea.origenPrecio() == null) {

                throw new IllegalArgumentException(
                    "El origen del precio es obligatorio"
                );
            }
        }
    }

    // Comprueba las condiciones comerciales de una oferta.
    private void validarOferta(Oferta oferta) {

        Objects.requireNonNull(
            oferta,
            "La promoción es obligatoria"
        );

        ReglasConfiguracion.identificador(
            oferta.idPromocion(),
            "Promoción"
        );

        ReglasConfiguracion.entero(
            oferta.cantidadRequerida(),
            2,
            Integer.MAX_VALUE,
            "Cantidad requerida"
        );

        BigDecimal precioUnitario =
            ReglasConfiguracion.importe(
                oferta.precioUnitario(),
                false,
                "Precio base de la promoción"
            );

        BigDecimal precioPromocional =
            ReglasConfiguracion.importe(
                oferta.precioPromocional(),
                false,
                "Precio promocional"
            );

        BigDecimal subtotal = precioUnitario.multiply(
            BigDecimal.valueOf(
                oferta.cantidadRequerida()
            )
        );

        if (precioPromocional.compareTo(subtotal) >= 0) {

            throw new IllegalStateException(
                "La promoción no genera un descuento válido"
            );
        }

        if (oferta.productos() == null
                || oferta.productos().isEmpty()) {

            throw new IllegalStateException(
                "La promoción no contiene productos"
            );
        }
    }
}