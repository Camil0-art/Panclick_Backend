package com.panclick.usuarios.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

// Buzón volátil sin ruta HTTP, reservado al desarrollo y a las pruebas en el mismo proceso.
@Service
@Profile({"desarrollo", "pruebas"})
public class BuzonDesarrollo implements EntregaCorreo {
    private record Destino(String correo, Motivo motivo) {}
    private record Mensaje(String token, Instant vencimiento) {
        // Evita imprimir el secreto al diagnosticar una prueba.
        @Override public String toString() { return "Mensaje protegido"; }
    }
    private final Map<Destino, Mensaje> mensajes = new LinkedHashMap<>();
    private final Clock reloj;

    // El reloj permite simular la caducidad sin esperas reales.
    public BuzonDesarrollo(Clock reloj) { this.reloj = reloj; }

    // Sustituye la entrega previa y limita la memoria ocupada por datos temporales.
    @Override public synchronized void entregar(String correo, Motivo motivo, String token) {
        limpiar();
        Destino destino = new Destino(correo, motivo);
        mensajes.remove(destino);
        if (mensajes.size() >= 1000) mensajes.remove(mensajes.keySet().iterator().next());
        var vigencia = Duration.ofMinutes(motivo == Motivo.RECUPERACION ? 10 : 30);
        mensajes.put(destino, new Mensaje(token, reloj.instant().plus(vigencia)));
    }

    // Permite a las pruebas locales recoger el mensaje una sola vez.
    synchronized String retirar(String correo, Motivo motivo) {
        limpiar();
        Mensaje mensaje = mensajes.remove(new Destino(correo, motivo));
        return mensaje == null ? null : mensaje.token();
    }

    // Descarta los mensajes vencidos al usar el buzón.
    private void limpiar() {
        Instant ahora = reloj.instant();
        mensajes.values().removeIf(m -> !ahora.isBefore(m.vencimiento()));
    }
}
