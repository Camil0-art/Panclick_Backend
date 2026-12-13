package com.panclick.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Service;

// Cuenta solicitudes por correo antes de consultar si existe. La ventana es móvil.
@Service
public class LimiteRecuperacionCorreo {
    private static final Duration PERIODO = Duration.ofMinutes(15);
    private final Map<String, ArrayDeque<Instant>> solicitudes = new HashMap<>();
    private final Clock reloj;

    // Recibe el mismo reloj utilizado para el control por IP.
    public LimiteRecuperacionCorreo(Clock reloj) { this.reloj = reloj; }

    // Reserva uno de tres cupos de forma atómica para el correo ya normalizado.
    public synchronized boolean permitir(String correo) {
        Instant ahora = reloj.instant();
        Instant limite = ahora.minus(PERIODO);
        solicitudes.values().removeIf(cola -> !cola.getLast().isAfter(limite));
        if (!solicitudes.containsKey(correo) && solicitudes.size() >= 10_000) return false;
        var cola = solicitudes.computeIfAbsent(correo, clave -> new ArrayDeque<>(3));
        while (!cola.isEmpty() && !cola.getFirst().isAfter(limite)) cola.removeFirst();
        if (cola.size() >= 3) return false;
        cola.addLast(ahora);
        return true;
    }
}
