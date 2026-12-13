package com.panclick.ventas.service;

import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.panclick.catalogo.model.MovimientoInventario;
import com.panclick.catalogo.model.Producto;
import com.panclick.catalogo.model.TipoMovimientoInventario;

import com.panclick.catalogo.repository.MovimientoInventarioRepository;
import com.panclick.catalogo.repository.ProductoRepository;

import com.panclick.catalogo.service.ActorCatalogo;
import com.panclick.configuracion.service.ReglasConfiguracion;

import com.panclick.usuarios.model.Usuario;

import com.panclick.ventas.model.EstadoVenta;
import com.panclick.ventas.model.TipoVenta;
import com.panclick.ventas.model.Venta;

// Gestiona los movimientos de inventario generados
// por las ventas presenciales de Panclick.
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class InventarioVentaService {

    // DEPENDENCIAS

    private final ActorCatalogo actores;
    private final ProductoRepository productos;
    private final MovimientoInventarioRepository movimientos;
    private final EntityManager entidades;

    // CONSTRUCTOR

    // Inyecta los componentes utilizados para actualizar
    // existencias y conservar su trazabilidad.
    public InventarioVentaService(
            ActorCatalogo actores,
            ProductoRepository productos,
            MovimientoInventarioRepository movimientos,
            EntityManager entidades) {

        this.actores = actores;
        this.productos = productos;
        this.movimientos = movimientos;
        this.entidades = entidades;
    }

    // DESCUENTO DE INVENTARIO

    // Descuenta las unidades correspondientes a una venta
    // presencial y registra los movimientos generados.
    public void descontar(
            Venta venta,
            Map<Long, Integer> cantidades) {

        verificarTransaccion();

        Usuario responsable =
            actores.participantePedidos(true);

        verificarVenta(
            venta,
            responsable
        );

        if (cantidades == null || cantidades.isEmpty()) {

            throw new IllegalArgumentException(
                "La venta debe contener productos"
            );
        }

        // Recupera las cantidades persistidas en los detalles.
        // Evita descontar cantidades diferentes a las vendidas.
        Map<Long, Integer> cantidadesPersistidas =
            consultarCantidades(venta);

        if (!cantidadesPersistidas.equals(cantidades)) {

            throw new IllegalStateException(
                "Las cantidades no coinciden "
                + "con los detalles de la venta"
            );
        }

        verificarMovimientosPrevios(venta);

        // Mantiene el orden ascendente de los productos
        // durante la adquisición de bloqueos.
        Map<Long, Integer> ordenadas =
            new TreeMap<>(cantidadesPersistidas);

        for (var entrada : ordenadas.entrySet()) {

            Long idProducto =
                ReglasConfiguracion.identificador(
                    entrada.getKey(),
                    "Producto"
                );

            int cantidad =
                ReglasConfiguracion.entero(
                    entrada.getValue(),
                    1,
                    Integer.MAX_VALUE,
                    "Cantidad vendida"
                );

            Producto producto =
                productos.buscarPorIdConBloqueo(
                    idProducto
                ).orElseThrow(() ->
                    new EntityNotFoundException(
                        "Producto no encontrado"
                    )
                );

            descontarProducto(
                venta,
                producto,
                responsable,
                cantidad
            );
        }

        entidades.flush();
    }

    // ACTUALIZACIÓN DE EXISTENCIAS

    // Comprueba la disponibilidad del producto y
    // registra el saldo anterior y el saldo resultante.
    private void descontarProducto(
            Venta venta,
            Producto producto,
            Usuario responsable,
            int cantidad) {

        if (!Boolean.TRUE.equals(
                producto.getEstaActivo())

                || producto.getCategoria() == null

                || !Boolean.TRUE.equals(
                    producto.getCategoria()
                        .getActiva())) {

            throw new IllegalStateException(
                "El producto no está disponible para la venta"
            );
        }

        int cantidadAnterior =
            producto.getCantidadDisponible();

        if (cantidadAnterior < cantidad) {

            throw new IllegalStateException(
                "No existen suficientes unidades "
                + "para completar la venta"
            );
        }

        int cantidadResultante =
            cantidadAnterior - cantidad;

        producto.setCantidadDisponible(
            cantidadResultante
        );

        productos.save(producto);

        registrarMovimiento(
            venta,
            producto,
            responsable,
            cantidad,
            cantidadAnterior,
            cantidadResultante
        );
    }

    // MOVIMIENTOS DE INVENTARIO

    // Conserva la relación entre la salida de productos
    // y la venta presencial que la originó.
    private void registrarMovimiento(
            Venta venta,
            Producto producto,
            Usuario responsable,
            int cantidad,
            int cantidadAnterior,
            int cantidadResultante) {

        MovimientoInventario movimiento =
            new MovimientoInventario();

        movimiento.setProducto(producto);

        movimiento.setUsuarioResponsable(
            responsable
        );

        movimiento.setPedido(null);

        movimiento.setVenta(venta);

        movimiento.setTipoMovimiento(
            TipoMovimientoInventario.SALIDA_VENTA_PRESENCIAL
        );

        movimiento.setCantidad(
            cantidad
        );

        movimiento.setCantidadAnterior(
            cantidadAnterior
        );

        movimiento.setCantidadResultante(
            cantidadResultante
        );

        movimiento.setMotivo(
            "Salida por venta presencial "
            + venta.getIdVenta()
        );

        movimientos.saveAndFlush(movimiento);
    }

    // CONSULTA DE CANTIDADES

    // Recupera las cantidades realmente registradas
    // en los detalles de la venta.
    private Map<Long, Integer> consultarCantidades(
            Venta venta) {

        var detalles = entidades.createQuery(
            """
            SELECT d
            FROM DetalleVenta d
            WHERE d.venta.idVenta = :idVenta
            """,
            com.panclick.ventas.model.DetalleVenta.class
        )
        .setParameter(
            "idVenta",
            venta.getIdVenta()
        )
        .getResultList();

        Map<Long, Integer> cantidades =
            new TreeMap<>();

        for (var detalle : detalles) {

            cantidades.merge(
                detalle.getProducto().getIdProducto(),
                detalle.getCantidadDeProductos(),
                Math::addExact
            );
        }

        return cantidades;
    }

    // CONTROL DE MOVIMIENTOS DUPLICADOS

    // Impide descontar nuevamente las existencias
    // de una venta que ya generó movimientos.
    private void verificarMovimientosPrevios(
            Venta venta) {

        Long cantidad = entidades.createQuery(
            """
            SELECT COUNT(m)
            FROM MovimientoInventario m
            WHERE m.venta.idVenta = :idVenta
              AND m.tipoMovimiento = :tipo
            """,
            Long.class
        )
        .setParameter(
            "idVenta",
            venta.getIdVenta()
        )
        .setParameter(
            "tipo",
            TipoMovimientoInventario.SALIDA_VENTA_PRESENCIAL
        )
        .getSingleResult();

        if (cantidad > 0) {

            throw new IllegalStateException(
                "La venta ya generó movimientos de inventario"
            );
        }
    }

    // VALIDACIÓN DE LA VENTA

    // Comprueba que la venta corresponda a una operación
    // presencial válida y al responsable autenticado.
    private void verificarVenta(
            Venta venta,
            Usuario responsable) {

        if (venta == null
                || venta.getIdVenta() == null
                || !entidades.contains(venta)
                || venta.getTipoVenta()
                    != TipoVenta.PRESENCIAL
                || venta.getEstadoActual()
                    != EstadoVenta.REGISTRADA
                || venta.getPedido() != null) {

            throw new IllegalStateException(
                "La venta presencial no es válida"
            );
        }

        String rol =
            responsable.getRol().getNombre();

        if (!"ADMINISTRADOR".equals(rol)
                && !"VENDEDOR".equals(rol)) {

            throw new IllegalStateException(
                "El usuario no tiene autorización comercial"
            );
        }

        if (venta.getUsuarioResponsable() == null
                || !Objects.equals(
                    venta.getUsuarioResponsable()
                        .getIdUsuario(),
                    responsable.getIdUsuario())) {

            throw new IllegalStateException(
                "El responsable no corresponde a la venta"
            );
        }
    }

    // VALIDACIÓN TRANSACCIONAL

    // Impide modificar las existencias fuera de
    // la transacción principal de la venta.
    private void verificarTransaccion() {

        if (!TransactionSynchronizationManager
                    .isActualTransactionActive()

                || TransactionSynchronizationManager
                    .isCurrentTransactionReadOnly()

                || !Objects.equals(
                    TransactionSynchronizationManager
                        .getCurrentTransactionIsolationLevel(),
                    java.sql.Connection
                        .TRANSACTION_READ_COMMITTED)) {

            throw new IllegalStateException(
                "El descuento de inventario requiere una "
                + "transacción de escritura READ_COMMITTED"
            );
        }
    }
}
