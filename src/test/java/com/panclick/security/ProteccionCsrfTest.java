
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
import org.springframework.mock.web.MockFilterChain;

// Componentes de autenticación.
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

// Componentes de protección CSRF.
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;

// Configuración de seguridad de Panclick.
import com.panclick.config.SecurityConfig;

class ProteccionCsrfTest {

    private SecurityConfig configuracion;
    private CsrfTokenRepository repositorio;
    private XorCsrfTokenRequestAttributeHandler manejadorToken;
    private ManejadorCsrf manejadorErrores;
    private CsrfFilter filtro;

    // Prepara los componentes reales antes de cada prueba.
    @BeforeEach
    void prepararPruebas() {

        configuracion = new SecurityConfig();

        repositorio =
                configuracion.csrfTokenRepository();

        manejadorToken =
                configuracion.csrfTokenRequestHandler();

        manejadorErrores =
                configuracion.manejadorCsrf();

        filtro = new CsrfFilter(repositorio);

        filtro.setRequestHandler(
            manejadorToken
        );

        filtro.setAccessDeniedHandler(
            manejadorErrores
        );
    }

    // Crea una petición HTTP simulada.
    private MockHttpServletRequest crearPeticion(
            String metodo) {

        return new MockHttpServletRequest(
            metodo,
            "/api/pruebas"
        );
    }

    // Genera y recupera un token CSRF mediante
    // una petición GET simulada.
    private CsrfToken obtenerToken(
            MockHttpSession sesion)
            throws Exception {

        MockHttpServletRequest request =
                crearPeticion("GET");

        request.setSession(sesion);

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        filtro.doFilter(
            request,
            response,
            new MockFilterChain()
        );

        // Recupera el token preparado por Spring Security.
        CsrfToken token =
                (CsrfToken) request.getAttribute(
                    CsrfToken.class.getName()
                );

        assertNotNull(token);

        // Materializa el token diferido.
        assertNotNull(token.getToken());

        return token;
    }

    // Comprueba que una petición sea rechazada por CSRF.
    private void comprobarRechazo(
            MockHttpServletRequest request)
            throws Exception {

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        MockFilterChain cadena =
                new MockFilterChain();

        filtro.doFilter(
            request,
            response,
            cadena
        );

        assertEquals(403, response.getStatus());

        // La petición no debe llegar al siguiente componente.
        assertNull(cadena.getRequest());

        assertTrue(
            response.getContentAsString()
                .contains("CSRF_INVALIDO")
        );

        assertEquals(
            "no-store",
            response.getHeader("Cache-Control")
        );
    }

    // Comprueba que una petición supere el filtro CSRF.
    private void comprobarAceptacion(
            MockHttpServletRequest request)
            throws Exception {

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        MockFilterChain cadena =
                new MockFilterChain();

        filtro.doFilter(
            request,
            response,
            cadena
        );

        assertEquals(200, response.getStatus());

        assertSame(
            request,
            cadena.getRequest()
        );
    }

    // Comprueba un método HTTP utilizando
    // un token válido de la misma sesión.
    private void comprobarMetodoConToken(
            String metodo)
            throws Exception {

        MockHttpSession sesion =
                new MockHttpSession();

        CsrfToken token =
                obtenerToken(sesion);

        MockHttpServletRequest request =
                crearPeticion(metodo);

        request.setSession(sesion);

        request.addHeader(
            token.getHeaderName(),
            token.getToken()
        );

        comprobarAceptacion(request);
    }

    // CP-SEG06-01: GET no requiere token CSRF.
    @Test
    void debePermitirGetSinToken()
            throws Exception {

        comprobarAceptacion(
            crearPeticion("GET")
        );
    }

    // CP-SEG06-02: HEAD no requiere token CSRF.
    @Test
    void debePermitirHeadSinToken()
            throws Exception {

        comprobarAceptacion(
            crearPeticion("HEAD")
        );
    }

    // CP-SEG06-03: OPTIONS no requiere token CSRF.
    @Test
    void debePermitirOptionsSinToken()
            throws Exception {

        comprobarAceptacion(
            crearPeticion("OPTIONS")
        );
    }

    // CP-SEG06-04: rechaza POST sin token.
    @Test
    void debeRechazarPostSinToken()
            throws Exception {

        comprobarRechazo(
            crearPeticion("POST")
        );
    }

    // CP-SEG06-05: rechaza PUT sin token.
    @Test
    void debeRechazarPutSinToken()
            throws Exception {

        comprobarRechazo(
            crearPeticion("PUT")
        );
    }

    // CP-SEG06-06: rechaza PATCH sin token.
    @Test
    void debeRechazarPatchSinToken()
            throws Exception {

        comprobarRechazo(
            crearPeticion("PATCH")
        );
    }

    // CP-SEG06-07: rechaza DELETE sin token.
    @Test
    void debeRechazarDeleteSinToken()
            throws Exception {

        comprobarRechazo(
            crearPeticion("DELETE")
        );
    }

    // CP-SEG06-08: permite POST con token válido.
    @Test
    void debePermitirPostConToken()
            throws Exception {

        comprobarMetodoConToken("POST");
    }

    // CP-SEG06-09: permite PUT con token válido.
    @Test
    void debePermitirPutConToken()
            throws Exception {

        comprobarMetodoConToken("PUT");
    }

    // CP-SEG06-10: permite PATCH con token válido.
    @Test
    void debePermitirPatchConToken()
            throws Exception {

        comprobarMetodoConToken("PATCH");
    }

    // CP-SEG06-11: permite DELETE con token válido.
    @Test
    void debePermitirDeleteConToken()
            throws Exception {

        comprobarMetodoConToken("DELETE");
    }

    // CP-SEG06-12: rechaza tokens incorrectos.
    @Test
    void debeRechazarTokenIncorrecto()
            throws Exception {

        MockHttpSession sesion =
                new MockHttpSession();

        obtenerToken(sesion);

        MockHttpServletRequest request =
                crearPeticion("POST");

        request.setSession(sesion);

        request.addHeader(
            "X-CSRF-TOKEN",
            "token-incorrecto"
        );

        comprobarRechazo(request);
    }

    // CP-SEG06-13: rechaza tokens de otra sesión.
    @Test
    void debeRechazarTokenDeOtraSesion()
            throws Exception {

        MockHttpSession primeraSesion =
                new MockHttpSession();

        MockHttpSession segundaSesion =
                new MockHttpSession();

        CsrfToken tokenPrimeraSesion =
                obtenerToken(primeraSesion);

        obtenerToken(segundaSesion);

        MockHttpServletRequest request =
                crearPeticion("POST");

        request.setSession(segundaSesion);

        request.addHeader(
            "X-CSRF-TOKEN",
            tokenPrimeraSesion.getToken()
        );

        comprobarRechazo(request);
    }

    // CP-SEG06-14: rechaza un token sin su sesión.
    @Test
    void debeRechazarTokenSinSesionOriginal()
            throws Exception {

        MockHttpSession sesion =
                new MockHttpSession();

        CsrfToken token =
                obtenerToken(sesion);

        MockHttpServletRequest request =
                crearPeticion("POST");

        request.addHeader(
            "X-CSRF-TOKEN",
            token.getToken()
        );

        comprobarRechazo(request);
    }

    // CP-SEG06-15: acepta tokens mediante
    // el parámetro de formulario configurado.
    @Test
    void debeAceptarTokenComoParametro()
            throws Exception {

        MockHttpSession sesion =
                new MockHttpSession();

        CsrfToken token =
                obtenerToken(sesion);

        MockHttpServletRequest request =
                crearPeticion("POST");

        request.setSession(sesion);

        request.addParameter(
            token.getParameterName(),
            token.getToken()
        );

        comprobarAceptacion(request);
    }

    // CP-SEG06-16: verifica el nombre de la cabecera.
    @Test
    void debeUtilizarCabeceraConfigurada()
            throws Exception {

        CsrfToken token =
                obtenerToken(new MockHttpSession());

        assertEquals(
            "X-CSRF-TOKEN",
            token.getHeaderName()
        );
    }

    // CP-SEG06-17: verifica el parámetro del formulario.
    @Test
    void debeUtilizarParametroConfigurado()
            throws Exception {

        CsrfToken token =
                obtenerToken(new MockHttpSession());

        assertEquals(
            "_csrf",
            token.getParameterName()
        );
    }

    // CP-SEG06-18: conserva el token original
    // almacenado durante la misma sesión.
    @Test
    void debeConservarTokenDuranteSesion()
            throws Exception {

        MockHttpSession sesion =
                new MockHttpSession();

        obtenerToken(sesion);

        MockHttpServletRequest request =
                crearPeticion("GET");

        request.setSession(sesion);

        CsrfToken primerToken =
                repositorio.loadToken(request);

        assertNotNull(primerToken);

        obtenerToken(sesion);

        CsrfToken segundoToken =
                repositorio.loadToken(request);

        assertNotNull(segundoToken);

        assertEquals(
            primerToken.getToken(),
            segundoToken.getToken()
        );
    }

    // CP-SEG06-19: invalida el token anterior
    // después de una autenticación correcta.
    @Test
    void debeInvalidarTokenAlAutenticarse()
            throws Exception {

        MockHttpSession sesion =
                new MockHttpSession();

        CsrfToken tokenAnterior =
                obtenerToken(sesion);

        MockHttpServletRequest request =
                crearPeticion("POST");

        request.setSession(sesion);

        request.setRequestedSessionId(
            sesion.getId()
        );

        request.setRequestedSessionIdValid(true);

        MockHttpServletResponse response =
                new MockHttpServletResponse();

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

        Clock reloj = Clock.fixed(
            Instant.parse("2026-12-08T17:00:00Z"),
            ZoneOffset.UTC
        );

        var estrategia =
                configuracion.sessionAuthenticationStrategy(
                    reloj,
                    repositorio,
                    manejadorToken
                );

        estrategia.onAuthentication(
            autenticacion,
            request,
            response
        );

        MockHttpServletRequest nuevaPeticion =
                crearPeticion("POST");

        nuevaPeticion.setSession(
            (MockHttpSession) request.getSession(false)
        );

        nuevaPeticion.addHeader(
            "X-CSRF-TOKEN",
            tokenAnterior.getToken()
        );

        comprobarRechazo(nuevaPeticion);
    }

    // CP-SEG06-20: rechaza tokens de sesiones invalidadas.
    @Test
    void debeRechazarTokenDeSesionInvalidada()
            throws Exception {

        MockHttpSession sesion =
                new MockHttpSession();

        CsrfToken token =
                obtenerToken(sesion);

        // Simula la invalidación de la sesión anterior.
        sesion.invalidate();

        MockHttpServletRequest request =
                crearPeticion("POST");

        request.setSession(
            new MockHttpSession()
        );

        request.addHeader(
            "X-CSRF-TOKEN",
            token.getToken()
        );

        comprobarRechazo(request);
    }

    // CP-SEG06-21: comprueba la respuesta JSON.
    @Test
    void debeDevolverRespuestaJson()
            throws Exception {

        MockHttpServletRequest request =
                crearPeticion("POST");

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        filtro.doFilter(
            request,
            response,
            new MockFilterChain()
        );

        assertEquals(403, response.getStatus());

        assertTrue(
            response.getContentType()
                .startsWith("application/json")
        );

        assertEquals(
            "UTF-8",
            response.getCharacterEncoding()
        );
    }

    // CP-SEG06-22: distingue un error de permisos
    // de un error correspondiente a CSRF.
    @Test
    void debeDistinguirAccesoDenegado()
            throws Exception {

        MockHttpServletRequest request =
                crearPeticion("GET");

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        manejadorErrores.handle(
            request,
            response,
            new AccessDeniedException(
                "Información interna"
            )
        );

        assertEquals(403, response.getStatus());

        assertTrue(
            response.getContentAsString()
                .contains("ACCESO_DENEGADO")
        );

        assertFalse(
            response.getContentAsString()
                .contains("Información interna")
        );
    }

    // CP-SEG06-23: no revela el token incorrecto
    // recibido en una solicitud rechazada.
    @Test
    void noDebeRevelarTokenIncorrecto()
            throws Exception {

        MockHttpServletRequest request =
                crearPeticion("POST");

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        request.addHeader(
            "X-CSRF-TOKEN",
            "TOKEN_PRIVADO_DE_PRUEBA"
        );

        filtro.doFilter(
            request,
            response,
            new MockFilterChain()
        );

        assertEquals(403, response.getStatus());

        assertFalse(
            response.getContentAsString()
                .contains("TOKEN_PRIVADO_DE_PRUEBA")
        );
    }
}
