package com.panclick.pedidos.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.panclick.catalogo.model.Producto;
import com.panclick.catalogo.model.Categoria;
import com.panclick.pedidos.dto.DatosComercialesPedido.ResultadoComercial;
import com.panclick.pedidos.dto.DatosModificacionPedido.Solicitud;
import com.panclick.pedidos.model.DetallePedido;
import com.panclick.pedidos.model.EstadoPedido;
import com.panclick.pedidos.model.Pedido;
import com.panclick.pedidos.repository.DetallePedidoRepository;
import com.panclick.ventas.model.RolResponsableDevolucion;
import com.panclick.ventas.model.TipoCambioEstadoDevolucion;
import com.panclick.ventas.model.EstadoDevolucion;
import com.panclick.ventas.model.HistorialEstadoDevolucion;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// Prueba reglas puras de líneas y cotizaciones sin cargar Spring ni MySQL.
class ReglasModificacionPedidoTest {

    private DetallePedidoRepository detalles;
    private CalculoModificacionPedidoService calculo;
    private Pedido pedido;
    private DetallePedido lineaEconomica;
    private DetallePedido lineaCostosa;

    @BeforeEach
    void preparar() {
        detalles = mock(DetallePedidoRepository.class);
        calculo = new CalculoModificacionPedidoService(detalles);
        pedido = new Pedido();
        pedido.setIdPedido(44L);
        pedido.setEstadoActual(EstadoPedido.PENDIENTE);
        lineaEconomica = detalle(11L, 1L, 3);
        lineaCostosa = detalle(12L, 1L, 2);
        lineaEconomica.setPrecioUnitario(new BigDecimal("2000.00"));
        lineaCostosa.setPrecioUnitario(new BigDecimal("2500.00"));
        when(detalles.findByPedido_IdPedidoAndEstaVigenteTrueOrderByIdDetallePedidoAsc(44L))
            .thenReturn(List.of(lineaEconomica, lineaCostosa));
    }

    // DC-12: identifica la línea afectada sin inferir el precio que se retira.
    @Test
    void conservaSeleccionExplicitaDeLineasConPreciosHistoricos() {
        var resultado = calculo.validar(pedido,
            new Solicitud(List.of(new com.panclick.pedidos.dto.DatosModificacionPedido.LineaExistente(11L, 1),
                new com.panclick.pedidos.dto.DatosModificacionPedido.LineaExistente(12L, 2)),
                List.of(), "Se conserva una unidad de la primera línea"));
        assertEquals(1, resultado.conservadas().get(0).cantidad());
        assertEquals(new BigDecimal("2000.00"), resultado.conservadas().get(0).detalle().getPrecioUnitario());
        assertEquals(2, resultado.conservadas().get(1).cantidad());
        assertEquals(Map.of(1L, 5), resultado.cantidadesAnteriores());
        assertEquals(Map.of(1L, 3), resultado.cantidadesNuevas());
    }

    @Test
    void rechazaCantidadConservadaSuperiorALaLinea() {
        var solicitud = new Solicitud(List.of(
            new com.panclick.pedidos.dto.DatosModificacionPedido.LineaExistente(11L, 4),
            new com.panclick.pedidos.dto.DatosModificacionPedido.LineaExistente(12L, 2)),
            List.of(), "Cantidad inválida");
        assertThrows(IllegalArgumentException.class, () -> calculo.validar(pedido, solicitud));
    }

    @Test
    void requiereUnaDecisionParaCadaLineaVigente() {
        var solicitud = new Solicitud(List.of(
            new com.panclick.pedidos.dto.DatosModificacionPedido.LineaExistente(11L, 2)),
            List.of(), "Falta una línea");
        assertThrows(IllegalArgumentException.class, () -> calculo.validar(pedido, solicitud));
    }

    // DC-13: una propuesta del personal queda vinculada a la sesión del cliente que la consulta.
    @Test
    void propuestaDelPersonalSoloSeVinculaConLaPrimeraSesionDelCliente() {
        RelojMutable reloj = new RelojMutable(Instant.parse("2026-12-12T12:00:00Z"));
        CotizacionModificacionService cotizaciones = new CotizacionModificacionService(reloj);
        Solicitud solicitud = new Solicitud(List.of(), List.of(), "Ajuste solicitado");
        ResultadoComercial comercial = new ResultadoComercial(List.of(), List.of(),
            BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ONE, BigDecimal.ZERO,
            null, null, BigDecimal.ONE);
        var contenido = new CotizacionModificacionService.Contenido(44L, 7L, 9L,
            "VENDEDOR", solicitud, "huella", BigDecimal.TEN, BigDecimal.TEN,
            BigDecimal.ZERO, comercial);
        var cotizacion = cotizaciones.emitir(contenido, "sesion-personal");
        assertEquals(1, cotizaciones.consultar(44L, 7L, "sesion-cliente").size());
        assertTrue(cotizaciones.consultar(44L, 7L, "otra-sesion").isEmpty());
        assertEquals(cotizacion.identificadorCotizacion(),
            cotizaciones.consultar(44L, 7L, "sesion-cliente").get(0).identificadorCotizacion());
    }

    @Test
    void eliminaCotizacionVencidaAlConsultar() {
        RelojMutable reloj = new RelojMutable(Instant.parse("2026-12-12T12:00:00Z"));
        CotizacionModificacionService cotizaciones = new CotizacionModificacionService(reloj);
        Solicitud solicitud = new Solicitud(List.of(), List.of(), "Ajuste solicitado");
        ResultadoComercial comercial = new ResultadoComercial(List.of(), List.of(),
            BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ONE, BigDecimal.ZERO,
            null, null, BigDecimal.ONE);
        var contenido = new CotizacionModificacionService.Contenido(44L, 7L, 7L,
            "CLIENTE", solicitud, "huella", BigDecimal.TEN, BigDecimal.TEN,
            BigDecimal.ZERO, comercial);
        cotizaciones.emitir(contenido, "sesion-cliente");
        reloj.avanzar(java.time.Duration.ofMinutes(11));
        assertTrue(cotizaciones.consultar(44L, 7L, "sesion-cliente").isEmpty());
    }

    // DC-07/DC-13: una reserva impide el uso simultáneo y rollback no consume la propuesta.
    @Test
    void reservaCotizacionUnaVezYLaLiberaTrasRollback() {
        RelojMutable reloj = new RelojMutable(Instant.parse("2026-12-12T12:00:00Z"));
        CotizacionModificacionService cotizaciones = new CotizacionModificacionService(reloj);
        Solicitud solicitud = new Solicitud(List.of(), List.of(), "Ajuste solicitado");
        ResultadoComercial comercial = new ResultadoComercial(List.of(), List.of(),
            BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ONE, BigDecimal.ZERO,
            null, null, BigDecimal.ONE);
        var propuesta = cotizaciones.emitir(new CotizacionModificacionService.Contenido(
            44L, 7L, 9L, "VENDEDOR", solicitud, "huella", BigDecimal.TEN,
            BigDecimal.TEN, BigDecimal.ZERO, comercial), "sesion-personal");
        cotizaciones.consultar(44L, 7L, "sesion-cliente");
        try {
            iniciarTransaccionSimulada();
            cotizaciones.reservar(propuesta.identificadorCotizacion(), 44L, 7L, "sesion-cliente");
            assertThrows(CotizacionPedidoInvalidaException.class, () ->
                cotizaciones.reservar(propuesta.identificadorCotizacion(), 44L, 7L, "sesion-cliente"));
            finalizarTransaccionSimulada(TransactionSynchronization.STATUS_ROLLED_BACK);

            iniciarTransaccionSimulada();
            cotizaciones.reservar(propuesta.identificadorCotizacion(), 44L, 7L, "sesion-cliente");
            finalizarTransaccionSimulada(TransactionSynchronization.STATUS_COMMITTED);
            assertTrue(cotizaciones.consultar(44L, 7L, "sesion-cliente").isEmpty());
        } finally {
            limpiarTransaccionSimulada();
        }
    }

    // DC-14/DT-04: representa al cliente como responsable del registro inicial pendiente.
    @Test
    void historialDevolucionConservaAlClienteComoActorDelEventoInicial() {
        HistorialEstadoDevolucion historial = new HistorialEstadoDevolucion();
        historial.setRolResponsable(RolResponsableDevolucion.CLIENTE);
        historial.setEstadoAnterior(null);
        historial.setEstadoNuevo(EstadoDevolucion.PENDIENTE);
        historial.setTipoCambio(TipoCambioEstadoDevolucion.REGISTRO_INICIAL);
        assertEquals(RolResponsableDevolucion.CLIENTE, historial.getRolResponsable());
        assertNull(historial.getEstadoAnterior());
        assertEquals(EstadoDevolucion.PENDIENTE, historial.getEstadoNuevo());
        assertEquals(TipoCambioEstadoDevolucion.REGISTRO_INICIAL, historial.getTipoCambio());
    }

    // DC-15: un cambio posterior del producto no reemplaza la categoría del detalle.
    @Test
    void detalleMantieneReferenciaDeCategoriaHistoricaAunqueCambieElProducto() {
        Categoria historica = new Categoria();
        historica.setIdCategoria(2L);
        historica.setNombre("Pan pequeño");
        Categoria actual = new Categoria();
        actual.setIdCategoria(9L);
        actual.setNombre("Panadería especial");
        Producto producto = new Producto();
        producto.setIdProducto(1L);
        producto.setCategoria(actual);
        DetallePedido detalle = new DetallePedido();
        detalle.setProducto(producto);
        detalle.setCategoria(historica);
        detalle.setNombreCategoria("Pan pequeño");
        assertEquals(9L, detalle.getProducto().getCategoria().getIdCategoria());
        assertEquals(2L, detalle.getCategoria().getIdCategoria());
        assertEquals("Pan pequeño", detalle.getNombreCategoria());
    }

    private DetallePedido detalle(Long id, Long idProducto, int cantidad) {
        Producto producto = new Producto();
        producto.setIdProducto(idProducto);
        DetallePedido detalle = new DetallePedido();
        detalle.setIdDetallePedido(id);
        detalle.setProducto(producto);
        detalle.setCantidadDeProductos(cantidad);
        return detalle;
    }

    private void iniciarTransaccionSimulada() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.setCurrentTransactionReadOnly(false);
    }

    private void finalizarTransaccionSimulada(int estado) {
        for (TransactionSynchronization sincronizacion :
                TransactionSynchronizationManager.getSynchronizations())
            sincronizacion.afterCompletion(estado);
        TransactionSynchronizationManager.clearSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(false);
        TransactionSynchronizationManager.setCurrentTransactionReadOnly(false);
    }

    private void limpiarTransaccionSimulada() {
        if (TransactionSynchronizationManager.isSynchronizationActive())
            TransactionSynchronizationManager.clearSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(false);
        TransactionSynchronizationManager.setCurrentTransactionReadOnly(false);
    }

    // Reloj determinista para probar expiración sin pausas ni dependencias externas.
    private static final class RelojMutable extends Clock {
        private final AtomicReference<Instant> instante;
        private RelojMutable(Instant inicial) { instante = new AtomicReference<>(inicial); }
        private void avanzar(java.time.Duration lapso) { instante.updateAndGet(i -> i.plus(lapso)); }
        @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return instante.get(); }
    }
}
