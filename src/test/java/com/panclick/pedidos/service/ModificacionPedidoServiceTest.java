package com.panclick.pedidos.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import jakarta.persistence.EntityManager;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.panclick.catalogo.model.Categoria;
import com.panclick.catalogo.model.Producto;
import com.panclick.catalogo.service.ActorCatalogo;
import com.panclick.configuracion.dto.DatosTributarios;
import com.panclick.configuracion.model.*;
import com.panclick.pedidos.dto.DatosComercialesPedido.*;
import com.panclick.pedidos.dto.DatosModificacionPedido.*;
import com.panclick.pedidos.model.*;
import com.panclick.pedidos.repository.*;
import com.panclick.usuarios.model.Rol;
import com.panclick.usuarios.model.Usuario;
import com.panclick.ventas.dto.DatosPago;
import com.panclick.ventas.model.EstadoPago;
import com.panclick.ventas.service.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

// Prueba autorización, aceptación de DC-13 y conciliación de DC-14 con dobles, sin MySQL.
class ModificacionPedidoServiceTest {

    private ActorCatalogo actores;
    private PedidoRepository pedidos;
    private DetallePedidoRepository detalles;
    private CalculoModificacionPedidoService validador;
    private CalculoComercialPedidoService calculo;
    private CotizacionModificacionService cotizaciones;
    private InventarioPedidoService inventario;
    private SaldoPedidoService saldos;
    private DevolucionPedidoService devoluciones;
    private HistorialModificacionPedidoRepository historiales;
    private PromocionAplicadaPedidoRepository promociones;
    private PersistenciaPedidoService persistencia;
    private EntityManager entidades;
    private ModificacionPedidoService servicio;
    private Pedido pedido;
    private DetallePedido detalle;
    private Usuario cliente;
    private Usuario vendedor;
    private Solicitud solicitud;
    private ResultadoComercial comercial;
    private HttpServletRequest request;

    @BeforeEach
    void preparar() {
        actores = mock(ActorCatalogo.class);
        pedidos = mock(PedidoRepository.class);
        detalles = mock(DetallePedidoRepository.class);
        validador = mock(CalculoModificacionPedidoService.class);
        calculo = mock(CalculoComercialPedidoService.class);
        cotizaciones = new CotizacionModificacionService(
            Clock.fixed(Instant.parse("2026-12-12T18:00:00Z"), ZoneId.of("UTC")));
        inventario = mock(InventarioPedidoService.class);
        saldos = mock(SaldoPedidoService.class);
        devoluciones = mock(DevolucionPedidoService.class);
        historiales = mock(HistorialModificacionPedidoRepository.class);
        promociones = mock(PromocionAplicadaPedidoRepository.class);
        persistencia = mock(PersistenciaPedidoService.class);
        entidades = mock(EntityManager.class);
        servicio = new ModificacionPedidoService(actores, pedidos, detalles,
            validador, calculo, cotizaciones, inventario, saldos, devoluciones,
            historiales, promociones, persistencia, entidades,
            Clock.fixed(Instant.parse("2026-12-12T18:00:00Z"), ZoneId.of("UTC")));

        cliente = usuario("CLIENTE", 7L);
        vendedor = usuario("VENDEDOR", 9L);
        pedido = new Pedido();
        pedido.setIdPedido(44L);
        pedido.setUsuario(cliente);
        pedido.setUsuarioResponsable(vendedor);
        pedido.setEstadoActual(EstadoPedido.PENDIENTE);
        pedido.setTotalPedido(new BigDecimal("2000.00"));
        pedido.setSubtotalProductos(new BigDecimal("2000.00"));
        pedido.setTotalDescuentos(BigDecimal.ZERO);
        pedido.setTarifaEntrega(BigDecimal.ZERO);
        pedido.setConfiguracionEntrega(new ConfiguracionEntrega());
        pedido.getConfiguracionEntrega().setValorMinimoPedido(BigDecimal.ZERO);
        pedido.setConfiguracionTributariaEntrega(new ConfiguracionTributaria());

        Producto producto = new Producto();
        producto.setIdProducto(5L);
        Categoria categoria = new Categoria();
        categoria.setIdCategoria(2L);
        ConfiguracionTributaria tributo = new ConfiguracionTributaria();
        tributo.setIdConfiguracionTributaria(1L);
        detalle = new DetallePedido();
        detalle.setIdDetallePedido(100L);
        detalle.setPedido(pedido);
        detalle.setProducto(producto);
        detalle.setCategoria(categoria);
        detalle.setConfiguracionTributaria(tributo);
        detalle.setNombreProducto("Pan histórico");
        detalle.setNombreCategoria("Pan pequeño");
        detalle.setCantidadDeProductos(1);
        detalle.setPrecioUnitario(new BigDecimal("2000.00"));
        detalle.setSubtotal(new BigDecimal("2000.00"));
        detalle.setDescuentoAplicado(BigDecimal.ZERO);
        detalle.setClasificacionTributaria(ClasificacionTributaria.EXENTO);
        detalle.setBaseTributaria(new BigDecimal("2000.00"));
        detalle.setValorImpuesto(BigDecimal.ZERO);
        detalle.setTotalDetalle(new BigDecimal("2000.00"));
        LineaBase base = new LineaBase(1L, 100L, 5L, 2L, 1L,
            "Pan histórico", "Pan pequeño", 1, new BigDecimal("2000.00"),
            OrigenPrecio.HISTORICO, ClasificacionTributaria.EXENTO, null);
        var tributoLinea = new DatosTributarios.Desglose(1L,
            ClasificacionTributaria.EXENTO, null, new BigDecimal("1500.00"),
            BigDecimal.ZERO, new BigDecimal("1500.00"));
        var linea = new LineaCalculada(base, new BigDecimal("2000.00"),
            new BigDecimal("500.00"), new BigDecimal("1500.00"), tributoLinea);
        var tributoEntrega = new DatosTributarios.Desglose(1L,
            ClasificacionTributaria.EXENTO, null, BigDecimal.ZERO,
            BigDecimal.ZERO, BigDecimal.ZERO);
        comercial = new ResultadoComercial(List.of(linea), List.of(),
            new BigDecimal("2000.00"), new BigDecimal("500.00"),
            new BigDecimal("1500.00"), BigDecimal.ZERO, tributoEntrega,
            new DatosTributarios.Totales(new BigDecimal("1500.00"),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("1500.00")), new BigDecimal("1500.00"));

        solicitud = new Solicitud(List.of(
            new LineaExistente(100L, 1)), List.of(),
            "Aplicar ajuste aceptado");
        when(validador.validar(pedido, solicitud)).thenReturn(
            new CalculoModificacionPedidoService.ModificacionValidada(
                List.of(new CalculoModificacionPedidoService.LineaConservada(detalle, 1)),
                Map.of(), Map.of(5L, 1), Map.of(5L, 1)));
        when(calculo.construirLineaHistorica(1L, detalle, 1)).thenReturn(base);
        when(calculo.calcular(anyList(), any(), any())).thenReturn(comercial);
        when(pedidos.findById(44L)).thenReturn(Optional.of(pedido));
        when(pedidos.buscarPorIdConBloqueo(44L)).thenReturn(Optional.of(pedido));
        when(detalles.findByPedido_IdPedidoAndEstaVigenteTrueOrderByIdDetallePedidoAsc(44L))
            .thenReturn(List.of(detalle));
        when(detalles.buscarVigentesConBloqueo(44L)).thenReturn(List.of(detalle));
        when(promociones.findByPedido_IdPedidoAndEstaVigenteTrueOrderByPrioridadAplicadaAscIdPromocionAplicadaAsc(44L))
            .thenReturn(List.of());
        when(entidades.getReference(Producto.class, 5L)).thenReturn(producto);
        when(entidades.getReference(Categoria.class, 2L)).thenReturn(categoria);
        when(entidades.getReference(ConfiguracionTributaria.class, 1L)).thenReturn(tributo);
        when(entidades.getReference(Usuario.class, 9L)).thenReturn(vendedor);
        when(actores.participantePedidos(false)).thenReturn(vendedor, cliente);
        when(actores.participantePedidos(true)).thenReturn(cliente);
        DatosPago.Saldo saldoAntes = saldo("2000.00", "0.00", "0.00", "2000.00");
        DatosPago.Saldo saldoDespues = saldo("1500.00", "500.00", "0.00", "1500.00");
        when(saldos.calcular(pedido)).thenReturn(saldoAntes, saldoAntes, saldoDespues);
        when(saldos.actualizarEstado(pedido)).thenReturn(saldoDespues);
        when(historiales.saveAndFlush(any(HistorialModificacionPedido.class)))
            .thenAnswer(invocacion -> {
                HistorialModificacionPedido h = invocacion.getArgument(0);
                h.setIdHistorialModificacion(303L);
                return h;
            });
        request = mock(HttpServletRequest.class);
        HttpSession session = mock(HttpSession.class);
        when(request.getSession(false)).thenReturn(session);
        when(session.getId()).thenReturn("sesion-cliente");
    }

    @AfterEach
    void limpiarSincronizacion() {
        if (TransactionSynchronizationManager.isSynchronizationActive())
            TransactionSynchronizationManager.clearSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(false);
        TransactionSynchronizationManager.setCurrentTransactionReadOnly(false);
    }

    // La cotización propuesta por el personal solo se aplica tras la aceptación del cliente propietario.
    @Test
    void clienteAceptaPropuestaDelVendedorYSeCreaObligacionPorExcedente() {
        when(actores.participantePedidos(false)).thenReturn(vendedor, cliente);
        var cotizacion = servicio.cotizar(44L, solicitud, request);
        servicio.consultar(44L, request);
        iniciarTransaccion();
        var resultado = servicio.aceptar(44L,
            new Aceptacion(cotizacion.identificadorCotizacion(), true), request);
        terminarTransaccion(TransactionSynchronization.STATUS_COMMITTED);

        assertEquals(new BigDecimal("1500.00"), resultado.totalNuevo());
        assertEquals(new BigDecimal("500.00"), resultado.excedentePorDevolver());
        assertEquals(EstadoPedido.PENDIENTE, pedido.getEstadoActual());
        assertFalse(detalle.getEstaVigente());
        verify(inventario).ajustar(pedido, cliente, Map.of(5L, 1), Map.of(5L, 1),
            "Aplicar ajuste aceptado");
        verify(persistencia).registrarPromocionesCalculadas(eq(pedido), eq(comercial), anyMap());
        verify(devoluciones).conciliarModificacion(pedido, "Aplicar ajuste aceptado");
        verify(historiales).saveAndFlush(argThat(h ->
            h.getUsuarioResponsable() == vendedor
                && h.getUsuarioQueAcepta() == cliente
                && h.getFechaAceptacion() != null));
    }

    @Test
    void personalNoPuedeAceptarUnaPropuestaEnNombreDelCliente() {
        when(actores.participantePedidos(true)).thenReturn(vendedor);
        iniciarTransaccion();
        assertThrows(AccessDeniedException.class, () -> servicio.aceptar(44L,
            new Aceptacion("identificador", true), request));
        terminarTransaccion(TransactionSynchronization.STATUS_ROLLED_BACK);
        verifyNoInteractions(inventario, devoluciones, persistencia, historiales);
    }

    private Usuario usuario(String rolNombre, Long id) {
        Rol rol = new Rol();
        rol.setNombre(rolNombre);
        Usuario usuario = new Usuario();
        usuario.setIdUsuario(id);
        usuario.setRol(rol);
        return usuario;
    }

    private DatosPago.Saldo saldo(String total, String excedente,
            String pendiente, String neto) {
        BigDecimal totalValor = new BigDecimal(total);
        BigDecimal excedenteValor = new BigDecimal(excedente);
        BigDecimal pendienteValor = new BigDecimal(pendiente);
        BigDecimal netoValor = new BigDecimal(neto);
        return new DatosPago.Saldo(44L, totalValor, BigDecimal.ZERO,
            netoValor, BigDecimal.ZERO, BigDecimal.ZERO, netoValor,
            pendienteValor, excedenteValor, EstadoPago.PENDIENTE);
    }

    private void iniciarTransaccion() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.setCurrentTransactionReadOnly(false);
    }

    private void terminarTransaccion(int estado) {
        for (TransactionSynchronization synchronization :
                TransactionSynchronizationManager.getSynchronizations())
            synchronization.afterCompletion(estado);
        TransactionSynchronizationManager.clearSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(false);
        TransactionSynchronizationManager.setCurrentTransactionReadOnly(false);
    }
}
