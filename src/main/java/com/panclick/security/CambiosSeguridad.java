package com.panclick.security;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.springframework.stereotype.Service;
import com.panclick.usuarios.model.TipoVerificacion;
import com.panclick.usuarios.repository.RecuperacionContrasenaRepository;
import com.panclick.usuarios.repository.VerificacionCorreoRepository;

// Coordina la invalidación de credenciales pendientes dentro de la transacción del titular.
@Service
public class CambiosSeguridad {
    private final RegistroSesiones sesiones;
    private final VerificacionCorreoRepository verificaciones;
    private final RecuperacionContrasenaRepository recuperaciones;
    private final Clock reloj;

    // Recibe los repositorios que participan en la misma transacción.
    public CambiosSeguridad(RegistroSesiones sesiones, VerificacionCorreoRepository verificaciones,
            RecuperacionContrasenaRepository recuperaciones, Clock reloj) {
        this.sesiones = sesiones;
        this.verificaciones = verificaciones;
        this.recuperaciones = recuperaciones;
        this.reloj = reloj.withZone(ZoneId.of("America/Bogota"));
    }

    // Un cambio de identidad o permisos invalida ambas clases de token.
    public void invalidarTodo(Long id) {
        recuperaciones.invalidarTokensVigentes(id, LocalDateTime.now(reloj));
        invalidarVerificacionesYSesiones(id);
    }

    // Contraseña nueva o identidad modificada requieren una nueva autenticación.
    public void invalidarVerificacionesYSesiones(Long id) {
        var ahora = LocalDateTime.now(reloj);
        for (TipoVerificacion tipo : TipoVerificacion.values()) {
            verificaciones.invalidarTokensVigentes(id, tipo, ahora);
        }
        sesiones.revocarAlConfirmar(id);
    }
}
