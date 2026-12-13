package com.panclick.pedidos.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.pedidos.dto.DatosModificacionPedido.*;
import com.panclick.pedidos.model.DetallePedido;
import com.panclick.pedidos.model.EstadoPedido;
import com.panclick.pedidos.model.Pedido;
import com.panclick.pedidos.repository.DetallePedidoRepository;

// Valida las cantidades solicitadas para modificar
// un pedido y conserva la identidad de sus líneas históricas.
//
// No modifica el pedido, el inventario ni los pagos.
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class CalculoModificacionPedidoService {

    // DEPENDENCIAS

    private final DetallePedidoRepository detalles;

    // CONSTRUCTOR

    public CalculoModificacionPedidoService(
            DetallePedidoRepository detalles) {

        this.detalles = detalles;
    }

    // CONTRATOS INTERNOS

    // Representa una línea histórica y la cantidad
    // que el cliente desea conservar.
    public record LineaConservada(

        DetallePedido detalle,

        Integer cantidad

    ) {
    }

    // Contiene las cantidades anteriores y las solicitadas.
    // Permite calcular posteriormente las diferencias
    // de inventario sin descontar dos veces las existencias.
    public record ModificacionValidada(

        List<LineaConservada> conservadas,

        Map<Long, Integer> adicionales,

        Map<Long, Integer> cantidadesAnteriores,

        Map<Long, Integer> cantidadesNuevas

    ) {
    }

    // VALIDACIÓN DE LA MODIFICACIÓN

    public ModificacionValidada validar(
            Pedido pedido,
            Solicitud solicitud) {

        if (pedido == null
                || pedido.getIdPedido() == null
                || solicitud == null
                || solicitud.existentes() == null
                || solicitud.adicionales() == null) {

            throw new IllegalArgumentException(
                "La solicitud de modificación está incompleta"
            );
        }

        // Solamente se pueden modificar pedidos pendientes.
        if (pedido.getEstadoActual()
                != EstadoPedido.PENDIENTE) {

            throw new IllegalStateException(
                "Solamente se pueden modificar "
                + "pedidos pendientes"
            );
        }

        if (solicitud.motivo() == null
                || solicitud.motivo().isBlank()
                || solicitud.motivo().length() > 500) {

            throw new IllegalArgumentException(
                "El motivo de modificación no es válido"
            );
        }

        // Recupera exclusivamente las líneas vigentes.
        List<DetallePedido> vigentes =
            detalles
                .findByPedido_IdPedidoAndEstaVigenteTrueOrderByIdDetallePedidoAsc(
                    pedido.getIdPedido()
                );

        if (vigentes.isEmpty()) {

            throw new IllegalStateException(
                "El pedido no tiene detalles vigentes"
            );
        }

        Map<Long, DetallePedido> porIdentificador =
            new HashMap<>();

        Map<Long, Integer> anteriores =
            new HashMap<>();

        Map<Long, Integer> nuevas =
            new HashMap<>();

        Map<Long, Integer> adicionales =
            new HashMap<>();

        List<LineaConservada> conservadas =
            new ArrayList<>();

        Set<Long> procesadas =
            new HashSet<>();

        // Consolida las cantidades originalmente
        // descontadas del inventario.
        for (DetallePedido detalle : vigentes) {

            porIdentificador.put(
                detalle.getIdDetallePedido(),
                detalle
            );

            acumular(

                anteriores,

                detalle.getProducto().getIdProducto(),

                detalle.getCantidadDeProductos()
            );
        }

        // Valida cada línea histórica individualmente.
        for (LineaExistente linea :
                solicitud.existentes()) {

            if (linea == null
                    || linea.idDetallePedido() == null
                    || linea.cantidadConservada() == null
                    || linea.cantidadConservada() < 0) {

                throw new IllegalArgumentException(
                    "La línea histórica no es válida"
                );
            }

            // Impide procesar dos veces la misma línea.
            if (!procesadas.add(
                    linea.idDetallePedido())) {

                throw new IllegalArgumentException(
                    "Existen líneas históricas duplicadas"
                );
            }

            DetallePedido detalle =
                porIdentificador.get(
                    linea.idDetallePedido()
                );

            // Impide modificar líneas de otros pedidos
            // o detalles que ya fueron invalidados.
            if (detalle == null) {

                throw new IllegalArgumentException(
                    "La línea no pertenece "
                    + "a los detalles vigentes del pedido"
                );
            }

            int cantidad =
                linea.cantidadConservada();

            // Las unidades adicionales deben registrarse
            // por separado para utilizar el precio vigente.
            if (cantidad >
                    detalle.getCantidadDeProductos()) {

                throw new IllegalArgumentException(
                    "Las unidades adicionales deben "
                    + "solicitarse por separado"
                );
            }

            // Una cantidad de cero retira completamente
            // la línea del nuevo cálculo comercial.
            if (cantidad == 0) {
                continue;
            }

            conservadas.add(

                new LineaConservada(
                    detalle,
                    cantidad
                )
            );

            acumular(

                nuevas,

                detalle.getProducto().getIdProducto(),

                cantidad
            );
        }

        // Exige una decisión explícita para cada línea.
        // Evita retirar productos por una omisión accidental.
        if (procesadas.size() != vigentes.size()) {

            throw new IllegalArgumentException(
                "Debe indicar la cantidad que desea "
                + "conservar de cada línea vigente"
            );
        }

        // Valida los productos adicionales.
        for (ProductoAdicional adicional :
                solicitud.adicionales()) {

            if (adicional == null
                    || adicional.idProducto() == null
                    || adicional.idProducto() <= 0
                    || adicional.cantidad() == null
                    || adicional.cantidad() <= 0) {

                throw new IllegalArgumentException(
                    "El producto adicional no es válido"
                );
            }

            if (adicionales.containsKey(
                    adicional.idProducto())) {

                throw new IllegalArgumentException(
                    "Existen productos adicionales duplicados"
                );
            }

            adicionales.put(

                adicional.idProducto(),

                adicional.cantidad()
            );

            acumular(

                nuevas,

                adicional.idProducto(),

                adicional.cantidad()
            );
        }

        // Un pedido no puede quedar completamente vacío.
        // Para retirar todos los productos debe cancelarse.
        if (nuevas.isEmpty()) {

            throw new IllegalArgumentException(
                "El pedido debe conservar "
                + "al menos un producto"
            );
        }

        return new ModificacionValidada(

            List.copyOf(conservadas),

            Map.copyOf(adicionales),

            Map.copyOf(anteriores),

            Map.copyOf(nuevas)
        );
    }

    // ACUMULACIÓN SEGURA DE CANTIDADES

    // Consolida unidades de un mismo producto,
    // incluso cuando existen varias líneas históricas
    // con precios diferentes.
    private void acumular(
            Map<Long, Integer> cantidades,
            Long idProducto,
            Integer cantidad) {

        if (idProducto == null
                || idProducto <= 0
                || cantidad == null
                || cantidad <= 0) {

            throw new IllegalArgumentException(
                "La cantidad del producto no es válida"
            );
        }

        long acumulada =

            (long) cantidades.getOrDefault(
                idProducto,
                0
            )

            + cantidad;

        // Evita desbordar el tipo INT de MySQL.
        if (acumulada > Integer.MAX_VALUE) {

            throw new IllegalArgumentException(
                "La cantidad supera el límite permitido"
            );
        }

        cantidades.put(

            idProducto,

            (int) acumulada
        );
    }
}