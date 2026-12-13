package com.panclick.catalogo.service;

import java.math.BigDecimal;
import java.util.Optional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.panclick.catalogo.dto.DatosCatalogo.*;
import com.panclick.catalogo.model.Categoria;
import com.panclick.catalogo.model.Producto;
import com.panclick.catalogo.model.MovimientoInventario;
import com.panclick.catalogo.repository.*;
import com.panclick.configuracion.model.ConfiguracionTributaria;

// Valida RF-08, RF-10 y RF-14 desde las entradas reales del servicio administrativo.
class AsignacionCategoriaTest {
    private final ProductoRepository productos = mock(ProductoRepository.class);
    private final MovimientoInventarioRepository movimientos = mock(MovimientoInventarioRepository.class);
    private final EntityManager entidades = mock(EntityManager.class);
    private final AdministracionCatalogoService catalogo = new AdministracionCatalogoService(
            mock(ActorCatalogo.class), mock(CategoriaRepository.class), productos, movimientos, entidades);
    private final Categoria destino = new Categoria();
    private final Producto existente = new Producto();

    @BeforeEach
    void preparar() {
        destino.setIdCategoria(7L);
        destino.setActiva(false);
        existente.setCategoria(destino);
        existente.setEstaActivo(false);
        existente.setCantidadDisponible(3);
        existente.setPrecioDeVenta(BigDecimal.TEN);
        when(entidades.find(Categoria.class, 7L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(destino);
        when(entidades.find(ConfiguracionTributaria.class, 1L)).thenReturn(new ConfiguracionTributaria());
        when(productos.buscarPorIdConBloqueo(1L)).thenReturn(Optional.of(existente));
    }

    private ProductoDatos datos(boolean activo) {
        return new ProductoDatos("Pan de prueba", null, BigDecimal.TEN, null, 7L, 1L, BigDecimal.ZERO, activo);
    }

    // En una categoría activa ambos estados de alta conservan su movimiento inicial.
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void admiteAltaEnCategoriaActiva(boolean activo) {
        destino.setActiva(true);
        var alta = catalogo.crear(new AltaProducto(datos(activo), BigDecimal.ONE));
        assertEquals(activo, alta.estaActivo());
        assertEquals(7L, alta.idCategoria());
        verify(productos).saveAndFlush(any(Producto.class));
        verify(movimientos).saveAndFlush(any(MovimientoInventario.class));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void rechazaAltaAntesDeGuardarProductoOMovimiento(boolean activo) {
        assertThrows(IllegalArgumentException.class, () -> catalogo.crear(new AltaProducto(datos(activo), BigDecimal.ONE)));
        verifyNoInteractions(productos, movimientos);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void rechazaReasignacionADestinoInactivo(boolean activo) {
        var origen = new Categoria();
        origen.setIdCategoria(8L);
        existente.setCategoria(origen);
        assertThrows(IllegalArgumentException.class, () -> catalogo.editar(1L, datos(activo)));
        assertSame(origen, existente.getCategoria());
        verify(productos, never()).flush();
    }

    @Test
    void permiteEditarInactivoConservandoSuCategoriaInactiva() {
        var editado = catalogo.editar(1L, datos(false));
        assertEquals("Pan de prueba", editado.nombre());
        assertFalse(editado.estaActivo());
        assertEquals(7L, editado.idCategoria());
        assertEquals(3, editado.cantidadDisponible());
    }

    @Test
    void rechazaActivacionEnCategoriaInactiva() {
        assertThrows(IllegalArgumentException.class, () -> catalogo.editar(1L, datos(true)));
        assertFalse(existente.getEstaActivo());
        verify(productos, never()).flush();
    }
}
