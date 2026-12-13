
package com.panclick.security;

// Herramientas de pruebas unitarias.
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// Componentes simulados de HTTP.
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;

// Componentes de Spring Security.
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

// Componentes para almacenar y eliminar la autenticación.
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;

// Configuración de seguridad de Panclick.
import com.panclick.config.SecurityConfig;

class ContextoSeguridadTest {

    private SecurityContextRepository repositorio;

    private MockHttpServletRequest request;
    private MockHttpServletResponse response;

    // Prepara el repositorio real configurado en Panclick.
    @BeforeEach
    void prepararPruebas() {

        SecurityContextHolder.clearContext();

        SecurityConfig configuracion =
                new SecurityConfig();

        repositorio =
                configuracion.securityContextRepository();

        request = new MockHttpServletRequest();
        response = new MockHttpServletResponse();
    }

    // Limpia el contexto después de cada prueba.
    @AfterEach
    void limpiarContexto() {

        SecurityContextHolder.clearContext();
    }

    // Crea un contexto con un usuario autenticado.
    private SecurityContext crearContexto(
            String rol) {

        UsuarioAutenticado usuario =
                new UsuarioAutenticado(
                    1L,
                    "usuario@ejemplo.com",
                    rol
                );

        Authentication autenticacion =
                UsernamePasswordAuthenticationToken
                    .authenticated(
                        usuario,
                        null,
                        usuario.getAuthorities()
                    );

        SecurityContext contexto =
                SecurityContextHolder.createEmptyContext();

        contexto.setAuthentication(autenticacion);

        return contexto;
    }

    // CP-SEG05-21: guarda la autenticación en una sesión.
    @Test
    void debeGuardarContextoDeSeguridad() {

        SecurityContext contexto =
                crearContexto("CLIENTE");

        repositorio.saveContext(
            contexto,
            request,
            response
        );

        assertNotNull(request.getSession(false));

        assertTrue(
            repositorio.containsContext(request)
        );
    }

    // CP-SEG05-22: recupera la autenticación
    // desde una petición HTTP diferente.
    @Test
    void debeRecuperarContextoEnOtraPeticion() {

        SecurityContext contexto =
                crearContexto("CLIENTE");

        repositorio.saveContext(
            contexto,
            request,
            response
        );

        MockHttpServletRequest nuevaPeticion =
                new MockHttpServletRequest();

        nuevaPeticion.setSession(
            (MockHttpSession) request.getSession(false)
        );

        SecurityContext recuperado =
                repositorio
                    .loadDeferredContext(nuevaPeticion)
                    .get();

        assertNotNull(
            recuperado.getAuthentication()
        );

        assertEquals(
            "usuario@ejemplo.com",
            recuperado.getAuthentication().getName()
        );
    }

    // CP-SEG05-23: conserva el identificador del usuario.
    @Test
    void debeConservarIdentidadDelUsuario() {

        repositorio.saveContext(
            crearContexto("CLIENTE"),
            request,
            response
        );

        MockHttpServletRequest nuevaPeticion =
                new MockHttpServletRequest();

        nuevaPeticion.setSession(
            (MockHttpSession) request.getSession(false)
        );

        SecurityContext recuperado =
                repositorio
                    .loadDeferredContext(nuevaPeticion)
                    .get();

        UsuarioAutenticado usuario =
                assertInstanceOf(
                    UsuarioAutenticado.class,
                    recuperado.getAuthentication()
                        .getPrincipal()
                );

        assertEquals(1L, usuario.getIdUsuario());
        assertEquals("CLIENTE", usuario.getRol());
    }

    // CP-SEG05-24: conserva los permisos del usuario.
    @Test
    void debeConservarPermisosDelAdministrador() {

        repositorio.saveContext(
            crearContexto("ADMINISTRADOR"),
            request,
            response
        );

        MockHttpServletRequest nuevaPeticion =
                new MockHttpServletRequest();

        nuevaPeticion.setSession(
            (MockHttpSession) request.getSession(false)
        );

        SecurityContext recuperado =
                repositorio
                    .loadDeferredContext(nuevaPeticion)
                    .get();

        assertTrue(
            recuperado.getAuthentication()
                .getAuthorities()
                .stream()
                .anyMatch(
                    permiso -> permiso.getAuthority()
                        .equals("ROLE_ADMINISTRADOR")
                )
        );
    }

    // CP-SEG05-25: no conserva las contraseñas.
    @Test
    void noDebeConservarCredenciales() {

        repositorio.saveContext(
            crearContexto("CLIENTE"),
            request,
            response
        );

        MockHttpServletRequest nuevaPeticion =
                new MockHttpServletRequest();

        nuevaPeticion.setSession(
            (MockHttpSession) request.getSession(false)
        );

        SecurityContext recuperado =
                repositorio
                    .loadDeferredContext(nuevaPeticion)
                    .get();

        assertNull(
            recuperado.getAuthentication()
                .getCredentials()
        );
    }

    // CP-SEG05-26: una petición sin sesión
    // no debe generar una autenticación.
    @Test
    void debeRecuperarContextoVacioSinSesion() {

        SecurityContext contexto =
                repositorio
                    .loadDeferredContext(request)
                    .get();

        assertNull(contexto.getAuthentication());
        assertNull(request.getSession(false));
    }

    // CP-SEG05-27: guardar un contexto vacío
    // no debe crear una sesión innecesaria.
    @Test
    void noDebeCrearSesionParaContextoVacio() {

        SecurityContext contexto =
                SecurityContextHolder.createEmptyContext();

        repositorio.saveContext(
            contexto,
            request,
            response
        );

        assertNull(request.getSession(false));
    }

    // CP-SEG05-28: permite eliminar una autenticación guardada.
    @Test
    void debeEliminarContextoGuardado() {

        repositorio.saveContext(
            crearContexto("CLIENTE"),
            request,
            response
        );

        MockHttpSession sesion =
                (MockHttpSession) request.getSession(false);

        SecurityContext contextoVacio =
                SecurityContextHolder.createEmptyContext();

        repositorio.saveContext(
            contextoVacio,
            request,
            response
        );

        MockHttpServletRequest nuevaPeticion =
                new MockHttpServletRequest();

        nuevaPeticion.setSession(sesion);

        SecurityContext recuperado =
                repositorio
                    .loadDeferredContext(nuevaPeticion)
                    .get();

        assertNull(recuperado.getAuthentication());
    }

    // CP-SEG05-29: invalida la sesión y elimina
    // la autenticación mediante el mecanismo de logout.
    @Test
    void debeInvalidarSesionAlCerrarSesion() {

        SecurityContext contexto =
                crearContexto("CLIENTE");

        SecurityContextHolder.setContext(contexto);

        repositorio.saveContext(
            contexto,
            request,
            response
        );

        MockHttpSession sesion =
                (MockHttpSession) request.getSession(false);

        SecurityContextLogoutHandler logout =
                new SecurityContextLogoutHandler();

        logout.setSecurityContextRepository(repositorio);

        logout.logout(
            request,
            response,
            contexto.getAuthentication()
        );

        assertTrue(sesion.isInvalid());

        assertNull(
            SecurityContextHolder.getContext()
                .getAuthentication()
        );
    }
}
