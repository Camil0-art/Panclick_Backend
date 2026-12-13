package com.panclick.security;

import java.util.ArrayDeque;

// Herramientas para controlar el tiempo.
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

// Herramientas para almacenar y gestionar los intentos.
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

// Componentes de Spring.
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;

// Gestiona los intentos de autenticación y los bloqueos temporales.
@Service
public class ControlIntentosService {

    // Configuración inicial de los intentos de autenticación.
    private static final int MAXIMO_INTENTOS = 5;

    private static final Duration PERIODO =
            Duration.ofMinutes(15);

    private static final Duration DURACION_BLOQUEO =
            Duration.ofMinutes(15);

    // Limita el crecimiento del almacenamiento en memoria.
    private static final int MAXIMO_REGISTROS = 10_000;

    // Cantidad fija de bloqueos para controlar la concurrencia.
    private static final int CANTIDAD_BLOQUEOS = 256;

    private final Clock reloj;

    // Permite sincronizar los intentos asociados al mismo correo.
    private final Object[] bloqueos =
            new Object[CANTIDAD_BLOQUEOS];

    // Almacena los intentos asociados a cada correo.
    private final Map<String, RegistroIntentos> registros =
            new HashMap<>();

    // Representa los intentos de autenticación de un correo.
    private static final class RegistroIntentos {
        // Solo conserva las marcas vigentes, hasta cinco por correo.
        final ArrayDeque<Instant> fallos = new ArrayDeque<>(MAXIMO_INTENTOS);
        Instant bloqueadoHasta;
        boolean reservado;
    }

    // Recibe el reloj e inicializa los bloqueos de concurrencia.
    public ControlIntentosService(Clock reloj) {

        this.reloj = Objects.requireNonNull(reloj);

        for (int i = 0; i < bloqueos.length; i++) {

            bloqueos[i] = new Object();
        }
    }

    // Ejecuta la autenticación controlando los intentos simultáneos.
    public <T> T ejecutarIntento(
            String correo,
            Supplier<T> operacion) {

        String clave;

        try {

            clave = normalizarCorreo(correo);

        } catch (IllegalArgumentException excepcion) {

            throw new BadCredentialsException(
                "Correo o contraseña incorrectos"
            );
        }

        Objects.requireNonNull(operacion);

        // El mismo correo siempre utiliza el mismo bloqueo.
        int indice = Math.floorMod(
            clave.hashCode(),
            bloqueos.length
        );

        synchronized (bloqueos[indice]) {

            // Comprueba el límite y reserva espacio para el intento.
            if (!reservarIntento(clave)) {

                throw new BadCredentialsException(
                    "Correo o contraseña incorrectos"
                );
            }

            try {

                // Ejecuta la validación de las credenciales.
                T resultado = operacion.get();

                // Una autenticación correcta elimina los fallos.
                registrarExito(clave);

                return resultado;

            } catch (BadCredentialsException excepcion) {

                // Registra únicamente los rechazos de autenticación.
                registrarFallo(clave);

                throw new BadCredentialsException(
                    "Correo o contraseña incorrectos"
                );
            } finally {
                liberarReserva(clave);
            }
        }
    }

    // Un error técnico libera el cupo sin convertirlo en un fallo de contraseña.
    private synchronized void liberarReserva(String clave) {
        RegistroIntentos registro = registros.get(clave);
        if (registro != null) {
            registro.reservado = false;
            if (registro.fallos.isEmpty()) registros.remove(clave);
        }
    }

    // Reserva espacio sin superar el límite de almacenamiento.
    private synchronized boolean reservarIntento(
            String correo) {

        if (!puedeIntentar(correo)) {

            return false;
        }

        registros.computeIfAbsent(correo, clave -> new RegistroIntentos()).reservado = true;
        return true;
    }

    // Comprueba si un correo puede intentar autenticarse.
    public synchronized boolean puedeIntentar(
            String correo) {

        String clave = normalizarCorreo(correo);

        Instant ahora = reloj.instant();

        limpiarRegistrosExpirados(ahora);

        RegistroIntentos registro =
                registros.get(clave);

        if (registro == null) {

            return registros.size() < MAXIMO_REGISTROS;
        }

        return registro.bloqueadoHasta == null
                || !ahora.isBefore(
                    registro.bloqueadoHasta
                );
    }

    // Registra un intento de autenticación fallido.
    public synchronized void registrarFallo(
            String correo) {

        String clave = normalizarCorreo(correo);

        Instant ahora = reloj.instant();

        limpiarRegistrosExpirados(ahora);

        RegistroIntentos anterior =
                registros.get(clave);

        // Evita ampliar continuamente un bloqueo existente.
        if (anterior != null
                && anterior.bloqueadoHasta != null
                && ahora.isBefore(
                    anterior.bloqueadoHasta
                )) {

            return;
        }

        // Evita superar el límite de almacenamiento.
        if (anterior == null
                && registros.size() >= MAXIMO_REGISTROS) {

            return;
        }

        RegistroIntentos registro = registros.computeIfAbsent(clave, k -> new RegistroIntentos());
        registro.fallos.addLast(ahora);
        if (registro.fallos.size() >= MAXIMO_INTENTOS) {
            registro.bloqueadoHasta = ahora.plus(DURACION_BLOQUEO);
        }
    }

    // Elimina los intentos después de una autenticación correcta.
    public synchronized void registrarExito(
            String correo) {

        registros.remove(
            normalizarCorreo(correo)
        );
    }

    // Consulta la cantidad de intentos fallidos vigentes.
    public synchronized int consultarIntentos(
            String correo) {

        String clave = normalizarCorreo(correo);

        limpiarRegistrosExpirados(
            reloj.instant()
        );

        RegistroIntentos registro =
                registros.get(clave);

        return registro == null
                ? 0
                : registro.fallos.size();
    }

    // Consulta si existe un bloqueo temporal vigente.
    public synchronized boolean estaBloqueado(
            String correo) {

        String clave = normalizarCorreo(correo);

        Instant ahora = reloj.instant();

        limpiarRegistrosExpirados(ahora);

        RegistroIntentos registro =
                registros.get(clave);

        return registro != null
                && registro.bloqueadoHasta != null
                && ahora.isBefore(
                    registro.bloqueadoHasta
                );
    }

    // Elimina los registros que ya no están vigentes.
    private void limpiarRegistrosExpirados(
            Instant ahora) {

        Iterator<RegistroIntentos> iterador =
                registros.values().iterator();

        while (iterador.hasNext()) {

            RegistroIntentos registro =
                    iterador.next();

            if (registro.bloqueadoHasta != null && !ahora.isBefore(registro.bloqueadoHasta)) {
                registro.bloqueadoHasta = null;
                registro.fallos.clear();
            }
            // Durante el bloqueo, los cinco fallos se conservan hasta el desbloqueo.
            if (registro.bloqueadoHasta == null) {
                while (!registro.fallos.isEmpty() && !registro.fallos.getFirst().plus(PERIODO).isAfter(ahora)) {
                    registro.fallos.removeFirst();
                }
                if (!registro.reservado && registro.fallos.isEmpty()) iterador.remove();
            }
        }
    }

    // Normaliza el correo para evitar que las mayúsculas
    // o los espacios permitan evadir el contador.
    private String normalizarCorreo(
            String correo) {

        if (correo == null
                || correo.isBlank()) {

            throw new IllegalArgumentException(
                "El correo es obligatorio"
            );
        }

        String correoNormalizado =
                correo.strip()
                    .toLowerCase(Locale.ROOT);

        if (correoNormalizado.length() > 254) {

            throw new IllegalArgumentException(
                "El correo supera la longitud permitida"
            );
        }

        return correoNormalizado;
    }
}