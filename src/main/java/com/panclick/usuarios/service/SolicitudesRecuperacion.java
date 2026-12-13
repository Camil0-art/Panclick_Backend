package com.panclick.usuarios.service;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Service;
import com.panclick.security.ControlIntentosIpService;
import com.panclick.security.LimiteRecuperacionCorreo;
import com.panclick.usuarios.dto.SolicitudRecuperacionDTO;

// Separa el tiempo de respuesta HTTP de la consulta de la cuenta y la entrega.
@Service
public class SolicitudesRecuperacion {
    private final ControlIntentosIpService ips;
    private final LimiteRecuperacionCorreo correos;
    private final TaskExecutor tareas;
    private final RecuperacionContrasenaService recuperacion;
    private final EntregaCorreo entrega;
    private static final System.Logger LOG = System.getLogger(SolicitudesRecuperacion.class.getName());

    // La cola acotada limita el trabajo pendiente bajo carga.
    public SolicitudesRecuperacion(ControlIntentosIpService ips, LimiteRecuperacionCorreo correos,
            @Qualifier("tareasRecuperacion") TaskExecutor tareas,
            RecuperacionContrasenaService recuperacion, EntregaCorreo entrega) {
        this.ips = ips;
        this.correos = correos;
        this.tareas = tareas;
        this.recuperacion = recuperacion;
        this.entrega = entrega;
    }

    // Aplica ambos límites antes de realizar cualquier consulta o generar un token.
    public void solicitar(SolicitudRecuperacionDTO datos, String ip) {
        if (!ips.permitirRecuperacion(ip) || !correos.permitir(datos.correo())) return;
        try {
            tareas.execute(() -> procesar(datos));
        } catch (TaskRejectedException saturada) {
            LOG.log(System.Logger.Level.WARNING, "Cola de recuperación ocupada");
        }
    }

    // El proxy confirma la transacción antes de entregar el secreto al canal privado.
    private void procesar(SolicitudRecuperacionDTO datos) {
        try {
            recuperacion.solicitarRecuperacion(datos).ifPresent(r ->
                    entrega.entregar(r.correo(), EntregaCorreo.Motivo.RECUPERACION, r.token()));
        } catch (RuntimeException fallo) {
            LOG.log(System.Logger.Level.ERROR, "Falló el procesamiento de una recuperación");
        }
    }
}
