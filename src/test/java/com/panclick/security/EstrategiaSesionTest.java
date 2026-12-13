
package com.panclick.security;

// Herramientas para controlar el tiempo.
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

// Herramientas de pruebas unitarias.
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// Componentes simulados de HTTP.
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;

// Componentes de autenticación y sesiones.
import org.springframework.security.core.Authentication;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;

// Componentes de protección CSRF.
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;

// Configuración de seguridad de Panclick.
import com.panclick.config.SecurityConfig;

class EstrategiaSesionTest {

    // Fecha fija para comprobar el inicio de sesión.
    private static final Instant AHORA =
            Instant.parse("2026-12-08T17:00:00Z");

    private SessionAuthenticationStrategy estrategia;

    private MockHttpServletRequest request;
    private MockHttpServletResponse response;

    // Prepara la estrategia real de Panclick.
    @BeforeEach
    void prepararPruebas() {

        SecurityConfig configuracion =
                new SecurityConfig();

        Clock reloj = Clock.fixed(
            AHORA,
            ZoneOffset.UTC
        );

        // Prepara el repositorio de tokens CSRF.
        CsrfTokenRepository repositorioCsrf =
                configuracion.csrfTokenRepository();

        // Prepara el manejador de tokens enmascarados.
        XorCsrfTokenRequestAttributeHandler manejadorCsrf =
                configuracion.csrfTokenRequestHandler();

        // Configura la estrategia de sesión junto
        // con los nuevos componentes de protección CSRF.
        estrategia =
                configuracion.sessionAuthenticationStrategy(
                    reloj,
                    repositorioCsrf,
                    manejadorCsrf
                );

        request = new MockHttpServletRequest();
        response = new MockHttpServletResponse();
    }

    // Crea una autenticación con el rol indicado.
    private Authentication crearAutenticacion(
            String rol) {

        UsuarioAutenticado usuario =
                new UsuarioAutenticado(
                    1L,
                    "usuario@ejemplo.com",
                    rol
                );

        return UsernamePasswordAuthenticationToken
                .authenticated(
                    usuario,
                    null,
                    usuario.getAuthorities()
                );
    }

    // CP-SEG05-14: crea una sesión después de autenticarse.
    @Test
    void debeCrearSesionCuandoNoExiste() {

        assertNull(request.getSession(false));

        estrategia.onAuthentication(
            crearAutenticacion("CLIENTE"),
            request,
            response
        );

        assertNotNull(request.getSession(false));
    }

    // CP-SEG05-15: registra la fecha de autenticación.
    @Test
    void debeRegistrarFechaDeInicio() {

        estrategia.onAuthentication(
            crearAutenticacion("CLIENTE"),
            request,
            response
        );

        assertEquals(
            AHORA,
            request.getSession(false).getAttribute(
                ControlSesionFilter.ATRIBUTO_INICIO_SESION
            )
        );
    }

    // CP-SEG05-16: renueva el identificador
    // de una sesión existente.
    @Test
    void debeRenovarIdentificadorDeSesion() {

        MockHttpSession sesion =
                new MockHttpSession();

        request.setSession(sesion);

        request.setRequestedSessionId(
            sesion.getId()
        );

        request.setRequestedSessionIdValid(true);

        String identificadorAnterior =
                sesion.getId();

        estrategia.onAuthentication(
            crearAutenticacion("CLIENTE"),
            request,
            response
        );

        String identificadorNuevo =
                request.getSession(false).getId();

        assertNotEquals(
            identificadorAnterior,
            identificadorNuevo
        );
    }

    // CP-SEG05-17: registra un nuevo inicio
    // después de una nueva autenticación correcta.
    @Test
    void debeActualizarFechaAlAutenticarseNuevamente() {

        MockHttpSession sesion =
                new MockHttpSession();

        sesion.setAttribute(
            ControlSesionFilter.ATRIBUTO_INICIO_SESION,
            AHORA.minusSeconds(3600)
        );

        request.setSession(sesion);

        estrategia.onAuthentication(
            crearAutenticacion("CLIENTE"),
            request,
            response
        );

        assertEquals(
            AHORA,
            request.getSession(false).getAttribute(
                ControlSesionFilter.ATRIBUTO_INICIO_SESION
            )
        );
    }

    // CP-SEG05-18: permite crear sesiones de administradores.
    @Test
    void debeCrearSesionDeAdministrador() {

        estrategia.onAuthentication(
            crearAutenticacion("ADMINISTRADOR"),
            request,
            response
        );

        assertNotNull(request.getSession(false));

        assertEquals(
            AHORA,
            request.getSession(false).getAttribute(
                ControlSesionFilter.ATRIBUTO_INICIO_SESION
            )
        );
    }

    // CP-SEG05-19: permite crear sesiones de vendedores.
    @Test
    void debeCrearSesionDeVendedor() {

        estrategia.onAuthentication(
            crearAutenticacion("VENDEDOR"),
            request,
            response
        );

        assertNotNull(request.getSession(false));

        assertEquals(
            AHORA,
            request.getSession(false).getAttribute(
                ControlSesionFilter.ATRIBUTO_INICIO_SESION
            )
        );
    }

    // CP-SEG05-20: permite crear sesiones de clientes.
    @Test
    void debeCrearSesionDeCliente() {

        estrategia.onAuthentication(
            crearAutenticacion("CLIENTE"),
            request,
            response
        );

        assertNotNull(request.getSession(false));

        assertEquals(
            AHORA,
            request.getSession(false).getAttribute(
                ControlSesionFilter.ATRIBUTO_INICIO_SESION
            )
        );
    }
}
