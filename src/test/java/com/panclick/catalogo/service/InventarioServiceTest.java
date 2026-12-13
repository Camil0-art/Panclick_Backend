package com.panclick.catalogo.service;

import java.math.BigDecimal;
import java.util.Optional;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.mockito.ArgumentCaptor;
import com.panclick.catalogo.dto.DatosInventario.*;
import com.panclick.catalogo.model.*;
import com.panclick.catalogo.repository.*;
import com.panclick.usuarios.model.Usuario;

// Comprueba límites de saldos y que el servicio construya evidencia con el responsable autenticado.
class InventarioServiceTest {
    @ParameterizedTest
    @CsvSource({"5,2,ENTRADA,7","5,2,AJUSTE_ENTRADA,7","5,2,AJUSTE_SALIDA,3","5,5,AJUSTE_SALIDA,0"})
    void calculaSaldo(int inicial, int cantidad, TipoManual tipo, int esperado) {
        assertEquals(esperado, InventarioService.saldo(inicial,cantidad,tipo));
    }

    @ParameterizedTest
    @CsvSource({"0,1,AJUSTE_SALIDA","5,6,AJUSTE_SALIDA","1,0,ENTRADA","2147483647,1,AJUSTE_ENTRADA"})
    void rechazaCantidadInvalida(int inicial, int cantidad, TipoManual tipo) {
        assertThrows(IllegalArgumentException.class, () -> InventarioService.saldo(inicial,cantidad,tipo));
    }

    @Test
    void registraResponsableAnteriorYResultante() {
        var actor = mock(ActorCatalogo.class);
        var productos = mock(ProductoRepository.class);
        var movimientos = mock(MovimientoInventarioRepository.class);
        var producto = new Producto();
        producto.setIdProducto(3L);
        producto.setCantidadDisponible(5);
        var responsable = new Usuario();
        responsable.setIdUsuario(8L);
        when(actor.administrador(true)).thenReturn(responsable);
        when(productos.buscarPorIdConBloqueo(3L)).thenReturn(Optional.of(producto));
        var servicio = new InventarioService(actor, productos, movimientos, mock(EntityManager.class));
        var respuesta = servicio.registrar(new Solicitud(3L,TipoManual.AJUSTE_SALIDA,BigDecimal.ONE," Corrección "));
        var evidencia = ArgumentCaptor.forClass(MovimientoInventario.class);
        verify(movimientos).saveAndFlush(evidencia.capture());
        assertSame(responsable,evidencia.getValue().getUsuarioResponsable());
        assertEquals(5,respuesta.anterior());
        assertEquals(4,respuesta.resultante());
        assertEquals(4,producto.getCantidadDisponible());
        assertEquals("Corrección",respuesta.motivo());
    }
}
