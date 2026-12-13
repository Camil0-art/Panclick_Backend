
package com.panclick.security;

// Componentes para gestionar respuestas HTTP.
import java.io.IOException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// Componentes de seguridad de Spring.
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.InvalidCsrfTokenException;
import org.springframework.security.web.csrf.MissingCsrfTokenException;

// Gestiona las solicitudes rechazadas por Spring Security.
public class ManejadorCsrf
        implements AccessDeniedHandler {

    // Procesa los errores de acceso y protección CSRF.
    @Override
    public void handle(
            HttpServletRequest request,
            HttpServletResponse response,
            AccessDeniedException excepcion)
            throws IOException {

        // Evita modificar una respuesta que ya fue enviada.
        if (response.isCommitted()) {
            return;
        }

        // Configura la respuesta HTTP.
        response.setStatus(
            HttpServletResponse.SC_FORBIDDEN
        );

        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        // Evita almacenar respuestas de seguridad en caché.
        response.setHeader(
            "Cache-Control",
            "no-store"
        );

        // Comprueba si el error corresponde
        // a la protección CSRF.
        if (excepcion instanceof MissingCsrfTokenException
                || excepcion instanceof InvalidCsrfTokenException) {

            response.getWriter().write("""
                {
                    "codigo": "CSRF_INVALIDO",
                    "mensaje": "El token de seguridad no es válido o ha expirado"
                }
                """);

            return;
        }

        // Devuelve un mensaje genérico cuando el usuario
        // no tiene permisos para realizar la operación.
        response.getWriter().write("""
            {
                "codigo": "ACCESO_DENEGADO",
                "mensaje": "No tienes permisos para realizar esta operación"
            }
            """);
    }
}
