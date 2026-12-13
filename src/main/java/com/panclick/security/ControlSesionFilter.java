
// Paquete de seguridad de Panclick.
package com.panclick.security;

// Herramientas para controlar el tiempo de las sesiones.
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

// Componentes para gestionar las peticiones HTTP.
import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

// Componentes de Spring Security.
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;

// Permite ejecutar el filtro una vez por petición.
import org.springframework.web.filter.OncePerRequestFilter;

// Filtro encargado de controlar la duración máxima
// de las sesiones autenticadas de Panclick.
public class ControlSesionFilter
        extends OncePerRequestFilter {

    // Nombre del atributo que almacena el inicio de sesión.
    public static final String ATRIBUTO_INICIO_SESION =
            "PANCLICK_INICIO_SESION";

    // Duración máxima permitida para una sesión.
    private final Duration duracionMaxima;

    // Reloj utilizado para consultar el tiempo actual.
    private final Clock reloj;

    // Componente encargado de invalidar la sesión
    // y limpiar el contexto de seguridad.
    private final SecurityContextLogoutHandler logoutHandler =
            new SecurityContextLogoutHandler();

    // Constructor del filtro.
    public ControlSesionFilter(
            Duration duracionMaxima,
            Clock reloj) {

        this.duracionMaxima =
                Objects.requireNonNull(duracionMaxima);

        this.reloj =
                Objects.requireNonNull(reloj);

        // Evita configurar una duración inválida.
        if (duracionMaxima.isZero()
                || duracionMaxima.isNegative()) {

            throw new IllegalArgumentException(
                "La duración máxima debe ser mayor que cero"
            );
        }
    }

    // Ejecuta la validación de seguridad en cada petición.
    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        // Obtiene la autenticación actual.
        Authentication autenticacion =
                SecurityContextHolder.getContext()
                    .getAuthentication();

        // Permite continuar cuando no existe
        // un usuario autenticado de Panclick.
        if (autenticacion == null
                || !autenticacion.isAuthenticated()
                || !(autenticacion.getPrincipal()
                    instanceof UsuarioAutenticado)) {

            filterChain.doFilter(request, response);
            return;
        }

        // Obtiene la sesión existente sin crear una nueva.
        HttpSession sesion =
                request.getSession(false);

        // Una autenticación basada en sesiones debe
        // contar con una sesión HTTP válida.
        if (sesion == null) {

            finalizarSesion(
                request,
                response,
                autenticacion
            );

            return;
        }

        // Obtiene la fecha en que comenzó la autenticación.
        Object atributoInicio;
        try {
            atributoInicio = sesion.getAttribute(ATRIBUTO_INICIO_SESION);
        } catch (IllegalStateException revocada) {
            // Otra petición pudo revocar la sesión después de obtener la referencia.
            finalizarSesion(request, response, autenticacion);
            return;
        }

        // Rechaza sesiones sin una fecha de inicio válida.
        // Evita reiniciar accidentalmente el límite de 24 horas.
        if (!(atributoInicio instanceof Instant inicioSesion)) {

            finalizarSesion(
                request,
                response,
                autenticacion
            );

            return;
        }

        // Obtiene la fecha y hora actual.
        Instant ahora = reloj.instant();

        // Calcula el momento en que debe vencer la sesión.
        Instant fechaExpiracion =
                inicioSesion.plus(duracionMaxima);

        // Rechaza fechas futuras o sesiones vencidas.
        if (inicioSesion.isAfter(ahora)
                || !ahora.isBefore(fechaExpiracion)) {

            finalizarSesion(
                request,
                response,
                autenticacion
            );

            return;
        }

        // Continúa con los demás filtros de Spring Security.
        filterChain.doFilter(request, response);
    }

    // Invalida una sesión que ya no cumple las reglas.
    private void finalizarSesion(
            HttpServletRequest request,
            HttpServletResponse response,
            Authentication autenticacion)
            throws IOException {

        // Invalida la sesión y elimina la autenticación.
        try {
            logoutHandler.logout(request, response, autenticacion);
        } catch (IllegalStateException yaCerrada) {
            // La sesión ya fue destruida. Aún debemos limpiar la identidad de este hilo.
            SecurityContextHolder.clearContext();
        }

        // Evita almacenar la respuesta de seguridad en caché.
        response.setHeader(
            "Cache-Control",
            "no-store"
        );

        // Informa que es necesario volver a autenticarse.
        response.setStatus(
            HttpServletResponse.SC_UNAUTHORIZED
        );

        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        // Devuelve un mensaje genérico al cliente.
        response.getWriter().write("""
            {
                "mensaje": "La sesión no es válida o ha expirado"
            }
            """);
    }
}
