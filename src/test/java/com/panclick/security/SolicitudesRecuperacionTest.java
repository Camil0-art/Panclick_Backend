package com.panclick.security;

import java.time.*;
import java.util.concurrent.*;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import com.panclick.usuarios.dto.SolicitudRecuperacionDTO;
import com.panclick.usuarios.service.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// Verifica la admisión de trabajo antes de acceder a la base de datos.
class SolicitudesRecuperacionTest {
    private final RelojPruebas reloj = new RelojPruebas(Instant.EPOCH);
    private final LimiteRecuperacionCorreo correos = new LimiteRecuperacionCorreo(reloj);
    private final Duration periodo = Duration.ofMinutes(15);
    private final ControlIntentosIpService ips = new ControlIntentosIpService(reloj, 50, periodo, 20, periodo, 10000);
    private final RecuperacionContrasenaService recuperacion = mock(RecuperacionContrasenaService.class);
    private final EntregaCorreo entrega = mock(EntregaCorreo.class);
    private final SolicitudesRecuperacion solicitudes = new SolicitudesRecuperacion(
            ips, correos, Runnable::run, recuperacion, entrega);

    // CP-LIM-01. Las variantes de un correo inexistente comparten tres cupos entre distintas IP.
    @Test void limitarCuentaInexistente() {
        for (int i = 0; i < 4; i++) {
            solicitudes.solicitar(new SolicitudRecuperacionDTO(i % 2 == 0 ? "a@example.invalid" : " A@Example.invalid "), "ip" + i);
        }
        verify(recuperacion, times(3)).solicitarRecuperacion(any());
        verifyNoInteractions(entrega);
        reloj.avanzar(periodo);
        solicitudes.solicitar(new SolicitudRecuperacionDTO("a@example.invalid"), "ip0");
        verify(recuperacion, times(4)).solicitarRecuperacion(any());
    }

    // CP-LIM-02. Una IP agotada no consulta el repositorio aunque cambie el correo.
    @Test void limitarAntesDeEmitir() {
        for (int i = 0; i < 21; i++) {
            solicitudes.solicitar(new SolicitudRecuperacionDTO("c" + i + "@example.invalid"), "127.0.0.1");
        }
        verify(recuperacion, times(20)).solicitarRecuperacion(any());
    }

    // CP-LIM-03. Las reservas simultáneas del mismo correo suman exactamente tres.
    @Test void reservarConcurrentemente() throws Exception {
        try (var hilos = Executors.newFixedThreadPool(8)) {
            var tareas = IntStream.range(0, 30).mapToObj(i ->
                    hilos.submit(() -> correos.permitir("a@example.invalid"))).toList();
            int permitidas = 0;
            for (var tarea : tareas) if (tarea.get(5, TimeUnit.SECONDS)) permitidas++;
            assertEquals(3, permitidas);
        }
    }
}
