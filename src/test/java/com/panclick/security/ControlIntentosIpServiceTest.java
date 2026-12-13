package com.panclick.security;

import java.time.Duration;
import java.time.Instant;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// Pruebas del control de solicitudes por dirección IP
class ControlIntentosIpServiceTest {

    private static final String IP = "192.0.2.10";
    private static final String OTRA_IP = "192.0.2.20";

    private RelojPruebas reloj;
    private ControlIntentosIpService servicio;

    // Preparar un servicio independiente para cada prueba
    @BeforeEach
    void prepararPruebas() {

        reloj = new RelojPruebas(
                Instant.parse("2026-12-08T17:00:00Z"));

        servicio = new ControlIntentosIpService(
                reloj,
                50,
                Duration.ofMinutes(15),
                20,
                Duration.ofMinutes(15),
                10000);
    }

    // CP-01: Permitir la primera solicitud de autenticación
    @Test
    void debePermitirPrimeraAutenticacion() {

        assertTrue(servicio.permitirAutenticacion(IP));
    }

    // CP-02: Permitir las 50 solicitudes configuradas
    @Test
    void debePermitirLimiteDeAutenticacion() {

        for (int i = 0; i < 50; i++) {

            assertTrue(servicio.permitirAutenticacion(IP));
        }
    }

    // CP-03: Rechazar la solicitud número 51
    @Test
    void debeRechazarExcesoDeAutenticacion() {

        for (int i = 0; i < 50; i++) {

            assertTrue(servicio.permitirAutenticacion(IP));
        }

        assertFalse(servicio.permitirAutenticacion(IP));
    }

    // CP-04: Mantener contadores independientes por IP
    @Test
    void debeSepararDireccionesIp() {

        for (int i = 0; i < 50; i++) {

            servicio.permitirAutenticacion(IP);
        }

        assertFalse(servicio.permitirAutenticacion(IP));

        assertTrue(
                servicio.permitirAutenticacion(OTRA_IP));
    }

    // CP-05: Mantener la restricción antes de los 15 minutos
    @Test
    void debeMantenerRestriccionAntesDeExpirar() {

        for (int i = 0; i < 50; i++) {

            servicio.permitirAutenticacion(IP);
        }

        reloj.avanzar(
                Duration.ofMinutes(15).minusSeconds(1));

        assertFalse(servicio.permitirAutenticacion(IP));
    }

    // CP-06: Restablecer el contador después de 15 minutos
    @Test
    void debeRestablecerContadorAlExpirar() {

        for (int i = 0; i < 50; i++) {

            servicio.permitirAutenticacion(IP);
        }

        reloj.avanzar(Duration.ofMinutes(15));

        assertTrue(servicio.permitirAutenticacion(IP));
    }

    // CP-07: Permitir las 20 solicitudes de recuperación
    @Test
    void debePermitirLimiteDeRecuperacion() {

        for (int i = 0; i < 20; i++) {

            assertTrue(servicio.permitirRecuperacion(IP));
        }
    }

    // CP-08: Rechazar la solicitud de recuperación número 21
    @Test
    void debeRechazarExcesoDeRecuperacion() {

        for (int i = 0; i < 20; i++) {

            servicio.permitirRecuperacion(IP);
        }

        assertFalse(servicio.permitirRecuperacion(IP));
    }

    // CP-09: Restablecer el contador de recuperación
    @Test
    void debeRestablecerContadorDeRecuperacion() {

        for (int i = 0; i < 20; i++) {

            servicio.permitirRecuperacion(IP);
        }

        reloj.avanzar(Duration.ofMinutes(15));

        assertTrue(servicio.permitirRecuperacion(IP));
    }

    // CP-10: Separar autenticación y recuperación
    @Test
    void debeSepararTiposDeSolicitudes() {

        for (int i = 0; i < 50; i++) {

            servicio.permitirAutenticacion(IP);
        }

        assertFalse(servicio.permitirAutenticacion(IP));

        assertTrue(servicio.permitirRecuperacion(IP));
    }

    // CP-11: Rechazar direcciones nulas
    @Test
    void debeRechazarDireccionNula() {

        assertFalse(servicio.permitirAutenticacion(null));

        assertFalse(servicio.permitirRecuperacion(null));
    }

    // CP-12: Rechazar direcciones vacías
    @Test
    void debeRechazarDireccionVacia() {

        assertFalse(servicio.permitirAutenticacion(""));

        assertFalse(servicio.permitirRecuperacion("   "));
    }

    // CP-13: Rechazar direcciones demasiado largas
    @Test
    void debeRechazarDireccionDemasiadoLarga() {

        String direccion = "a".repeat(129);

        assertFalse(
                servicio.permitirAutenticacion(direccion));

        assertFalse(
                servicio.permitirRecuperacion(direccion));
    }

    // CP-14: Normalizar los espacios de una dirección
    @Test
    void debeNormalizarDireccionIp() {

        for (int i = 0; i < 50; i++) {

            servicio.permitirAutenticacion(IP);
        }

        assertFalse(
                servicio.permitirAutenticacion(" " + IP + " "));
    }

    // CP-15: Admitir direcciones IPv6
    @Test
    void debePermitirDireccionIpv6() {

        assertTrue(
                servicio.permitirAutenticacion("2001:db8::1"));
    }

    // CP-16: Impedir el crecimiento ilimitado de registros
    @Test
    void debeLimitarCantidadDeRegistros() {

        ControlIntentosIpService servicioLimitado =
                new ControlIntentosIpService(
                        reloj,
                        50,
                        Duration.ofMinutes(15),
                        20,
                        Duration.ofMinutes(15),
                        1);

        assertTrue(
                servicioLimitado.permitirAutenticacion(IP));

        assertFalse(
                servicioLimitado.permitirAutenticacion(OTRA_IP));

        assertTrue(
                servicioLimitado.permitirAutenticacion(IP));
    }

    // CP-17: Liberar espacio al eliminar registros expirados
    @Test
    void debeEliminarRegistrosExpirados() {

        ControlIntentosIpService servicioLimitado =
                new ControlIntentosIpService(
                        reloj,
                        50,
                        Duration.ofMinutes(15),
                        20,
                        Duration.ofMinutes(15),
                        1);

        assertTrue(
                servicioLimitado.permitirAutenticacion(IP));

        reloj.avanzar(Duration.ofMinutes(15));

        assertTrue(
                servicioLimitado.permitirAutenticacion(OTRA_IP));
    }

    // CP-18: Respetar el límite ante solicitudes concurrentes
    @Test
    void debeControlarSolicitudesConcurrentes() {

        AtomicInteger permitidas = new AtomicInteger();

        IntStream.range(0, 100)
                .parallel()
                .forEach(i -> {

                    if (servicio.permitirAutenticacion(IP)) {

                        permitidas.incrementAndGet();
                    }
                });

        assertEquals(50, permitidas.get());

        assertFalse(servicio.permitirAutenticacion(IP));
    }

    // CP-19: Controlar solicitudes concurrentes de recuperación
    @Test
    void debeControlarRecuperacionesConcurrentes() {

        AtomicInteger permitidas = new AtomicInteger();

        IntStream.range(0, 100)
                .parallel()
                .forEach(i -> {

                    if (servicio.permitirRecuperacion(IP)) {

                        permitidas.incrementAndGet();
                    }
                });

        assertEquals(20, permitidas.get());

        assertFalse(servicio.permitirRecuperacion(IP));
    }

    // CP-20: Rechazar límites de configuración inválidos
    @Test
    void debeRechazarLimitesInvalidos() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new ControlIntentosIpService(
                        reloj,
                        0,
                        Duration.ofMinutes(15),
                        20,
                        Duration.ofMinutes(15),
                        10000));
    }

    // CP-21: Rechazar periodos de configuración inválidos
    @Test
    void debeRechazarPeriodosInvalidos() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new ControlIntentosIpService(
                        reloj,
                        50,
                        Duration.ZERO,
                        20,
                        Duration.ofMinutes(15),
                        10000));
    }
}