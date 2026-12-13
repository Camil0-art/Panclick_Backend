package com.panclick.catalogo.service;

import com.panclick.security.UsuarioAutenticado;
import com.panclick.usuarios.model.Usuario;
import com.panclick.usuarios.repository.UsuarioRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

// Comprueba la autoridad actual y mantiene el bloqueo del actor durante cada escritura.
@Component
public class ActorCatalogo {
    private final UsuarioRepository usuarios;
    public ActorCatalogo(UsuarioRepository usuarios) { this.usuarios = usuarios; }

    public Usuario administrador(boolean escritura) {
        return validar(escritura, java.util.Set.of("ADMINISTRADOR"));
    }

    // El vendedor puede consultar cantidades y alertas con una cuenta aún habilitada.
    public void lectorInventario() {
        validar(false, java.util.Set.of("ADMINISTRADOR", "VENDEDOR"));
    }

    // El carrito se identifica desde la sesión. En escrituras el bloqueo del usuario
    // serializa también la primera alta, cuando aún no hay una fila de carrito.
    public Usuario clienteCarrito(boolean escritura) {
        return validar(escritura, java.util.Set.of("CLIENTE"));
    }

    // Revalida al responsable y mantiene su bloqueo durante las escrituras de pedidos.
    public Usuario participantePedidos(boolean escritura) {
        return validar(escritura, java.util.Set.of("CLIENTE", "VENDEDOR", "ADMINISTRADOR"));
    }

    private Usuario validar(boolean escritura, java.util.Set<String> roles) {
        var sesion = SecurityContextHolder.getContext().getAuthentication();
        if (sesion == null || !sesion.isAuthenticated() || !(sesion.getPrincipal() instanceof UsuarioAutenticado actor)
                || !roles.contains(actor.getRol())) throw new AccessDeniedException("Acceso denegado");
        var cuenta = escritura ? usuarios.buscarPorIdConBloqueo(actor.getIdUsuario()) : usuarios.findById(actor.getIdUsuario());
        return cuenta.filter(u -> Boolean.TRUE.equals(u.getEstaActivo()) && Boolean.TRUE.equals(u.getCorreoVerificado())
                && actor.getRol().equals(u.getRol().getNombre())).orElseThrow(() -> new AccessDeniedException("Acceso denegado"));
    }
}
