
package com.panclick.security;

// Importaciones para controlar el tiempo.
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

// Herramientas de pruebas unitarias.
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// Componentes simulados de peticiones y sesiones HTTP.
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockFilterChain;

// Componentes de autenticación.
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class ControlSesionFilterTest {

    // Fecha fija para ejecutar las pruebas sin esperar 24 horas.
    private static final Instant AHORA =
            Instant.parse("2026-12-08T17:00:00Z");

    private ControlSesionFilter filtro;
    private MockHttpServletRequest request;
    private MockHttpServletResponse response;
    private MockFilterChain cadena;

    // Prepara los componentes antes de cada prueba.
    @BeforeEach
    void prepararPruebas() {

        SecurityContextHolder.clearContext();

        Clock reloj = Clock.fixed(
            AHORA,
            ZoneOffset.UTC
        );

        filtro = new ControlSesionFilter(
            Duration.ofHours(24),
            reloj
        );

        request = new MockHttpServletRequest();
        response = new MockHttpServletResponse();
        cadena = new MockFilterChain();
    }

    // Limpia la autenticación después de cada prueba.
    @AfterEach
    void limpiarContexto() {

        SecurityContextHolder.clearContext();
    }

    // Simula un cliente autenticado de Panclick.
    private void autenticarUsuario() {

        UsuarioAutenticado usuario =
                new UsuarioAutenticado(
                    1L,
                    "cliente@ejemplo.com",
                    "CLIENTE"
                );

        var autenticacion =
                UsernamePasswordAuthenticationToken
                    .authenticated(
                        usuario,
                        null,
                        usuario.getAuthorities()
                    );

        SecurityContextHolder.getContext()
            .setAuthentication(autenticacion);
    }

    // Crea una sesión con una fecha de autenticación.
    private MockHttpSession crearSesion(
            Instant inicio) {

        MockHttpSession sesion =
                new MockHttpSession();

        sesion.setAttribute(
            ControlSesionFilter.ATRIBUTO_INICIO_SESION,
            inicio
        );

        request.setSession(sesion);

        return sesion;
    }

    // Comprueba que una sesión inválida sea rechazada.
    private void comprobarRechazo()
            throws Exception {

        filtro.doFilter(
            request,
            response,
            cadena
        );

        assertEquals(401, response.getStatus());

        assertNull(cadena.getRequest());

        assertNull(
            SecurityContextHolder.getContext()
                .getAuthentication()
        );

        assertEquals(
            "no-store",
            response.getHeader("Cache-Control")
        );
    }

    // CP-SEG05-01: permite peticiones de visitantes.
    @Test
    void debePermitirVisitanteSinSesion()
            throws Exception {

        filtro.doFilter(request, response, cadena);

        assertSame(request, cadena.getRequest());
        assertEquals(200, response.getStatus());
        assertNull(request.getSession(false));
    }

    // CP-SEG05-02: permite una sesión recién iniciada.
    @Test
    void debePermitirSesionReciente()
            throws Exception {

        autenticarUsuario();

        MockHttpSession sesion =
                crearSesion(AHORA);

        filtro.doFilter(request, response, cadena);

        assertEquals(200, response.getStatus());
        assertSame(request, cadena.getRequest());
        assertFalse(sesion.isInvalid());
    }

    // CP-SEG05-03: permite una sesión menor a 24 horas.
    @Test
    void debePermitirSesionAntesDelLimite()
            throws Exception {

        autenticarUsuario();

        crearSesion(
            AHORA.minus(Duration.ofHours(24))
                 .plusSeconds(1)
        );

        filtro.doFilter(request, response, cadena);

        assertEquals(200, response.getStatus());
        assertSame(request, cadena.getRequest());
    }

    // CP-SEG05-04: rechaza una sesión de exactamente 24 horas.
    @Test
    void debeRechazarSesionAlCumplir24Horas()
            throws Exception {

        autenticarUsuario();

        MockHttpSession sesion = crearSesion(
            AHORA.minus(Duration.ofHours(24))
        );

        comprobarRechazo();

        assertTrue(sesion.isInvalid());
    }

    // CP-SEG05-05: rechaza sesiones superiores a 24 horas.
    @Test
    void debeRechazarSesionExpirada()
            throws Exception {

        autenticarUsuario();

        MockHttpSession sesion = crearSesion(
            AHORA.minus(Duration.ofHours(25))
        );

        comprobarRechazo();

        assertTrue(sesion.isInvalid());
    }

    // CP-SEG05-06: rechaza una autenticación sin sesión.
    @Test
    void debeRechazarAutenticacionSinSesion()
            throws Exception {

        autenticarUsuario();

        comprobarRechazo();

        assertNull(request.getSession(false));
    }

    // CP-SEG05-07: rechaza sesiones sin fecha de inicio.
    @Test
    void debeRechazarSesionSinFechaDeInicio()
            throws Exception {

        autenticarUsuario();

        MockHttpSession sesion =
                new MockHttpSession();

        request.setSession(sesion);

        comprobarRechazo();

        assertTrue(sesion.isInvalid());
    }

    // CP-SEG05-08: rechaza atributos con tipos incorrectos.
    @Test
    void debeRechazarFechaConTipoIncorrecto()
            throws Exception {

        autenticarUsuario();

        MockHttpSession sesion =
                new MockHttpSession();

        sesion.setAttribute(
            ControlSesionFilter.ATRIBUTO_INICIO_SESION,
            "fecha incorrecta"
        );

        request.setSession(sesion);

        comprobarRechazo();

        assertTrue(sesion.isInvalid());
    }

    // CP-SEG05-09: rechaza fechas de autenticación futuras.
    @Test
    void debeRechazarFechaFutura()
            throws Exception {

        autenticarUsuario();

        MockHttpSession sesion =
                crearSesion(AHORA.plusSeconds(60));

        comprobarRechazo();

        assertTrue(sesion.isInvalid());
    }

    // CP-SEG05-10: las peticiones no reinician
    // el límite máximo de duración de la sesión.
    @Test
    void noDebeModificarFechaDeInicio()
            throws Exception {

        autenticarUsuario();

        Instant inicio =
                AHORA.minus(Duration.ofHours(5));

        MockHttpSession sesion =
                crearSesion(inicio);

        filtro.doFilter(request, response, cadena);

        assertEquals(
            inicio,
            sesion.getAttribute(
                ControlSesionFilter.ATRIBUTO_INICIO_SESION
            )
        );
    }

    // CP-SEG05-11: rechaza una duración máxima de cero.
    @Test
    void debeRechazarDuracionCero() {

        assertThrows(
            IllegalArgumentException.class,
            () -> new ControlSesionFilter(
                Duration.ZERO,
                Clock.systemUTC()
            )
        );
    }

    // CP-SEG05-12: rechaza duraciones negativas.
    @Test
    void debeRechazarDuracionNegativa() {

        assertThrows(
            IllegalArgumentException.class,
            () -> new ControlSesionFilter(
                Duration.ofHours(-1),
                Clock.systemUTC()
            )
        );
    }

    // CP-SEG05-13: comprueba el mensaje de sesión expirada.
    @Test
    void debeDevolverMensajeDeSesionExpirada()
            throws Exception {

        autenticarUsuario();

        crearSesion(
            AHORA.minus(Duration.ofHours(25))
        );

        comprobarRechazo();

        assertTrue(
            response.getContentAsString()
                .contains(
                    "La sesión no es válida o ha expirado"
                )
        );

        assertTrue(
            response.getContentType()
                .startsWith("application/json")
        );
    }
}
