
package com.panclick.security;

// Herramientas para simular el tiempo.
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

// Reloj modificable utilizado exclusivamente en pruebas.
final class RelojPruebas extends Clock {

    private final AtomicReference<Instant> momento;
    private final ZoneId zona;

    // Crea un reloj de pruebas con una fecha inicial.
    RelojPruebas(Instant momentoInicial) {

        this(
            new AtomicReference<>(
                Objects.requireNonNull(momentoInicial)
            ),
            ZoneOffset.UTC
        );
    }

    // Permite compartir el momento entre diferentes zonas.
    private RelojPruebas(
            AtomicReference<Instant> momento,
            ZoneId zona) {

        this.momento = momento;
        this.zona = Objects.requireNonNull(zona);
    }

    // Devuelve la zona horaria utilizada.
    @Override
    public ZoneId getZone() {

        return zona;
    }

    // Devuelve el reloj con otra zona horaria.
    @Override
    public Clock withZone(ZoneId nuevaZona) {

        return new RelojPruebas(
            momento,
            nuevaZona
        );
    }

    // Devuelve el momento actual simulado.
    @Override
    public Instant instant() {

        return momento.get();
    }

    // Simula el transcurso de una cantidad de tiempo.
    void avanzar(Duration duracion) {

        Objects.requireNonNull(duracion);

        if (duracion.isNegative()) {

            throw new IllegalArgumentException(
                "La duración no puede ser negativa"
            );
        }

        momento.updateAndGet(
            actual -> actual.plus(duracion)
        );
    }
}
