package com.panclick.pedidos.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import com.panclick.catalogo.model.Producto;
import com.panclick.catalogo.service.ActorCatalogo;
import com.panclick.configuracion.model.FranjaEntrega;
import com.panclick.configuracion.service.EntregaService;
import com.panclick.pedidos.dto.DatosReaperturaPedido;
import com.panclick.pedidos.model.*;
import com.panclick.pedidos.repository.*;
import com.panclick.usuarios.model.Rol;
import com.panclick.usuarios.model.Usuario;
import com.panclick.ventas.dto.DatosPago;
import com.panclick.ventas.model.*;
import com.panclick.ventas.repository.DevolucionRepository;
import com.panclick.ventas.service.SaldoPedidoService;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

// Prueba la orquestación de reapertura con dependencias simuladas, sin Spring ni MySQL.
class ReaperturaPedidoServiceTest {

    private ActorCatalogo actores;
    private PedidoRepository pedidos;
    private DetallePedidoRepository detalles;
    private HistorialEstadoPedidoRepository historiales;
    private DevolucionRepository devoluciones;
    private InventarioPedidoService inventario;
    private EntregaService entregas;
    private SaldoPedidoService saldos;
    private ReaperturaPedidoService servicio;
    private Pedido pedido;
    private Usuario administrador;
    private DatosReaperturaPedido.Solicitud solicitud;

    @BeforeEach
    void preparar() {
        actores = mock(ActorCatalogo.class);
        pedidos = mock(PedidoRepository.class);
        detalles = mock(DetallePedidoRepository.class);
        historiales = mock(HistorialEstadoPedidoRepository.class);
        devoluciones = mock(DevolucionRepository.class);
        inventario = mock(InventarioPedidoService.class);
        entregas = mock(EntregaService.class);
        saldos = mock(SaldoPedidoService.class);
        servicio = new ReaperturaPedidoService(actores, pedidos, detalles,
            historiales, devoluciones, inventario, entregas, saldos,
            Clock.system(ZoneId.of("America/Bogota")));

        administrador = new Usuario();
        administrador.setIdUsuario(3L);
        Rol rol = new Rol();
        rol.setNombre("ADMINISTRADOR");
        administrador.setRol(rol);
        when(actores.administrador(true)).thenReturn(administrador);

        pedido = new Pedido();
        pedido.setIdPedido(22L);
        pedido.setEstadoActual(EstadoPedido.CANCELADO);
        pedido.setModalidadEntrega(ModalidadEntrega.RECOGIDA);
        pedido.setFechaEntrega(LocalDate.of(2027, 1, 15));
        pedido.setNombreReceptor("Cliente de prueba");
        pedido.setTelefonoReceptor("3001234567");
        pedido.setSubtotalProductos(new BigDecimal("10000.00"));
        pedido.setTotalDescuentos(BigDecimal.ZERO);
        pedido.setTotalPedido(new BigDecimal("10000.00"));
        FranjaEntrega franja = new FranjaEntrega();
        franja.setIdFranjaEntrega(5L);
        pedido.setFranjaEntrega(franja);
        when(pedidos.buscarPorIdConBloqueo(22L)).thenReturn(Optional.of(pedido));
        when(devoluciones.existsByPedido_IdPedidoAndEstadoActual(22L, EstadoDevolucion.REALIZADA)).thenReturn(false);
        when(devoluciones.existsByPedido_IdPedidoAndEstadoActual(22L, EstadoDevolucion.PENDIENTE)).thenReturn(false);

        HistorialEstadoPedido inicial = new HistorialEstadoPedido();
        inicial.setEstadoAnterior(null);
        inicial.setEstadoNuevo(EstadoPedido.PENDIENTE);
        HistorialEstadoPedido cancelacion = new HistorialEstadoPedido();
        cancelacion.setEstadoAnterior(EstadoPedido.PENDIENTE);
        cancelacion.setEstadoNuevo(EstadoPedido.CANCELADO);
        cancelacion.setTipoCambio(TipoCambioEstadoPedido.CANCELACION);
        when(historiales.findByPedido_IdPedidoOrderByFechaCambioAscIdHistorialEstadoAsc(22L))
            .thenReturn(List.of(inicial, cancelacion));

        Producto producto = new Producto();
        producto.setIdProducto(8L);
        DetallePedido detalle = new DetallePedido();
        detalle.setProducto(producto);
        detalle.setCantidadDeProductos(2);
        when(detalles.buscarVigentesConBloqueo(22L)).thenReturn(List.of(detalle));
        when(saldos.actualizarEstado(pedido)).thenReturn(new DatosPago.Saldo(
            22L, new BigDecimal("10000.00"), BigDecimal.ZERO,
            BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
            BigDecimal.ZERO, new BigDecimal("10000.00"), BigDecimal.ZERO,
            EstadoPago.PENDIENTE));
        solicitud = new DatosReaperturaPedido.Solicitud("Corrección administrativa", true);
    }

    // Comprueba la ruta segura para la cancelación PENDIENTE → CANCELADO.
    @Test
    void reabrePedidoPendienteCanceladoTrasRevalidarRecursos() {
        var resultado = servicio.reabrir(22L, solicitud);
        assertEquals(EstadoPedido.PENDIENTE, pedido.getEstadoActual());
        assertEquals(EstadoPedido.CANCELADO, resultado.estadoAnterior());
        verify(entregas).confirmar(any(), eq(new BigDecimal("10000.00")));
        verify(inventario).descontarPorReapertura(eq(pedido), eq(administrador),
            eq(java.util.Map.of(8L, 2)), eq("Corrección administrativa"));
        verify(historiales).saveAndFlush(any(HistorialEstadoPedido.class));
    }

    // Las devoluciones ya ejecutadas impiden reactivar obligaciones comerciales cerradas.
    @Test
    void bloqueaReaperturaConDevolucionRealizadaAntesDeAfectarInventario() {
        when(devoluciones.existsByPedido_IdPedidoAndEstadoActual(22L, EstadoDevolucion.REALIZADA)).thenReturn(true);
        assertThrows(IllegalStateException.class, () -> servicio.reabrir(22L, solicitud));
        verifyNoInteractions(inventario, entregas);
    }

    @Test
    void bloqueaReaperturaMientrasHayDevolucionPendiente() {
        when(devoluciones.existsByPedido_IdPedidoAndEstadoActual(22L, EstadoDevolucion.PENDIENTE)).thenReturn(true);
        assertThrows(IllegalStateException.class, () -> servicio.reabrir(22L, solicitud));
        verifyNoInteractions(inventario, entregas);
    }

    @Test
    void rechazaReaperturaSinJustificacion() {
        var datos = new DatosReaperturaPedido.Solicitud(" ", true);
        assertThrows(IllegalArgumentException.class, () -> servicio.reabrir(22L, datos));
        verifyNoInteractions(pedidos, inventario, entregas);
    }

    @Test
    void exigeAdministradorAntesDeConsultarElPedido() {
        when(actores.administrador(true)).thenThrow(new AccessDeniedException("Acceso denegado"));
        assertThrows(AccessDeniedException.class, () -> servicio.reabrir(22L, solicitud));
        verifyNoInteractions(pedidos, inventario, entregas);
    }

    @Test
    void vencimientoOCupoLlenoImpidenLaNuevaReservaYDejanPedidoCancelado() {
        doThrow(new IllegalStateException("La franja ya no está disponible"))
            .when(entregas).confirmar(any(), any());
        assertThrows(IllegalStateException.class, () -> servicio.reabrir(22L, solicitud));
        assertEquals(EstadoPedido.CANCELADO, pedido.getEstadoActual());
        verifyNoInteractions(inventario);
    }

    @Test
    void rechazaUnaSegundaReaperturaTrasCambiarElEstado() {
        servicio.reabrir(22L, solicitud);
        assertThrows(IllegalStateException.class, () -> servicio.reabrir(22L, solicitud));
        verify(inventario, times(1)).descontarPorReapertura(
            eq(pedido), eq(administrador), eq(java.util.Map.of(8L, 2)),
            eq("Corrección administrativa"));
    }

    // Una cancelación posterior a preparación crea una reserva nueva sujeta al inventario disponible.
    @Test
    void permiteReabrirCancelacionPosteriorAPreparacionConNuevaReserva() {
        HistorialEstadoPedido preparacion = new HistorialEstadoPedido();
        preparacion.setEstadoAnterior(EstadoPedido.PENDIENTE);
        preparacion.setEstadoNuevo(EstadoPedido.EN_PREPARACION);
        HistorialEstadoPedido cancelacion = new HistorialEstadoPedido();
        cancelacion.setEstadoAnterior(EstadoPedido.EN_PREPARACION);
        cancelacion.setEstadoNuevo(EstadoPedido.CANCELADO);
        cancelacion.setTipoCambio(TipoCambioEstadoPedido.CANCELACION);
        when(historiales.findByPedido_IdPedidoOrderByFechaCambioAscIdHistorialEstadoAsc(22L))
            .thenReturn(List.of(preparacion, cancelacion));
        var resultado = servicio.reabrir(22L, solicitud);
        assertEquals(EstadoPedido.CANCELADO, resultado.estadoAnterior());
        verify(inventario).descontarPorReapertura(eq(pedido), eq(administrador),
            eq(java.util.Map.of(8L, 2)), eq("Corrección administrativa"));
        verify(entregas).confirmar(any(), any());
    }

    @Test
    void permiteReabrirCancelacionDesdePreparadoConNuevaReserva() {
        HistorialEstadoPedido preparacion = new HistorialEstadoPedido();
        preparacion.setEstadoAnterior(EstadoPedido.EN_PREPARACION);
        preparacion.setEstadoNuevo(EstadoPedido.PREPARADO);
        HistorialEstadoPedido cancelacion = new HistorialEstadoPedido();
        cancelacion.setEstadoAnterior(EstadoPedido.PREPARADO);
        cancelacion.setEstadoNuevo(EstadoPedido.CANCELADO);
        cancelacion.setTipoCambio(TipoCambioEstadoPedido.CANCELACION);
        when(historiales.findByPedido_IdPedidoOrderByFechaCambioAscIdHistorialEstadoAsc(22L))
            .thenReturn(List.of(preparacion, cancelacion));

        servicio.reabrir(22L, solicitud);

        assertEquals(EstadoPedido.PENDIENTE, pedido.getEstadoActual());
        verify(inventario).descontarPorReapertura(eq(pedido), eq(administrador),
            eq(java.util.Map.of(8L, 2)), eq("Corrección administrativa"));
    }

    @Test
    void permiteReabrirCancelacionDesdeEnCaminoConNuevaReserva() {
        HistorialEstadoPedido preparacion = new HistorialEstadoPedido();
        preparacion.setEstadoAnterior(EstadoPedido.PREPARADO);
        preparacion.setEstadoNuevo(EstadoPedido.EN_CAMINO);
        HistorialEstadoPedido cancelacion = new HistorialEstadoPedido();
        cancelacion.setEstadoAnterior(EstadoPedido.EN_CAMINO);
        cancelacion.setEstadoNuevo(EstadoPedido.CANCELADO);
        cancelacion.setTipoCambio(TipoCambioEstadoPedido.CANCELACION);
        when(historiales.findByPedido_IdPedidoOrderByFechaCambioAscIdHistorialEstadoAsc(22L))
            .thenReturn(List.of(preparacion, cancelacion));

        servicio.reabrir(22L, solicitud);

        assertEquals(EstadoPedido.PENDIENTE, pedido.getEstadoActual());
        verify(inventario).descontarPorReapertura(eq(pedido), eq(administrador),
            eq(java.util.Map.of(8L, 2)), eq("Corrección administrativa"));
    }

    @Test
    void inventarioInsuficienteNoReactivaElPedido() {
        doThrow(new IllegalStateException("Existencias insuficientes"))
            .when(inventario).descontarPorReapertura(any(), any(), anyMap(), anyString());

        assertThrows(IllegalStateException.class,
            () -> servicio.reabrir(22L, solicitud));

        assertEquals(EstadoPedido.CANCELADO, pedido.getEstadoActual());
        verify(entregas).confirmar(any(), any());
    }
}
