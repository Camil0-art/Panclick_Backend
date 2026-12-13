package com.panclick.carrito.service;

import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import com.panclick.carrito.dto.DatosCarrito.*;
import com.panclick.carrito.model.*;
import com.panclick.carrito.repository.*;
import com.panclick.catalogo.dto.DatosPromocion.*;
import com.panclick.catalogo.model.*;
import com.panclick.catalogo.repository.ProductoRepository;
import com.panclick.catalogo.service.*;
import com.panclick.usuarios.model.Usuario;
import com.panclick.usuarios.service.RecursoNoEncontradoException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// Prueba los contratos del carrito con el motor real y repositorios aislados de MySQL.
class CarritoServiceTest {
    private final ActorCatalogo actor = mock(ActorCatalogo.class);
    private final CarritoRepository carritos = mock(CarritoRepository.class);
    private final DetalleCarritoRepository detalles = mock(DetalleCarritoRepository.class);
    private final ProductoRepository productos = mock(ProductoRepository.class);
    private final PromocionesService ofertas = mock(PromocionesService.class);
    private final CarritoService servicio = new CarritoService(actor, carritos, detalles, productos, new MotorPromociones(productos, ofertas));
    private final Carrito carrito = new Carrito();
    private final Usuario cliente = new Usuario();
    private final Producto pan = new Producto();
    private final DetalleCarrito linea = new DetalleCarrito();

    @BeforeEach
    void prepararCarritoPropio() {
        cliente.setIdUsuario(7L);
        when(actor.clienteCarrito(anyBoolean())).thenReturn(cliente);
        carrito.setIdCarrito(8L);
        carrito.setUsuario(cliente);
        pan.setIdProducto(9L);
        pan.setCategoria(new Categoria());
        pan.setPrecioDeVenta(BigDecimal.valueOf(2000));
        pan.setCantidadDisponible(10);
        linea.setCarrito(carrito);
        linea.setProducto(pan);
        linea.setCantidadDeProductos(3);
        when(productos.findById(9L)).thenReturn(Optional.of(pan));
        when(productos.findAllById(Set.of(9L))).thenReturn(List.of(pan));
    }

    private void conLinea() {
        when(carritos.findByUsuarioConCarritoActivo(7L)).thenReturn(Optional.of(carrito));
        when(carritos.buscarPorIdConBloqueo(8L)).thenReturn(Optional.of(carrito));
        when(detalles.consultarDetallesConProductos(8L)).thenReturn(List.of(linea));
        when(detalles.findByCarrito_IdCarritoAndProducto_IdProducto(8L, 9L)).thenReturn(Optional.of(linea));
    }

    @Test
    void consultaVaciaYPrimeraAltaDelCliente() {
        assertEquals(0, servicio.consultar().importes().total().signum());
        verify(carritos, never()).save(any());
        when(carritos.save(any(Carrito.class))).thenAnswer(inv -> {
            Carrito nuevo = inv.getArgument(0);
            assertSame(cliente,nuevo.getUsuario());
            assertEquals(EstadoCarrito.ACTIVO,nuevo.getEstadoActual());
            return carrito;
        });
        when(detalles.consultarDetallesConProductos(8L)).thenReturn(List.of(linea));
        var alta = servicio.agregar(9L,new Cantidad(BigDecimal.valueOf(3)));
        assertEquals(6000, alta.importes().total().intValueExact());
        verify(detalles).save(argThat(d -> d.getCarrito() == carrito && d.getProducto() == pan && d.getCantidadDeProductos() == 3));
    }

    @Test
    void acumulaGruposYRecalculaAlModificarPreciosYOfertas() {
        conLinea();
        var oferta = new Oferta(1L,"Grupo",3,pan.getPrecioDeVenta(),BigDecimal.valueOf(5000),
                BigDecimal.valueOf(1000),1,List.of(new Elegible(9L,"Pan",true)));
        when(ofertas.vigentes()).thenReturn(List.of(oferta));
        var resumen = servicio.agregar(9L,new Cantidad(BigDecimal.valueOf(5)));
        assertEquals(8,linea.getCantidadDeProductos());
        assertEquals(14000,resumen.importes().total().intValueExact());
        assertEquals(2000,resumen.importes().descuento().intValueExact());
        assertEquals(2,resumen.importes().promociones().getFirst().grupos());
        verify(carritos,never()).save(any());
        assertEquals(4000,servicio.modificar(9L,new Cantidad(BigDecimal.TWO)).importes().total().intValueExact());
        when(ofertas.vigentes()).thenReturn(List.of());
        pan.setPrecioDeVenta(BigDecimal.valueOf(2100));
        assertEquals(6300,servicio.modificar(9L,new Cantidad(BigDecimal.valueOf(3))).importes().total().intValueExact());
        assertEquals(10,pan.getCantidadDisponible());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0","-2","1.5","2147483648"})
    void rechazaCantidadesNoRepresentables(String valor) {
        assertThrows(IllegalArgumentException.class, () -> servicio.agregar(9L,new Cantidad(new BigDecimal(valor))));
        verifyNoInteractions(detalles);
    }

    @ParameterizedTest
    @ValueSource(strings = {"PRODUCTO_INACTIVO","CATEGORIA_INACTIVA","STOCK_INSUFICIENTE"})
    void conservaLineaNoDisponibleYRechazaIncrementos(String causa) {
        conLinea();
        switch (causa) {
            case "PRODUCTO_INACTIVO" -> pan.setEstaActivo(false);
            case "CATEGORIA_INACTIVA" -> pan.getCategoria().setActiva(false);
            default -> pan.setCantidadDisponible(2);
        }
        var resumen = servicio.consultar();
        assertEquals(Disponibilidad.valueOf(causa),resumen.articulos().getFirst().disponibilidad());
        assertNull(resumen.importes());
        assertThrows(IllegalStateException.class, () -> servicio.agregar(9L,new Cantidad(BigDecimal.ONE)));
        assertEquals(3,linea.getCantidadDeProductos());
        verify(detalles,never()).delete(any());
    }

    @Test
    void rechazaDesbordamientoDeLaSuma() {
        conLinea();
        linea.setCantidadDeProductos(Integer.MAX_VALUE);
        pan.setCantidadDisponible(Integer.MAX_VALUE);
        assertThrows(IllegalStateException.class, () -> servicio.agregar(9L,new Cantidad(BigDecimal.ONE)));
        assertEquals(Integer.MAX_VALUE,linea.getCantidadDeProductos());
    }

    @Test
    void eliminaYVaciaSoloElCarritoDelPrincipal() {
        conLinea();
        when(detalles.consultarDetallesConProductos(8L)).thenReturn(List.of());
        assertTrue(servicio.eliminar(9L).articulos().isEmpty());
        verify(detalles).delete(linea);
        when(detalles.findByCarrito_IdCarrito(8L)).thenReturn(List.of(linea));
        assertTrue(servicio.vaciar().articulos().isEmpty());
        verify(detalles).deleteAll(List.of(linea));
        assertThrows(RecursoNoEncontradoException.class, () -> servicio.modificar(999L,new Cantidad(BigDecimal.ONE)));
        assertThrows(RecursoNoEncontradoException.class, () -> servicio.agregar(999L,new Cantidad(BigDecimal.ONE)));
    }
}
