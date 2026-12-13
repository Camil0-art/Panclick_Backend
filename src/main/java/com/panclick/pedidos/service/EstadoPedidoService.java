package com.panclick.pedidos.service;

import java.time.*;
import java.util.*;

import jakarta.persistence.EntityNotFoundException;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.catalogo.model.*;
import com.panclick.catalogo.repository.*;
import com.panclick.catalogo.service.ActorCatalogo;
import com.panclick.configuracion.service.ReglasConfiguracion;

import com.panclick.pedidos.dto.CambioPedido;
import com.panclick.pedidos.model.*;
import com.panclick.pedidos.repository.*;

import com.panclick.usuarios.model.Usuario;

import com.panclick.ventas.model.EstadoPago;
import com.panclick.ventas.model.Venta;
import com.panclick.ventas.repository.VentaRepository;
import com.panclick.ventas.service.*;

// Gestiona las transiciones y cancelaciones de pedidos.
//
// Mantiene la consistencia entre los estados del pedido,
// los pagos, las devoluciones, el inventario y las ventas.
//
// Todas las operaciones participan en una misma transacción.
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class EstadoPedidoService {

    // CONSTANTES

    private static final List<EstadoPedido> ESTADOS_OPERATIVOS =
        List.of(
            EstadoPedido.EN_PREPARACION,
            EstadoPedido.PREPARADO,
            EstadoPedido.EN_CAMINO,
            EstadoPedido.ENTREGADO
        );

    // DEPENDENCIAS

    private final ActorCatalogo actores;

    private final PedidoRepository pedidos;

    private final DetallePedidoRepository detalles;

    private final HistorialEstadoPedidoRepository historiales;

    private final ProductoRepository productos;

    private final MovimientoInventarioRepository movimientos;

    private final VentaRepository ventas;

    private final SaldoPedidoService saldos;

    private final DevolucionPedidoService devoluciones;

    private final VentaPedidoService ventasPedido;

    private final AnulacionVentaService anulaciones;

    private final Clock reloj;

    // CONSTRUCTOR

    // Inyecta los componentes necesarios para gestionar
    // los estados y las consecuencias de cada operación.
    public EstadoPedidoService(
            ActorCatalogo actores,
            PedidoRepository pedidos,
            DetallePedidoRepository detalles,
            HistorialEstadoPedidoRepository historiales,
            ProductoRepository productos,
            MovimientoInventarioRepository movimientos,
            VentaRepository ventas,
            SaldoPedidoService saldos,
            DevolucionPedidoService devoluciones,
            VentaPedidoService ventasPedido,
            AnulacionVentaService anulaciones,
            Clock reloj) {

        this.actores = actores;
        this.pedidos = pedidos;
        this.detalles = detalles;
        this.historiales = historiales;
        this.productos = productos;
        this.movimientos = movimientos;
        this.ventas = ventas;
        this.saldos = saldos;
        this.devoluciones = devoluciones;
        this.ventasPedido = ventasPedido;
        this.anulaciones = anulaciones;
        this.reloj = reloj;
    }

    // TRANSICIONES DE ESTADO

    // Permite al personal autorizado actualizar
    // el estado operativo de un pedido.
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR')")
    public CambioPedido.Resultado cambiar(
            Long id,
            CambioPedido.Transicion datos) {

        Usuario actor =
            actores.participantePedidos(true);

        Pedido pedido =
            bloquearAutorizado(id, actor);

        if (datos == null || datos.destino() == null) {

            throw new IllegalArgumentException(
                "Falta el estado solicitado"
            );
        }

        EstadoPedido destino =
            datos.destino();

        EstadoPedido anterior =
            pedido.getEstadoActual();

        // DC-16 limita la corrección de una entrega errónea
        // al administrador y al estado operativo de su modalidad.
        if (anterior == EstadoPedido.ENTREGADO) {
            if (!"ADMINISTRADOR".equals(actor.getRol().getNombre())) {
                throw new AccessDeniedException(
                    "Solo el administrador puede corregir una entrega"
                );
            }

            EstadoPedido destinoCorrectivo =
                estadoCorrectivo(pedido.getModalidadEntrega());

            if (destino != destinoCorrectivo) {
                throw new IllegalArgumentException(
                    "El estado correctivo no corresponde a la modalidad del pedido"
                );
            }

            motivoAdministrativo(actor, datos.motivo());
        }

        // Las cancelaciones utilizan una operación
        // independiente con sus propias validaciones.
        if (destino == anterior
                || destino == EstadoPedido.CANCELADO
                || anterior == EstadoPedido.CANCELADO) {

            throw new IllegalStateException(
                "El cambio requiere otra operación "
                + "o ya fue aplicado"
            );
        }

        // El estado EN_CAMINO solamente corresponde
        // a pedidos con modalidad de domicilio.
        if (destino == EstadoPedido.EN_CAMINO
                && pedido.getModalidadEntrega()
                    != ModalidadEntrega.DOMICILIO) {

            throw new IllegalArgumentException(
                "En camino requiere entrega a domicilio"
            );
        }

        boolean ordinario =
            destino == siguiente(
                anterior,
                pedido.getModalidadEntrega()
            );

        // Las transiciones excepcionales requieren
        // autorización administrativa y justificación.
        String motivo = ordinario

            ? ReglasConfiguracion.textoOpcional(
                datos.motivo(),
                500,
                "Motivo"
            )

            : motivoAdministrativo(
                actor,
                datos.motivo()
            );

        // Impide avanzar operativamente un pedido
        // que no tenga un abono confirmado.
        if (destino != EstadoPedido.PENDIENTE
                && !saldos.tieneAbonoConfirmado(pedido)) {

            throw new IllegalStateException(
                "Se requiere un abono confirmado"
            );
        }

        // La entrega requiere el pago completo
        // y la resolución de devoluciones pendientes.
        if (destino == EstadoPedido.ENTREGADO
                && !saldos.permiteEntrega(pedido)) {

            throw new IllegalStateException(
                "La entrega requiere pago completo "
                + "y devoluciones resueltas"
            );
        }

        // Corrige una entrega registrada por error
        // conservando el historial de la venta anterior.
        if (anterior == EstadoPedido.ENTREGADO) {

            anulaciones.corregirEntrega(
                pedido,
                motivo
            );

            pedido.setFechaEntregaReal(null);
        }

        // Registra el inicio real de preparación.
        // Los saltos administrativos no generan
        // fechas ficticias de preparación.
        if (destino != EstadoPedido.PENDIENTE
                && pedido.getFechaInicioPreparacion() == null) {

            if (destino == EstadoPedido.EN_PREPARACION) {

                pedido.setFechaInicioPreparacion(
                    ahora()
                );
            }
        }

        pedido.setEstadoActual(destino);

        // Genera automáticamente la venta correspondiente
        // cuando el pedido se entrega correctamente.
        if (destino == EstadoPedido.ENTREGADO) {

            pedido.setFechaEntregaReal(
                ahora()
            );

            List<Venta> anteriores =
                ventas.findByPedido_IdPedidoOrderByFechaVentaDesc(
                    id
                );

            if (anteriores.isEmpty()) {

                ventasPedido.generar(id);

            } else {

                // Identifica la última venta registrada
                // para conservar la cadena de sustituciones.
                Venta ultima = anteriores.stream()
                    .max(
                        Comparator.comparing(
                            Venta::getIdVenta
                        )
                    )
                    .orElseThrow();

                ventasPedido.generarSustitucion(
                    id,
                    ultima.getIdVenta(),
                    ultima.getMotivoAnulacion()
                );
            }
        }

        TipoCambioEstadoPedido tipo = ordinario

            ? TipoCambioEstadoPedido.TRANSICION_ORDINARIA

            : TipoCambioEstadoPedido.TRANSICION_EXCEPCIONAL;

        if (anterior == EstadoPedido.ENTREGADO) {

            tipo = TipoCambioEstadoPedido.CORRECCION;
        }

        return registrar(
            pedido,
            actor,
            anterior,
            tipo,
            motivo
        );
    }

    // CANCELACIÓN DE PEDIDOS

    // Permite cancelar pedidos autorizados.
    //
    // DC14: el cliente puede cancelar su propio pedido
    // pendiente aunque existan abonos confirmados.
    //
    // El dinero recibido genera obligaciones de devolución,
    // pero no se registra como dinero efectivamente devuelto.
    @PreAuthorize(
        "hasAnyRole('CLIENTE','VENDEDOR','ADMINISTRADOR')"
    )
    public CambioPedido.Resultado cancelar(
            Long id,
            CambioPedido.Cancelacion datos) {

        Usuario actor =
            actores.participantePedidos(true);

        Pedido pedido =
            bloquearAutorizado(id, actor);

        EstadoPedido anterior =
            pedido.getEstadoActual();

        // Impide cancelar nuevamente un pedido
        // o cancelar directamente un pedido entregado.
        if (anterior == EstadoPedido.CANCELADO
                || anterior == EstadoPedido.ENTREGADO) {

            throw new IllegalStateException(
                "El estado no admite cancelación directa"
            );
        }

        if (datos == null) {

            throw new IllegalArgumentException(
                "Faltan los datos de cancelación"
            );
        }

        String motivo = ReglasConfiguracion.texto(
            datos.motivo(),
            1,
            500,
            "Motivo de cancelación"
        );

        // Comprueba si el pedido inició anteriormente
        // alguna actividad de preparación o entrega.
        boolean iniciado =
            anterior != EstadoPedido.PENDIENTE

            || pedido.getFechaInicioPreparacion() != null

            || historiales.existsByPedido_IdPedidoAndEstadoNuevoIn(
                id,
                ESTADOS_OPERATIVOS
            );

        // Después de iniciar la preparación solamente
        // el administrador puede autorizar la cancelación.
        if (iniciado) {

            motivoAdministrativo(actor, motivo);

            if (datos.recuperables() == null) {

                throw new IllegalArgumentException(
                    "Indique las unidades recuperables"
                );
            }

            // Si el pedido salió a domicilio, debe
            // comprobarse el retorno de los productos.
            if (historiales.existsByPedido_IdPedidoAndEstadoNuevoIn(
                    id,
                    List.of(EstadoPedido.EN_CAMINO)
                )
                && !Boolean.TRUE.equals(
                    datos.retornoVerificado()
                )) {

                throw new IllegalArgumentException(
                    "Verifique el retorno del pedido enviado"
                );
            }
        }

        // Recupera la situación financiera del pedido.
        var saldo = saldos.calcular(pedido);

        // Conserva la restricción existente sobre pagos
        // registrados que todavía no han sido confirmados.
        if (saldo.totalPagosPendientes().signum() != 0) {

            throw new IllegalStateException(
                "Existen pagos sin confirmar"
            );
        }

        // DC14: se elimina la restricción que impedía
        // cancelar al cliente cuando existían abonos.
        //
        // Las obligaciones económicas se registrarán
        // automáticamente después de cancelar el pedido.

        Map<Long, Integer> vendidas =
            new TreeMap<>();

        // DT04: solamente se recuperan los detalles
        // que pertenecen a la composición vigente.
        //
        // Los detalles invalidados permanecen como
        // evidencia histórica y no restituyen inventario.
        List<DetallePedido> detallesVigentes =
            detalles.buscarVigentesConBloqueo(id);

        if (detallesVigentes.isEmpty()) {

            throw new IllegalStateException(
                "El pedido no tiene detalles vigentes"
            );
        }

        for (DetallePedido detalle : detallesVigentes) {

            vendidas.merge(
                detalle.getProducto().getIdProducto(),
                detalle.getCantidadDeProductos(),
                Math::addExact
            );
        }

        // Antes de preparar deben restituirse
        // todas las unidades vigentes del pedido.
        if (!iniciado
                && datos.recuperables() != null
                && !vendidas.equals(
                    datos.recuperables()
                )) {

            throw new IllegalArgumentException(
                "Antes de preparar se restituyen "
                + "todas las unidades"
            );
        }

        // Después de preparar solamente se restituyen
        // las unidades verificadas como recuperables.
        restituir(
            pedido,
            actor,
            iniciado
                ? datos.recuperables()
                : vendidas,
            vendidas
        );

        // Registra la cancelación comercial.
        pedido.setEstadoActual(
            EstadoPedido.CANCELADO
        );

        pedido.setFechaCancelacion(
            ahora()
        );

        pedido.setMotivoCancelacion(
            motivo
        );

        // Mantiene la consistencia entre el estado
        // cancelado y la situación financiera.
        if (saldo.valorNetoRecibido().signum() > 0) {

            pedido.setEstadoPago(
                EstadoPago.DEVOLUCION_PENDIENTE
            );

        } else if (
                saldo.totalPagosConfirmados().signum() > 0) {

            pedido.setEstadoPago(
                EstadoPago.DEVUELTO
            );

        } else {

            pedido.setEstadoPago(
                EstadoPago.CANCELADO
            );
        }

        // DC14: genera las obligaciones pendientes
        // utilizando los pagos originales confirmados.
        //
        // El servicio de devoluciones conserva al usuario
        // autenticado como responsable del registro inicial.
        if (saldo.valorNetoRecibido().compareTo(
                saldo.totalDevolucionesPendientes()) > 0) {

            devoluciones.conciliarCancelacion(
                pedido,
                motivo
            );
        }

        // Actualiza el estado financiero definitivo
        // después de registrar las obligaciones.
        saldos.actualizarEstado(pedido);

        // Conserva el responsable real de la cancelación.
        return registrar(
            pedido,
            actor,
            anterior,
            TipoCambioEstadoPedido.CANCELACION,
            motivo
        );
    }

    // CONTROL DE ACCESO

    // Bloquea el pedido y comprueba que el usuario
    // autenticado tenga autorización para gestionarlo.
    private Pedido bloquearAutorizado(
            Long id,
            Usuario actor) {

        Pedido pedido =
            pedidos.buscarPorIdConBloqueo(
                ReglasConfiguracion.identificador(
                    id,
                    "Pedido"
                )
            )
            .orElseThrow(() ->
                new EntityNotFoundException(
                    "Pedido no encontrado"
                )
            );

        boolean autorizado =
            switch (actor.getRol().getNombre()) {

                case "ADMINISTRADOR" -> true;

                case "VENDEDOR" ->

                    pedido.getUsuarioResponsable() != null

                    && actor.getIdUsuario().equals(
                        pedido.getUsuarioResponsable()
                            .getIdUsuario()
                    );

                case "CLIENTE" ->

                    actor.getIdUsuario().equals(
                        pedido.getUsuario().getIdUsuario()
                    );

                default -> false;
            };

        if (!autorizado) {

            throw new EntityNotFoundException(
                "Pedido no encontrado"
            );
        }

        return pedido;
    }

    // JUSTIFICACIÓN ADMINISTRATIVA

    // Restringe las operaciones excepcionales
    // al administrador del sistema.
    private String motivoAdministrativo(
            Usuario actor,
            String motivo) {

        if (!"ADMINISTRADOR".equals(
                actor.getRol().getNombre())) {

            throw new AccessDeniedException(
                "Acceso denegado"
            );
        }

        return ReglasConfiguracion.texto(
            motivo,
            1,
            500,
            "Justificación administrativa"
        );
    }

    // FLUJO ORDINARIO

    // Determina el siguiente estado permitido
    // según el estado y la modalidad de entrega.
    private EstadoPedido siguiente(
            EstadoPedido estado,
            ModalidadEntrega modalidad) {

        return switch (estado) {

            case PENDIENTE ->
                EstadoPedido.EN_PREPARACION;

            case EN_PREPARACION ->
                EstadoPedido.PREPARADO;

            case PREPARADO ->

                modalidad == ModalidadEntrega.DOMICILIO

                    ? EstadoPedido.EN_CAMINO

                    : EstadoPedido.ENTREGADO;

            case EN_CAMINO ->
                EstadoPedido.ENTREGADO;

            default -> null;
        };
    }

    // Determina el único estado al que puede volver un pedido
    // entregado durante una corrección administrativa.
    private EstadoPedido estadoCorrectivo(
            ModalidadEntrega modalidad) {

        return switch (modalidad) {
            case RECOGIDA -> EstadoPedido.PREPARADO;
            case DOMICILIO -> EstadoPedido.EN_CAMINO;
        };
    }

    // RESTITUCIÓN DE INVENTARIO

    // Restituye únicamente las cantidades autorizadas
    // de los detalles vigentes del pedido.
    //
    // Los productos se bloquean en orden ascendente
    // para reducir conflictos entre transacciones.
    private void restituir(
            Pedido pedido,
            Usuario actor,
            Map<Long, Integer> recuperables,
            Map<Long, Integer> vendidas) {

        for (var entrada :
                new TreeMap<>(recuperables).entrySet()) {

            Integer cantidad =
                entrada.getValue();

            // Impide restituir unidades inexistentes,
            // negativas o superiores a las adquiridas.
            if (cantidad == null
                    || cantidad <= 0
                    || cantidad > vendidas.getOrDefault(
                        entrada.getKey(),
                        0
                    )) {

                throw new IllegalArgumentException(
                    "Cantidad recuperable inválida"
                );
            }

            Producto producto =
                productos.buscarPorIdConBloqueo(
                    entrada.getKey()
                )
                .orElseThrow();

            int anterior =
                producto.getCantidadDisponible();

            // Impide desbordamientos en la cantidad
            // disponible del producto.
            int nuevo = Math.addExact(
                anterior,
                cantidad
            );

            producto.setCantidadDisponible(
                nuevo
            );

            // Registra la restitución vinculada
            // al pedido y al responsable real.
            MovimientoInventario mov =
                new MovimientoInventario();

            mov.setPedido(pedido);

            mov.setUsuarioResponsable(actor);

            mov.setProducto(producto);

            mov.setTipoMovimiento(
                TipoMovimientoInventario.RESTITUCION_PEDIDO
            );

            mov.setCantidad(cantidad);

            mov.setCantidadAnterior(anterior);

            mov.setCantidadResultante(nuevo);

            mov.setMotivo(
                "Restitución por cancelación del pedido"
            );

            movimientos.save(mov);
        }
    }

    // HISTORIAL DE ESTADOS

    // Conserva el estado anterior, el nuevo estado,
    // el responsable y la justificación de la operación.
    private CambioPedido.Resultado registrar(
            Pedido pedido,
            Usuario actor,
            EstadoPedido anterior,
            TipoCambioEstadoPedido tipo,
            String motivo) {

        HistorialEstadoPedido historial =
            new HistorialEstadoPedido();

        historial.setPedido(pedido);

        historial.setUsuarioResponsable(actor);

        historial.setRolResponsable(
            RolResponsablePedido.valueOf(
                actor.getRol().getNombre()
            )
        );

        historial.setEstadoAnterior(anterior);

        historial.setEstadoNuevo(
            pedido.getEstadoActual()
        );

        historial.setTipoCambio(tipo);

        historial.setMotivo(motivo);

        historiales.save(historial);

        return new CambioPedido.Resultado(
            pedido.getIdPedido(),
            pedido.getEstadoActual()
        );
    }

    // FECHA Y HORA

    // Utiliza el reloj centralizado de la aplicación
    // con la zona horaria correspondiente a Colombia.
    private LocalDateTime ahora() {

        return LocalDateTime.ofInstant(
            reloj.instant(),
            ZoneId.of("America/Bogota")
        ).withNano(0);
    }
}
