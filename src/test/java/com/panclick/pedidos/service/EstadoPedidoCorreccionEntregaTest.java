package com.panclick.pedidos.service;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;

import com.panclick.catalogo.model.MovimientoInventario;
import com.panclick.catalogo.repository.MovimientoInventarioRepository;
import com.panclick.catalogo.repository.ProductoRepository;
import com.panclick.catalogo.service.ActorCatalogo;
import com.panclick.pedidos.dto.CambioPedido;
import com.panclick.pedidos.model.*;
import com.panclick.pedidos.repository.*;
import com.panclick.usuarios.model.Rol;
import com.panclick.usuarios.model.Usuario;
import com.panclick.ventas.model.Venta;
import com.panclick.ventas.model.EstadoVenta;
import com.panclick.ventas.repository.VentaRepository;
import com.panclick.ventas.service.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// Verifica DC-16 en la capa de servicio con dobles, sin contexto Spring ni MySQL.
class EstadoPedidoCorreccionEntregaTest {

    private ActorCatalogo actores;
    private PedidoRepository pedidos;
    private DetallePedidoRepository detalles;
    private HistorialEstadoPedidoRepository historiales;
    private ProductoRepository productos;
    private MovimientoInventarioRepository movimientos;
    private VentaRepository ventas;
    private SaldoPedidoService saldos;
    private DevolucionPedidoService devoluciones;
    private VentaPedidoService ventasPedido;
    private AnulacionVentaService anulaciones;
    private EstadoPedidoService servicio;
    private Pedido pedido;
    private Usuario responsable;

    @BeforeEach
    void preparar() {
        SecurityContextHolder.clearContext();
        actores = mock(ActorCatalogo.class);
        pedidos = mock(PedidoRepository.class);
        detalles = mock(DetallePedidoRepository.class);
        historiales = mock(HistorialEstadoPedidoRepository.class);
        productos = mock(ProductoRepository.class);
        movimientos = mock(MovimientoInventarioRepository.class);
        ventas = mock(VentaRepository.class);
        saldos = mock(SaldoPedidoService.class);
        devoluciones = mock(DevolucionPedidoService.class);
        ventasPedido = mock(VentaPedidoService.class);
        anulaciones = mock(AnulacionVentaService.class);
        servicio = new EstadoPedidoService(actores, pedidos, detalles,
            historiales, productos, movimientos, ventas, saldos, devoluciones,
            ventasPedido, anulaciones,
            Clock.fixed(Instant.parse("2026-12-12T18:00:00Z"), ZoneId.of("UTC")));

        responsable = usuario("ADMINISTRADOR", 4L);
        when(actores.participantePedidos(true)).thenReturn(responsable);
        pedido = new Pedido();
        pedido.setIdPedido(71L);
        pedido.setEstadoActual(EstadoPedido.ENTREGADO);
        pedido.setFechaEntregaReal(java.time.LocalDateTime.of(2026, 12, 12, 10, 0));
        when(pedidos.buscarPorIdConBloqueo(71L)).thenReturn(Optional.of(pedido));
        when(saldos.tieneAbonoConfirmado(pedido)).thenReturn(true);
    }

    // Recogida solo vuelve a PREPARADO y ejecuta la anulación coordinada.
    @Test
    void recogidaCorrigeEntregadoAPreparadoSinAjustarInventario() {
        pedido.setModalidadEntrega(ModalidadEntrega.RECOGIDA);
        var resultado = servicio.cambiar(71L,
            new CambioPedido.Transicion(EstadoPedido.PREPARADO, "Entrega registrada por error"));
        assertEquals(EstadoPedido.PREPARADO, resultado.estado());
        assertNull(pedido.getFechaEntregaReal());
        verify(anulaciones).corregirEntrega(pedido, "Entrega registrada por error");
        verifyNoInteractions(productos, movimientos, devoluciones, ventasPedido);
        verify(saldos, never()).permiteEntrega(pedido);
        verify(historiales).save(any());
    }

    // Domicilio solo vuelve a EN_CAMINO y conserva los movimientos existentes.
    @Test
    void domicilioCorrigeEntregadoAEnCaminoSinAjustarInventario() {
        pedido.setModalidadEntrega(ModalidadEntrega.DOMICILIO);
        var resultado = servicio.cambiar(71L,
            new CambioPedido.Transicion(EstadoPedido.EN_CAMINO, "Corregir registro de entrega"));
        assertEquals(EstadoPedido.EN_CAMINO, resultado.estado());
        verify(anulaciones).corregirEntrega(pedido, "Corregir registro de entrega");
        verifyNoInteractions(productos, movimientos, devoluciones, ventasPedido);
    }

    @Test
    void rechazaDestinoNoAprobadoParaLaModalidad() {
        pedido.setModalidadEntrega(ModalidadEntrega.RECOGIDA);
        assertThrows(IllegalArgumentException.class, () -> servicio.cambiar(71L,
            new CambioPedido.Transicion(EstadoPedido.EN_PREPARACION, "Motivo suficiente")));
        pedido.setModalidadEntrega(ModalidadEntrega.DOMICILIO);
        assertThrows(IllegalArgumentException.class, () -> servicio.cambiar(71L,
            new CambioPedido.Transicion(EstadoPedido.PREPARADO, "Motivo suficiente")));
        verifyNoInteractions(anulaciones, productos, movimientos, ventasPedido);
    }

    @Test
    void vendedorNoPuedeCorregirPedidoEntregado() {
        responsable = usuario("VENDEDOR", 5L);
        pedido.setUsuarioResponsable(responsable);
        pedido.setModalidadEntrega(ModalidadEntrega.RECOGIDA);
        when(actores.participantePedidos(true)).thenReturn(responsable);
        assertThrows(AccessDeniedException.class, () -> servicio.cambiar(71L,
            new CambioPedido.Transicion(EstadoPedido.PREPARADO, "Motivo suficiente")));
        verifyNoInteractions(anulaciones, ventasPedido, productos, movimientos);
    }

    @Test
    void clientePropietarioTampocoPuedeCorregirEntrega() {
        responsable = usuario("CLIENTE", 8L);
        Usuario clientePedido = usuario("CLIENTE", 8L);
        pedido.setUsuario(clientePedido);
        pedido.setModalidadEntrega(ModalidadEntrega.RECOGIDA);
        when(actores.participantePedidos(true)).thenReturn(responsable);
        assertThrows(AccessDeniedException.class, () -> servicio.cambiar(71L,
            new CambioPedido.Transicion(EstadoPedido.PREPARADO, "Motivo suficiente")));
        verifyNoInteractions(anulaciones, ventasPedido, productos, movimientos);
    }

    @Test
    void exigeJustificacionAdministrativa() {
        pedido.setModalidadEntrega(ModalidadEntrega.DOMICILIO);
        assertThrows(IllegalArgumentException.class, () -> servicio.cambiar(71L,
            new CambioPedido.Transicion(EstadoPedido.EN_CAMINO, " ")));
        verifyNoInteractions(anulaciones, productos, movimientos);
    }

    @Test
    void propagaFalloDeAnulacionSinCambiarElEstadoEnMemoria() {
        pedido.setModalidadEntrega(ModalidadEntrega.RECOGIDA);
        doThrow(new IllegalStateException("Comprobante no disponible"))
            .when(anulaciones).corregirEntrega(pedido, "Corrección válida");
        assertThrows(IllegalStateException.class, () -> servicio.cambiar(71L,
            new CambioPedido.Transicion(EstadoPedido.PREPARADO, "Corrección válida")));
        assertEquals(EstadoPedido.ENTREGADO, pedido.getEstadoActual());
        verify(historiales, never()).save(any());
    }

    // Al volver a entregar se exige saldo completo y se solicita venta sustitutiva.
    @Test
    void nuevaEntregaVerificaSaldoYGeneraVentaSustitutiva() {
        pedido.setModalidadEntrega(ModalidadEntrega.DOMICILIO);
        pedido.setEstadoActual(EstadoPedido.EN_CAMINO);
        Venta anterior = new Venta();
        anterior.setIdVenta(85L);
        anterior.setEstadoActual(EstadoVenta.ANULADA);
        anterior.setMotivoAnulacion("Corrección administrativa");
        when(saldos.permiteEntrega(pedido)).thenReturn(true);
        when(ventas.findByPedido_IdPedidoOrderByFechaVentaDesc(71L))
            .thenReturn(java.util.List.of(anterior));

        var resultado = servicio.cambiar(71L,
            new CambioPedido.Transicion(EstadoPedido.ENTREGADO, null));

        assertEquals(EstadoPedido.ENTREGADO, resultado.estado());
        assertNotNull(pedido.getFechaEntregaReal());
        verify(saldos).permiteEntrega(pedido);
        verify(ventasPedido).generarSustitucion(71L, 85L,
            "Corrección administrativa");
        verifyNoInteractions(productos, movimientos, devoluciones, anulaciones);
    }

    private Usuario usuario(String rolNombre, Long id) {
        Rol rol = new Rol();
        rol.setNombre(rolNombre);
        Usuario usuario = new Usuario();
        usuario.setIdUsuario(id);
        usuario.setRol(rol);
        return usuario;
    }
}
