package com.panclick.pedidos.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.TreeMap;

import jakarta.persistence.EntityNotFoundException;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.catalogo.service.ActorCatalogo;
import com.panclick.configuracion.dto.DatosEntrega;
import com.panclick.configuracion.service.EntregaService;
import com.panclick.pedidos.dto.DatosReaperturaPedido;
import com.panclick.pedidos.model.*;
import com.panclick.pedidos.repository.*;
import com.panclick.usuarios.model.Usuario;
import com.panclick.ventas.dto.DatosPago;
import com.panclick.ventas.model.*;
import com.panclick.ventas.repository.DevolucionRepository;
import com.panclick.ventas.service.SaldoPedidoService;

// Reabre pedidos cancelados de forma administrativa con
// validaciones transaccionales de inventario, entrega y finanzas.
@Service
public class ReaperturaPedidoService {

    // DEPENDENCIAS
    private final ActorCatalogo actores;
    private final PedidoRepository pedidos;
    private final DetallePedidoRepository detalles;
    private final HistorialEstadoPedidoRepository historiales;
    private final DevolucionRepository devoluciones;
    private final InventarioPedidoService inventario;
    private final EntregaService entregas;
    private final SaldoPedidoService saldos;
    private final Clock reloj;

    // CONSTRUCTOR
    public ReaperturaPedidoService(ActorCatalogo actores,
            PedidoRepository pedidos, DetallePedidoRepository detalles,
            HistorialEstadoPedidoRepository historiales,
            DevolucionRepository devoluciones,
            InventarioPedidoService inventario, EntregaService entregas,
            SaldoPedidoService saldos, Clock reloj) {
        this.actores = actores;
        this.pedidos = pedidos;
        this.detalles = detalles;
        this.historiales = historiales;
        this.devoluciones = devoluciones;
        this.inventario = inventario;
        this.entregas = entregas;
        this.saldos = saldos;
        this.reloj = reloj;
    }

    // REAPERTURA ADMINISTRATIVA
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DatosReaperturaPedido.Resultado reabrir(Long idPedido,
            DatosReaperturaPedido.Solicitud solicitud) {
        Usuario actor = actores.administrador(true);
        if (solicitud == null || !Boolean.TRUE.equals(solicitud.confirmaReapertura())
                || solicitud.motivo() == null || solicitud.motivo().isBlank())
            throw new IllegalArgumentException("La justificación de reapertura es obligatoria");
        Pedido pedido = pedidos.buscarPorIdConBloqueo(idPedido).orElseThrow(
            () -> new EntityNotFoundException("Pedido no encontrado"));
        if (pedido.getEstadoActual() != EstadoPedido.CANCELADO)
            throw new IllegalStateException("Solo se pueden reabrir pedidos cancelados");
        if (devoluciones.existsByPedido_IdPedidoAndEstadoActual(idPedido, EstadoDevolucion.REALIZADA)
                || devoluciones.existsByPedido_IdPedidoAndEstadoActual(idPedido, EstadoDevolucion.PENDIENTE))
            throw new IllegalStateException("El pedido tiene devoluciones realizadas o pendientes");

        // El historial debe confirmar que la última operación dejó el pedido
        // cancelado. La reapertura genera una nueva reserva íntegra desde el
        // inventario actual; por eso solo se descuenta lo que está disponible.
        var historia = historiales.findByPedido_IdPedidoOrderByFechaCambioAscIdHistorialEstadoAsc(idPedido);
        if (historia.size() < 2 || historia.get(historia.size() - 1).getEstadoNuevo() != EstadoPedido.CANCELADO
                || historia.get(historia.size() - 1).getTipoCambio() != TipoCambioEstadoPedido.CANCELACION)
            throw new IllegalStateException("El historial no confirma una cancelación válida");

        var lineas = detalles.buscarVigentesConBloqueo(idPedido);
        if (lineas.isEmpty()) throw new IllegalStateException("El pedido no conserva detalles vigentes");
        Map<Long, Integer> cantidades = new TreeMap<>();
        for (DetallePedido linea : lineas)
            cantidades.merge(linea.getProducto().getIdProducto(), linea.getCantidadDeProductos(), Math::addExact);

        // Se vuelve a validar franja, cierres, anticipación, cupo y mínimo
        // bajo los bloqueos comerciales que utiliza la confirmación.
        var seleccion = new DatosEntrega.Seleccion(pedido.getModalidadEntrega(),
            pedido.getFranjaEntrega().getIdFranjaEntrega(), pedido.getFechaEntrega(),
            pedido.getNombreReceptor(), pedido.getTelefonoReceptor(), pedido.getMunicipio(),
            pedido.getBarrio(), pedido.getDireccion(), pedido.getReferenciasEntrega());
        entregas.confirmar(seleccion,
            pedido.getSubtotalProductos().subtract(pedido.getTotalDescuentos()));

        inventario.descontarPorReapertura(pedido, actor, cantidades,
            solicitud.motivo().strip());
        EstadoPedido anterior = pedido.getEstadoActual();
        pedido.setEstadoActual(EstadoPedido.PENDIENTE);
        pedido.setFechaCancelacion(null);
        pedido.setMotivoCancelacion(null);
        DatosPago.Saldo saldo = saldos.actualizarEstado(pedido);

        HistorialEstadoPedido historial = new HistorialEstadoPedido();
        historial.setPedido(pedido);
        historial.setUsuarioResponsable(actor);
        historial.setRolResponsable(RolResponsablePedido.ADMINISTRADOR);
        historial.setEstadoAnterior(anterior);
        historial.setEstadoNuevo(EstadoPedido.PENDIENTE);
        historial.setTipoCambio(TipoCambioEstadoPedido.REAPERTURA);
        historial.setMotivo(solicitud.motivo().strip());
        historiales.saveAndFlush(historial);

        return new DatosReaperturaPedido.Resultado(idPedido, anterior,
            pedido.getEstadoActual(), saldo.estadoPago(), pedido.getTotalPedido(),
            saldo.valorNetoRecibido(), saldo.saldoPendiente(),
            saldo.totalDevolucionesPendientes(), LocalDateTime.now(reloj));
    }
}
