package com.panclick.ventas.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.catalogo.model.Producto;
import com.panclick.catalogo.model.MovimientoInventario;
import com.panclick.catalogo.model.TipoMovimientoInventario;
import com.panclick.catalogo.repository.ProductoRepository;
import com.panclick.catalogo.repository.MovimientoInventarioRepository;
import com.panclick.catalogo.service.ActorCatalogo;

import com.panclick.configuracion.service.ReglasConfiguracion;
import com.panclick.usuarios.model.Usuario;

import com.panclick.ventas.dto.DatosAnulacionVenta;
import com.panclick.ventas.model.*;
import com.panclick.ventas.repository.*;

// Coordina las anulaciones comerciales autorizadas.
//
// Conserva los registros históricos de la venta,
// los pagos, las promociones y los comprobantes.
@Service
@PreAuthorize("hasRole('ADMINISTRADOR')")
public class AnulacionVentaService {

    // CONSTANTES

    private static final ZoneId ZONA_COLOMBIA =
        ZoneId.of("America/Bogota");

    // DEPENDENCIAS

    private final ActorCatalogo actores;

    private final VentaRepository ventas;

    private final ProductoRepository productos;

    private final MovimientoInventarioRepository movimientos;

    private final ComprobanteVentaRepository comprobantes;

    private final DevolucionVentaService devoluciones;

    private final HistorialVentaService historiales;

    private final EntityManager entidades;

    private final Clock reloj;

    // CONSTRUCTOR

    // Inyecta los componentes comerciales, financieros
    // y de inventario necesarios para la anulación.
    public AnulacionVentaService(
            ActorCatalogo actores,
            VentaRepository ventas,
            ProductoRepository productos,
            MovimientoInventarioRepository movimientos,
            ComprobanteVentaRepository comprobantes,
            DevolucionVentaService devoluciones,
            HistorialVentaService historiales,
            EntityManager entidades,
            Clock reloj) {

        this.actores = actores;
        this.ventas = ventas;
        this.productos = productos;
        this.movimientos = movimientos;
        this.comprobantes = comprobantes;
        this.devoluciones = devoluciones;
        this.historiales = historiales;
        this.entidades = entidades;
        this.reloj = reloj;
    }

    // ANULACIÓN COMERCIAL PRESENCIAL

    // Ejecuta todos los cambios dentro de una
    // transacción para conservar la consistencia.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DatosAnulacionVenta.Resultado anular(
            Long idVenta,
            DatosAnulacionVenta.Solicitud solicitud) {

        if (solicitud == null) {

            throw new IllegalArgumentException(
                "Los datos de anulación son obligatorios"
            );
        }

        Usuario responsable =
            actores.administrador(true);

        Long identificador =
            ReglasConfiguracion.identificador(
                idVenta,
                "Venta"
            );

        String motivo =
            ReglasConfiguracion.texto(
                solicitud.motivo(),
                1,
                500,
                "Motivo de anulación"
            );

        Venta venta =
            ventas.buscarPorIdConBloqueo(
                identificador
            )
            .orElseThrow(() ->
                new EntityNotFoundException(
                    "Venta no encontrada"
                )
            );

        validarVenta(
            venta,
            solicitud.tipoAnulacion()
        );

        Map<Long, Integer> recuperables =
            validarRecuperables(
                venta,
                solicitud.productosRecuperables()
            );

        LocalDateTime fechaAnulacion =
            ahora();

        if (fechaAnulacion.isBefore(
                venta.getFechaVenta())) {

            throw new IllegalStateException(
                "La fecha de anulación no puede "
                + "ser anterior a la venta"
            );
        }

        // Conserva la venta y modifica únicamente
        // su información administrativa de anulación.
        venta.setEstadoActual(
            EstadoVenta.ANULADA
        );

        venta.setUsuarioQueAnula(
            responsable
        );

        venta.setFechaAnulacion(
            fechaAnulacion
        );

        venta.setMotivoAnulacion(
            motivo
        );

        venta.setTipoAnulacion(
            solicitud.tipoAnulacion()
        );

        ventas.saveAndFlush(venta);

        // Genera las obligaciones pendientes sin
        // eliminar ni anular los pagos originales.
        devoluciones.generarPorAnulacion(
            venta,
            responsable,
            motivo
        );

        // Restituye exclusivamente las unidades
        // recuperables declaradas por el administrador.
        restituirInventario(
            venta,
            responsable,
            recuperables
        );

        boolean comprobanteAnulado =
            anularComprobante(
                venta,
                responsable,
                fechaAnulacion,
                motivo
            );

        // Conserva la transición histórica de la venta.
        historiales.registrarAnulacion(
            venta,
            responsable,
            motivo
        );

        entidades.flush();

        BigDecimal pendientes =
            devoluciones.totalPendiente(
                venta.getIdVenta()
            );

        BigDecimal realizadas =
            devoluciones.totalRealizado(
                venta.getIdVenta()
            );

        return new DatosAnulacionVenta.Resultado(
            venta.getIdVenta(),
            venta.getEstadoActual(),
            venta.getTipoAnulacion(),
            venta.getMotivoAnulacion(),
            responsable.getIdUsuario(),
            fechaAnulacion,
            venta.getTotalVenta(),
            pendientes,
            realizadas,
            comprobanteAnulado,
            solicitud.productosRecuperables()
        );
    }

    // VALIDACIÓN DE LA VENTA

    // Evita anulaciones repetidas y operaciones que
    // requieren procedimientos comerciales diferentes.
    // P-07. La corrección de una entrega errónea conserva el dinero y el inventario.
    // El servicio de estados ya bloqueó el pedido. Se bloquea venta antes de comprobante.
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void corregirEntrega(com.panclick.pedidos.model.Pedido pedido, String motivo) {
        Usuario responsable = actores.administrador(true);
        Venta referencia = ventas.findByPedidoConVentaRegistrada(pedido.getIdPedido())
            .orElseThrow(() -> new IllegalStateException("Falta la venta registrada del pedido"));
        Venta venta = ventas.buscarPorIdConBloqueo(referencia.getIdVenta()).orElseThrow();
        if (venta.getEstadoActual() != EstadoVenta.REGISTRADA) {
            throw new IllegalStateException("La venta ya fue anulada");
        }
        LocalDateTime fecha = ahora();
        venta.setUsuarioQueAnula(responsable);
        venta.setFechaAnulacion(fecha);
        venta.setTipoAnulacion(TipoAnulacionVenta.ERROR_DE_REGISTRO);
        venta.setMotivoAnulacion(motivo);
        venta.setEstadoActual(EstadoVenta.ANULADA);
        anularComprobante(venta, responsable, fecha, motivo);
        historiales.registrarAnulacion(venta, responsable, motivo);
    }

    private void validarVenta(
            Venta venta,
            TipoAnulacionVenta tipo) {

        if (tipo == null) {

            throw new IllegalArgumentException(
                "El tipo de anulación es obligatorio"
            );
        }

        if (venta.getEstadoActual()
                != EstadoVenta.REGISTRADA) {

            throw new IllegalStateException(
                "La venta ya no se encuentra registrada"
            );
        }

        if (venta.getTipoVenta()
                != TipoVenta.PRESENCIAL
                || venta.getPedido() != null) {

            throw new IllegalStateException(
                "Las ventas asociadas a pedidos "
                + "requieren una corrección coordinada"
            );
        }

        if (tipo
                != TipoAnulacionVenta.CANCELACION_COMERCIAL) {

            throw new IllegalStateException(
                "Este tipo de anulación requiere "
                + "un procedimiento de corrección "
                + "comercial específico"
            );
        }
    }

    // VALIDACIÓN DE PRODUCTOS RECUPERABLES

    // Comprueba que las cantidades solicitadas
    // no superen las unidades originalmente vendidas.
    private Map<Long, Integer> validarRecuperables(
            Venta venta,
            List<DatosAnulacionVenta.ProductoRecuperable>
                solicitudes) {

        if (solicitudes == null) {

            throw new IllegalArgumentException(
                "Debe indicar los productos recuperables"
            );
        }

        List<DetalleVenta> detalles =
            entidades.createQuery(
                """
                SELECT d
                FROM DetalleVenta d
                WHERE d.venta.idVenta = :idVenta
                """,
                DetalleVenta.class
            )
            .setParameter(
                "idVenta",
                venta.getIdVenta()
            )
            .getResultList();

        if (detalles.isEmpty()) {

            throw new IllegalStateException(
                "La venta no contiene detalles comerciales"
            );
        }

        Map<Long, Long> vendidos =
            new TreeMap<>();

        for (DetalleVenta detalle : detalles) {

            vendidos.merge(
                detalle.getProducto()
                    .getIdProducto(),

                detalle.getCantidadDeProductos()
                    .longValue(),

                Math::addExact
            );
        }

        Map<Long, Integer> recuperables =
            new TreeMap<>();

        for (var solicitud : solicitudes) {

            if (solicitud == null) {

                throw new IllegalArgumentException(
                    "El producto recuperable no es válido"
                );
            }

            Long idProducto =
                ReglasConfiguracion.identificador(
                    solicitud.idProducto(),
                    "Producto recuperable"
                );

            Integer cantidad =
                solicitud.cantidad();

            if (cantidad == null
                    || cantidad <= 0) {

                throw new IllegalArgumentException(
                    "La cantidad recuperable "
                    + "debe ser mayor que cero"
                );
            }

            Long cantidadVendida =
                vendidos.get(idProducto);

            if (cantidadVendida == null
                    || cantidad.longValue()
                        > cantidadVendida) {

                throw new IllegalArgumentException(
                    "La cantidad recuperable supera "
                    + "las unidades vendidas"
                );
            }

            if (recuperables.putIfAbsent(
                    idProducto,
                    cantidad) != null) {

                throw new IllegalArgumentException(
                    "No se permiten productos "
                    + "recuperables duplicados"
                );
            }
        }

        return recuperables;
    }

    // RESTITUCIÓN DE INVENTARIO

    // Bloquea los productos en orden ascendente
    // para reducir conflictos entre transacciones.
    private void restituirInventario(
            Venta venta,
            Usuario responsable,
            Map<Long, Integer> recuperables) {

        for (var entrada : recuperables.entrySet()) {

            Producto producto =
                productos.buscarPorIdConBloqueo(
                    entrada.getKey()
                )
                .orElseThrow(() ->
                    new EntityNotFoundException(
                        "Producto no encontrado"
                    )
                );

            int cantidad =
                entrada.getValue();

            int anterior =
                producto.getCantidadDisponible();

            long resultado =
                (long) anterior + cantidad;

            if (anterior < 0
                    || resultado > Integer.MAX_VALUE) {

                throw new IllegalStateException(
                    "La restitución supera "
                    + "el límite de inventario"
                );
            }

            producto.setCantidadDisponible(
                (int) resultado
            );

            registrarMovimiento(
                venta,
                producto,
                responsable,
                cantidad,
                anterior,
                (int) resultado
            );
        }
    }

    // MOVIMIENTOS DE INVENTARIO

    // Conserva la relación entre las unidades
    // restituidas y la venta que originó el movimiento.
    private void registrarMovimiento(
            Venta venta,
            Producto producto,
            Usuario responsable,
            int cantidad,
            int anterior,
            int resultado) {

        MovimientoInventario movimiento =
            new MovimientoInventario();

        movimiento.setProducto(producto);

        movimiento.setUsuarioResponsable(
            responsable
        );

        movimiento.setPedido(null);

        movimiento.setVenta(venta);

        movimiento.setTipoMovimiento(
            TipoMovimientoInventario.RESTITUCION_VENTA
        );

        movimiento.setCantidad(cantidad);

        movimiento.setCantidadAnterior(
            anterior
        );

        movimiento.setCantidadResultante(
            resultado
        );

        movimiento.setMotivo(
            "Restitución por anulación de la venta "
            + venta.getIdVenta()
        );

        movimientos.save(movimiento);
    }

    // ANULACIÓN DEL COMPROBANTE

    // Invalida el comprobante existente sin eliminar
    // su número, archivo PDF ni huella de integridad.
    private boolean anularComprobante(
            Venta venta,
            Usuario responsable,
            LocalDateTime fecha,
            String motivo) {

        var existente =
            comprobantes.findByVenta_IdVenta(
                venta.getIdVenta()
            );

        if (existente.isEmpty()) {

            return false;
        }

        ComprobanteVenta comprobante =
            comprobantes.buscarPorIdConBloqueo(
                existente.get().getIdComprobante()
            )
            .orElseThrow(() ->
                new EntityNotFoundException(
                    "Comprobante no encontrado"
                )
            );

        // Refresca el estado después del bloqueo, en el mismo orden venta → comprobante que la descarga.
        entidades.refresh(comprobante, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        if (comprobante.getEstadoActual()
                == EstadoComprobante.ANULADO) {

            throw new IllegalStateException(
                "El comprobante ya se encuentra anulado"
            );
        }

        comprobante.setEstadoActual(
            EstadoComprobante.ANULADO
        );

        comprobante.setUsuarioQueAnula(
            responsable
        );

        comprobante.setFechaAnulacion(
            fecha
        );

        comprobante.setMotivoAnulacion(
            motivo
        );

        comprobantes.save(comprobante);

        return true;
    }

    // FECHA Y HORA

    // Obtiene la fecha mediante el reloj centralizado
    // y la zona horaria oficial del proyecto.
    private LocalDateTime ahora() {

        return LocalDateTime.ofInstant(
            reloj.instant(),
            ZONA_COLOMBIA
        ).withNano(0);
    }
}
