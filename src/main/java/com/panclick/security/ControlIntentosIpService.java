package com.panclick.security;

// Herramientas para controlar el tiempo.
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

// Herramientas para almacenar las solicitudes.
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

// Componentes de Spring.
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

// Controla la cantidad de solicitudes por dirección IP.
@Service
public class ControlIntentosIpService {

    private final Clock reloj;

    // Configuración de los límites de autenticación.
    private final int maximoAutenticacion;
    private final Duration periodoAutenticacion;

    // Configuración de los límites de recuperación.
    private final int maximoRecuperacion;
    private final Duration periodoRecuperacion;

    // Limita la cantidad de direcciones almacenadas.
    private final int maximoRegistros;

    // Almacena las solicitudes de autenticación.
    private final Map<String, RegistroSolicitudes>
            registrosAutenticacion = new HashMap<>();

    // Almacena las solicitudes de recuperación.
    private final Map<String, RegistroSolicitudes>
            registrosRecuperacion = new HashMap<>();

    // Representa las solicitudes realizadas durante un periodo.
    private record RegistroSolicitudes(
        int cantidad,
        Instant inicioPeriodo
    ) {}

    // Recibe el reloj y los límites configurados.
    public ControlIntentosIpService(
            Clock reloj,

            @Value("${panclick.seguridad.ip.autenticacion.maximo:50}")
            int maximoAutenticacion,

            @Value("${panclick.seguridad.ip.autenticacion.periodo:15m}")
            Duration periodoAutenticacion,

            @Value("${panclick.seguridad.ip.recuperacion.maximo:20}")
            int maximoRecuperacion,

            @Value("${panclick.seguridad.ip.recuperacion.periodo:15m}")
            Duration periodoRecuperacion,

            @Value("${panclick.seguridad.ip.maximo-registros:10000}")
            int maximoRegistros) {

        this.reloj = Objects.requireNonNull(reloj);

        // Comprueba que los límites sean válidos.
        if (maximoAutenticacion <= 0
                || maximoRecuperacion <= 0
                || maximoRegistros <= 0) {

            throw new IllegalArgumentException(
                "Los límites de solicitudes deben ser positivos"
            );
        }

        // Comprueba que los periodos sean válidos.
        validarPeriodo(periodoAutenticacion);
        validarPeriodo(periodoRecuperacion);

        this.maximoAutenticacion = maximoAutenticacion;
        this.periodoAutenticacion = periodoAutenticacion;

        this.maximoRecuperacion = maximoRecuperacion;
        this.periodoRecuperacion = periodoRecuperacion;

        this.maximoRegistros = maximoRegistros;
    }

    // Comprueba y registra una solicitud de autenticación.
    public synchronized boolean permitirAutenticacion(
            String direccionIp) {

        return registrarSolicitud(
            direccionIp,
            registrosAutenticacion,
            maximoAutenticacion,
            periodoAutenticacion
        );
    }

    // Comprueba y registra una solicitud de recuperación.
    public synchronized boolean permitirRecuperacion(
            String direccionIp) {

        return registrarSolicitud(
            direccionIp,
            registrosRecuperacion,
            maximoRecuperacion,
            periodoRecuperacion
        );
    }

    // Registra una solicitud si no supera el límite.
    private boolean registrarSolicitud(
            String direccionIp,
            Map<String, RegistroSolicitudes> registros,
            int maximo,
            Duration periodo) {

        // Rechaza direcciones ausentes o demasiado largas.
        if (direccionIp == null
                || direccionIp.isBlank()
                || direccionIp.length() > 128) {

            return false;
        }

        // Elimina espacios innecesarios.
        String clave = direccionIp.strip();

        // Obtiene el momento actual.
        Instant ahora = reloj.instant();

        // Elimina los registros cuyo periodo ha terminado.
        registros.entrySet().removeIf(entrada ->

            !ahora.isBefore(
                entrada.getValue()
                    .inicioPeriodo()
                    .plus(periodo)
            )
        );

        // Consulta las solicitudes anteriores de la dirección.
        RegistroSolicitudes anterior =
                registros.get(clave);

        // Registra la primera solicitud de una dirección.
        if (anterior == null) {

            // Impide el crecimiento ilimitado del mapa.
            if (registros.size() >= maximoRegistros) {

                return false;
            }

            registros.put(
                clave,
                new RegistroSolicitudes(1, ahora)
            );

            return true;
        }

        // Rechaza las solicitudes que superan el límite.
        if (anterior.cantidad() >= maximo) {

            return false;
        }

        // Incrementa la cantidad de solicitudes.
        registros.put(
            clave,
            new RegistroSolicitudes(
                anterior.cantidad() + 1,
                anterior.inicioPeriodo()
            )
        );

        return true;
    }

    // Valida la duración de los periodos configurados.
    private void validarPeriodo(Duration periodo) {

        if (periodo == null
                || periodo.isZero()
                || periodo.isNegative()) {

            throw new IllegalArgumentException(
                "El periodo debe ser mayor que cero"
            );
        }
    }
}