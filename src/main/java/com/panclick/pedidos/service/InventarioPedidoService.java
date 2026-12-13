package com.panclick.pedidos.service;

import java.util.Map;
import java.util.TreeSet;

import jakarta.persistence.EntityNotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.catalogo.model.Producto;
import com.panclick.catalogo.model.MovimientoInventario;
import com.panclick.catalogo.model.TipoMovimientoInventario;

import com.panclick.catalogo.repository.ProductoRepository;
import com.panclick.catalogo.repository.MovimientoInventarioRepository;

import com.panclick.pedidos.model.Pedido;
import com.panclick.usuarios.model.Usuario;

// Gestiona las diferencias de inventario producidas
// por modificaciones y reaperturas de pedidos.
//
// Las operaciones deben formar parte de la transacción
// principal del pedido.
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class InventarioPedidoService {

    // DEPENDENCIAS

    private final ProductoRepository productos;

    private final MovimientoInventarioRepository movimientos;

    // CONSTRUCTOR

    public InventarioPedidoService(
            ProductoRepository productos,
            MovimientoInventarioRepository movimientos) {

        this.productos = productos;
        this.movimientos = movimientos;
    }

    // AJUSTE DE EXISTENCIAS

    // Compara las cantidades anteriormente descontadas
    // con las cantidades requeridas por el nuevo pedido.
    public void ajustar(
            Pedido pedido,
            Usuario responsable,
            Map<Long, Integer> anteriores,
            Map<Long, Integer> nuevas,
            String motivo) {

        if (pedido == null
                || responsable == null
                || anteriores == null
                || nuevas == null
                || motivo == null
                || motivo.isBlank()
                || motivo.length() > 500) {

            throw new IllegalArgumentException(
                "Los datos del ajuste son obligatorios"
            );
        }

        // Ordena los identificadores para mantener
        // un orden consistente de bloqueo.
        TreeSet<Long> identificadores = new TreeSet<>();

        identificadores.addAll(anteriores.keySet());
        identificadores.addAll(nuevas.keySet());

        for (Long idProducto : identificadores) {

            int anterior = anteriores.getOrDefault(
                idProducto,
                0
            );

            int nueva = nuevas.getOrDefault(
                idProducto,
                0
            );

            if (anterior < 0 || nueva < 0) {

                throw new IllegalArgumentException(
                    "Las cantidades no pueden ser negativas"
                );
            }

            long diferencia = (long) nueva - anterior;

            if (diferencia == 0) {
                continue;
            }

            Producto producto =
                productos.buscarPorIdConBloqueo(idProducto)
                    .orElseThrow(() ->
                        new EntityNotFoundException(
                            "Producto no encontrado"
                        )
                    );

            int existenciaAnterior =
                producto.getCantidadDisponible();

            long existenciaResultante =
                existenciaAnterior - diferencia;

            // Impide descontar unidades adicionales
            // de productos que no están disponibles.
            if (diferencia > 0
                    && (!Boolean.TRUE.equals(
                        producto.getEstaActivo())
                    || !Boolean.TRUE.equals(
                       producto.getCategoria().getActiva()))) {

                throw new IllegalStateException(
                    "El producto no está disponible: "
                    + producto.getNombre()
                );
            }

            // Evita existencias negativas y desbordamientos.
            if (existenciaResultante < 0
                    || existenciaResultante > Integer.MAX_VALUE) {

                throw new IllegalStateException(
                    "Existencias insuficientes "
                    + "o cantidad fuera del límite permitido"
                );
            }

            producto.setCantidadDisponible(
                (int) existenciaResultante
            );

            // Conserva la trazabilidad de cada ajuste.
            MovimientoInventario movimiento =
                new MovimientoInventario();

            movimiento.setPedido(pedido);

            movimiento.setProducto(producto);

            movimiento.setUsuarioResponsable(
                responsable
            );

            movimiento.setTipoMovimiento(
                diferencia > 0
                    ? TipoMovimientoInventario.SALIDA_PEDIDO
                    : TipoMovimientoInventario.RESTITUCION_PEDIDO
            );

            movimiento.setCantidad(
                Math.toIntExact(Math.abs(diferencia))
            );

            movimiento.setCantidadAnterior(
                existenciaAnterior
            );

            movimiento.setCantidadResultante(
                (int) existenciaResultante
            );

            movimiento.setMotivo(motivo);

            movimientos.save(movimiento);
        }
    }

    // DESCUENTO POR REAPERTURA

    // Un pedido cancelado debe recuperar las unidades
    // necesarias antes de volver al estado PENDIENTE.
    public void descontarPorReapertura(
            Pedido pedido,
            Usuario responsable,
            Map<Long, Integer> cantidades,
            String motivo) {

        ajustar(
            pedido,
            responsable,
            Map.of(),
            cantidades,
            motivo
        );
    }
}