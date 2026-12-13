package com.panclick.ventas.service;

import com.panclick.configuracion.service.PoliticaTributariaPruebas;
import com.panclick.ventas.model.*;
import com.panclick.ventas.repository.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.io.IOException;
import java.sql.Connection;
import java.time.*;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// Prueba la propagación y los callbacks reales de Spring con una conexión JDBC simulada.
class TransaccionComprobanteTest {
    // DEPENDENCIAS
    final Connection conexion = mock(Connection.class);
    final EntityManager em = mock(EntityManager.class);
    final ComprobanteVentaRepository comprobantes = mock(ComprobanteVentaRepository.class);
    final VentaRepository ventas = mock(VentaRepository.class);
    final AlmacenamientoComprobanteService archivos = mock(AlmacenamientoComprobanteService.class);
    final GeneradorPdfComprobanteService pdf = mock(GeneradorPdfComprobanteService.class);
    final ComprobanteVenta comprobante = new ComprobanteVenta();
    final Clock reloj = Clock.fixed(Instant.parse("2026-12-12T15:00:00Z"), ZoneOffset.UTC);
    DataSourceTransactionManager transacciones;

    // Una venta ficticia en memoria basta para reproducir la frontera del proxy MANDATORY.
    @BeforeEach
    void preparar() throws Exception {
        DataSource origen = mock(DataSource.class);
        when(origen.getConnection()).thenReturn(conexion);
        when(conexion.getAutoCommit()).thenReturn(true);
        transacciones = new DataSourceTransactionManager(origen);
        Venta venta = new Venta();
        ReflectionTestUtils.setField(venta, "idVenta", 1L);
        venta.setEstadoActual(EstadoVenta.REGISTRADA);
        ReflectionTestUtils.setField(comprobante, "idComprobante", 7L);
        ReflectionTestUtils.setField(comprobante, "fechaDeCreacion", LocalDateTime.of(2026,12,12,9,0));
        comprobante.setNumeroComprobante("PC7");
        comprobante.setCantidadIntentos(0);
        comprobante.setEstadoActual(EstadoComprobante.PENDIENTE_GENERACION);
        comprobante.setVenta(venta);
        when(comprobantes.findById(7L)).thenReturn(Optional.of(comprobante));
        when(comprobantes.buscarPorIdConBloqueo(7L)).thenReturn(Optional.of(comprobante));
        when(ventas.buscarPorIdConBloqueo(1L)).thenReturn(Optional.of(venta));
    }

    // Usa los atributos declarados en los servicios de producción.
    @SuppressWarnings("unchecked")
    private <T> T proxy(T servicio) {
        var interceptor = new TransactionInterceptor();
        interceptor.setTransactionManager(transacciones);
        interceptor.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
        var fabrica = new ProxyFactory(servicio);
        fabrica.setProxyTargetClass(true);
        fabrica.addAdvice(interceptor);
        return (T) fabrica.getProxy();
    }

    private GeneracionComprobanteService generador(DatosDocumentoComprobanteService datos) {
        var servicio = new GeneracionComprobanteService(comprobantes, ventas, datos, pdf, archivos, reloj);
        ReflectionTestUtils.setField(servicio, "entidades", em);
        return proxy(servicio);
    }

    // Al no haber productos el proxy interno rechaza la conciliación y el externo confirma el intento.
    @Test
    @SuppressWarnings("unchecked")
    void rechazoComercialConservaIntento() throws Exception {
        for (Class<?> tipo : List.of(DetalleVenta.class, Pago.class, Devolucion.class)) {
            TypedQuery consulta = mock(TypedQuery.class);
            doReturn(consulta).when(em).createQuery(anyString(), eq(tipo));
            when(consulta.setParameter(anyString(), any())).thenReturn(consulta);
            when(consulta.getResultList()).thenReturn(List.of());
        }
        var datos = proxy(new DatosDocumentoComprobanteService(em, mock(PoliticaTributariaPruebas.class)));
        var resultado = generador(datos).generar(7L);
        assertFalse(resultado.generado());
        assertEquals(1, resultado.cantidadIntentos());
        assertTrue(comprobante.getUltimoErrorGeneracion().contains("conciliar"));
        verify(conexion).commit();
        verify(conexion, never()).rollback();
        verifyNoInteractions(pdf, archivos);
    }

    // Un error de escritura obliga a revertir y retirar el archivo de ese intento.
    @Test
    void falloPersistenciaRevierteYLimpia() throws Exception {
        var datos = mock(DatosDocumentoComprobanteService.class);
        var archivo = new AlmacenamientoComprobanteService.ArchivoAlmacenado("archivo", "huella", 1);
        when(pdf.generar(any())).thenReturn(new byte[]{1});
        when(archivos.guardar(eq(7L), any())).thenReturn(archivo);
        when(comprobantes.saveAndFlush(comprobante)).thenThrow(new DataIntegrityViolationException("prueba"));
        assertThrows(DataIntegrityViolationException.class, () -> generador(datos).generar(7L));
        verify(conexion).rollback();
        verify(archivos).eliminarNoConfirmado(7L, archivo);
    }

    // Un fallo del sistema de archivos queda registrado y un reintento puede completar el documento.
    @Test
    void almacenamientoFallidoPermiteReintento() throws Exception {
        var datos = mock(DatosDocumentoComprobanteService.class);
        when(pdf.generar(any())).thenReturn(new byte[]{1});
        when(archivos.guardar(eq(7L), any())).thenThrow(new IOException("ruta privada"))
            .thenReturn(new AlmacenamientoComprobanteService.ArchivoAlmacenado("archivo", "huella", 1));
        var servicio = generador(datos);
        assertFalse(servicio.generar(7L).generado());
        assertFalse(comprobante.getUltimoErrorGeneracion().contains("ruta privada"));
        assertTrue(servicio.generar(7L).generado());
        assertTrue(servicio.generar(7L).generado());
        assertEquals(2, comprobante.getCantidadIntentos());
        verify(archivos, times(2)).guardar(eq(7L), any());
    }

    // La reversión comercial cancela el callback. El commit lo invoca una sola vez.
    @Test
    void soloGeneraTrasConfirmarVenta() {
        var registro = mock(RegistroComprobanteService.class);
        var generacion = mock(GeneracionComprobanteService.class);
        when(registro.registrar(comprobante.getVenta())).thenReturn(comprobante);
        when(generacion.generar(7L)).thenReturn(new com.panclick.ventas.dto.DatosComprobante.ResultadoGeneracion(
            7L, "PC7", EstadoComprobante.PENDIENTE_GENERACION, 1, null, false));
        var integracion = proxy(new IntegracionComprobanteService(registro, generacion));
        var tx = new TransactionTemplate(transacciones);
        tx.executeWithoutResult(estado -> {
            integracion.registrarYProgramar(comprobante.getVenta());
            estado.setRollbackOnly();
        });
        verifyNoInteractions(generacion);
        tx.executeWithoutResult(estado -> {
            integracion.registrarYProgramar(comprobante.getVenta());
            verifyNoInteractions(generacion);
        });
        verify(generacion).generar(7L);
    }
}
