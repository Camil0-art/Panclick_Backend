
package com.panclick.security;

// Herramientas para simular el tiempo.
import java.time.Duration;
import java.time.Instant;

// Herramientas para probar solicitudes simultáneas.
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;

// Herramientas de pruebas unitarias.
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ControlIntentosServiceTest {

    private static final String CORREO =
            "cliente@ejemplo.com";

    private ControlIntentosService servicio;
    private RelojPruebas reloj;

    // Prepara un servicio independiente para cada prueba.
    @BeforeEach
    void prepararPruebas() {

        reloj = new RelojPruebas(
            Instant.parse("2026-12-08T17:00:00Z")
        );

        servicio =
                new ControlIntentosService(reloj);
    }

    // Registra varios intentos fallidos.
    private void registrarFallos(int cantidad) {

        for (int i = 0; i < cantidad; i++) {

            servicio.registrarFallo(CORREO);
        }
    }

    // CP-SEG07-01: permite el primer intento.
    @Test
    void debePermitirPrimerIntento() {

        assertTrue(
            servicio.puedeIntentar(CORREO)
        );

        assertFalse(
            servicio.estaBloqueado(CORREO)
        );
    }

    // CP-SEG07-02: registra un intento fallido.
    @Test
    void debeRegistrarPrimerFallo() {

        servicio.registrarFallo(CORREO);

        assertEquals(
            1,
            servicio.consultarIntentos(CORREO)
        );
    }

    // CP-SEG07-03: permite intentar después de cuatro fallos.
    @Test
    void debePermitirCuatroFallos() {

        registrarFallos(4);

        assertTrue(
            servicio.puedeIntentar(CORREO)
        );

        assertEquals(
            4,
            servicio.consultarIntentos(CORREO)
        );
    }

    // CP-SEG07-04: bloquea después del quinto fallo.
    @Test
    void debeBloquearAlQuintoFallo() {

        registrarFallos(5);

        assertTrue(
            servicio.estaBloqueado(CORREO)
        );

        assertFalse(
            servicio.puedeIntentar(CORREO)
        );
    }

    // CP-SEG07-05: conserva el bloqueo antes de su vencimiento.
    @Test
    void debeConservarBloqueoVigente() {

        registrarFallos(5);

        reloj.avanzar(
            Duration.ofMinutes(14)
        );

        assertTrue(
            servicio.estaBloqueado(CORREO)
        );
    }

    // CP-SEG07-06: desbloquea exactamente a los 15 minutos.
    @Test
    void debeDesbloquearAlCumplir15Minutos() {

        registrarFallos(5);

        reloj.avanzar(
            Duration.ofMinutes(15)
        );

        assertFalse(
            servicio.estaBloqueado(CORREO)
        );

        assertTrue(
            servicio.puedeIntentar(CORREO)
        );
    }

    // CP-SEG07-07: reinicia los intentos al vencer el bloqueo.
    @Test
    void debeReiniciarIntentosDespuesDelBloqueo() {

        registrarFallos(5);

        reloj.avanzar(
            Duration.ofMinutes(15)
        );

        assertEquals(
            0,
            servicio.consultarIntentos(CORREO)
        );
    }

    // CP-SEG07-08: elimina intentos de periodos vencidos.
    @Test
    void debeEliminarIntentosExpirados() {

        registrarFallos(3);

        reloj.avanzar(
            Duration.ofMinutes(15)
        );

        assertEquals(
            0,
            servicio.consultarIntentos(CORREO)
        );
    }

    // CP-SEG07-09: conserva intentos dentro del periodo.
    @Test
    void debeConservarIntentosVigentes() {

        registrarFallos(3);

        reloj.avanzar(
            Duration.ofMinutes(14)
        );

        assertEquals(
            3,
            servicio.consultarIntentos(CORREO)
        );
    }

    // CP-SEG07-10: reinicia el contador tras un acceso correcto.
    @Test
    void debeReiniciarContadorAlAutenticarse() {

        registrarFallos(4);

        servicio.registrarExito(CORREO);

        assertEquals(
            0,
            servicio.consultarIntentos(CORREO)
        );

        assertTrue(
            servicio.puedeIntentar(CORREO)
        );
    }

    // CP-SEG07-11: distingue los intentos de diferentes correos.
    @Test
    void debeSepararIntentosPorCorreo() {

        registrarFallos(5);

        String otroCorreo =
                "otro@ejemplo.com";

        assertTrue(
            servicio.estaBloqueado(CORREO)
        );

        assertTrue(
            servicio.puedeIntentar(otroCorreo)
        );
    }

    // CP-SEG07-12: normaliza las mayúsculas del correo.
    @Test
    void debeNormalizarMayusculas() {

        servicio.registrarFallo(
            "CLIENTE@EJEMPLO.COM"
        );

        assertEquals(
            1,
            servicio.consultarIntentos(CORREO)
        );
    }

    // CP-SEG07-13: elimina espacios exteriores.
    @Test
    void debeNormalizarEspacios() {

        servicio.registrarFallo(
            "  cliente@ejemplo.com  "
        );

        assertEquals(
            1,
            servicio.consultarIntentos(CORREO)
        );
    }

    // CP-SEG07-14: evita evadir el bloqueo cambiando mayúsculas.
    @Test
    void noDebePermitirEvadirBloqueo() {

        registrarFallos(5);

        assertFalse(
            servicio.puedeIntentar(
                " CLIENTE@EJEMPLO.COM "
            )
        );
    }

    // CP-SEG07-15: no prolonga un bloqueo por nuevos fallos.
    @Test
    void noDebeProlongarBloqueoExistente() {

        registrarFallos(5);

        reloj.avanzar(
            Duration.ofMinutes(10)
        );

        servicio.registrarFallo(CORREO);

        reloj.avanzar(
            Duration.ofMinutes(5)
        );

        assertTrue(
            servicio.puedeIntentar(CORREO)
        );
    }

    // CP-SEG07-16: no aumenta el contador durante el bloqueo.
    @Test
    void noDebeAumentarIntentosDuranteBloqueo() {

        registrarFallos(5);

        registrarFallos(10);

        assertEquals(
            5,
            servicio.consultarIntentos(CORREO)
        );
    }

    // CP-SEG07-17: rechaza correos nulos.
    @Test
    void debeRechazarCorreoNulo() {

        assertThrows(
            IllegalArgumentException.class,
            () -> servicio.registrarFallo(null)
        );
    }

    // CP-SEG07-18: rechaza correos vacíos.
    @Test
    void debeRechazarCorreoVacio() {

        assertThrows(
            IllegalArgumentException.class,
            () -> servicio.registrarFallo("   ")
        );
    }

    // CP-SEG07-19: rechaza correos demasiado largos.
    @Test
    void debeRechazarCorreoDemasiadoLargo() {

        String correoLargo =
                "a".repeat(255);

        assertThrows(
            IllegalArgumentException.class,
            () -> servicio.registrarFallo(correoLargo)
        );
    }

    // CP-SEG07-20: permite registrar nuevos intentos
    // después de finalizar un bloqueo.
    @Test
    void debeRegistrarFallosDespuesDelBloqueo() {

        registrarFallos(5);

        reloj.avanzar(
            Duration.ofMinutes(15)
        );

        servicio.registrarFallo(CORREO);

        assertEquals(
            1,
            servicio.consultarIntentos(CORREO)
        );

        assertFalse(
            servicio.estaBloqueado(CORREO)
        );
    }

    // CP-SEG07-21: comprueba que los fallos simultáneos
    // no produzcan pérdidas en el contador.
    @Test
    void debeControlarFallosSimultaneos()
            throws Exception {

        var ejecutor =
                Executors.newFixedThreadPool(5);

        List<Future<?>> tareas =
                new ArrayList<>();

        try {

            for (int i = 0; i < 5; i++) {

                tareas.add(
                    ejecutor.submit(
                        () -> servicio.registrarFallo(CORREO)
                    )
                );
            }

            for (Future<?> tarea : tareas) {

                tarea.get(5, TimeUnit.SECONDS);
            }

            assertEquals(
                5,
                servicio.consultarIntentos(CORREO)
            );

            assertTrue(
                servicio.estaBloqueado(CORREO)
            );

        } finally {

            ejecutor.shutdownNow();
        }
    }

    // CP-SEG07-23. Al expirar el primer fallo siguen contando los posteriores.
    @Test
    void conservaFallosEnVentanaMovil() {
        registrarFallos(1);
        reloj.avanzar(Duration.ofMinutes(10));
        registrarFallos(3);
        reloj.avanzar(Duration.ofMinutes(5));
        registrarFallos(2);
        assertTrue(servicio.estaBloqueado(CORREO));
    }

    // CP-SEG07-22: el bloqueo comienza cuando
    // se alcanza el quinto intento fallido.
    @Test
    void debeContarBloqueoDesdeUltimoFallo() {

        registrarFallos(4);

        reloj.avanzar(
            Duration.ofMinutes(10)
        );

        servicio.registrarFallo(CORREO);

        reloj.avanzar(
            Duration.ofMinutes(5)
        );

        assertTrue(
            servicio.estaBloqueado(CORREO)
        );

        reloj.avanzar(
            Duration.ofMinutes(10)
        );

        assertFalse(
            servicio.estaBloqueado(CORREO)
        );
    }
}
