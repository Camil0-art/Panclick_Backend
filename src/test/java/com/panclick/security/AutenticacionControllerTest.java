package com.panclick.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.web.csrf.DefaultCsrfToken;

import com.panclick.usuarios.controller.AutenticacionController;
import com.panclick.usuarios.dto.InicioSesionDTO;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// Pruebas unitarias del controlador de autenticación
class AutenticacionControllerTest {

    private GestionSesionesService servicio;
    private AutenticacionController controlador;

    private MockHttpServletRequest request;
    private MockHttpServletResponse response;

    private UsuarioAutenticado usuario;
    private InicioSesionDTO datos;

    // Preparar el controlador y sus dependencias
    @BeforeEach
    void prepararPruebas() {

        servicio = mock(GestionSesionesService.class);

        controlador = new AutenticacionController(servicio);

        request = new MockHttpServletRequest();
        response = new MockHttpServletResponse();

        usuario = new UsuarioAutenticado(
                1L,
                "cliente@example.com",
                "CLIENTE");

        datos = new InicioSesionDTO(
                "cliente@example.com",
                "ClavePrueba123!");
    }

    // CP-01: Consultar correctamente el token CSRF
    @Test
    void debeConsultarTokenCsrf() {

        DefaultCsrfToken token = new DefaultCsrfToken(
                "X-CSRF-TOKEN",
                "_csrf",
                "token-ficticio-de-prueba");

        var resultado = controlador.consultarTokenCsrf(token);

        assertEquals(HttpStatus.OK, resultado.getStatusCode());
        assertNotNull(resultado.getBody());

        assertEquals(
                "X-CSRF-TOKEN",
                resultado.getBody().headerName());

        assertEquals(
                "_csrf",
                resultado.getBody().parameterName());

        assertEquals(
                "token-ficticio-de-prueba",
                resultado.getBody().token());
    }

    // CP-02: Impedir el almacenamiento en caché del token CSRF
    @Test
    void debeImpedirCacheDelTokenCsrf() {

        DefaultCsrfToken token = new DefaultCsrfToken(
                "X-CSRF-TOKEN",
                "_csrf",
                "token-ficticio");

        var resultado = controlador.consultarTokenCsrf(token);

        assertEquals(
                "no-store",
                resultado.getHeaders().getCacheControl());
    }

    // CP-03: Responder correctamente al iniciar sesión
    @Test
    void debeResponderInicioSesionCorrecto() {

        when(servicio.iniciarSesion(datos, request, response))
                .thenReturn(usuario);

        var resultado =
                controlador.iniciarSesion(datos, request, response);

        assertEquals(HttpStatus.OK, resultado.getStatusCode());
        assertNotNull(resultado.getBody());

        assertEquals(1L, resultado.getBody().idUsuario());

        assertEquals(
                "cliente@example.com",
                resultado.getBody().correo());

        assertEquals("CLIENTE", resultado.getBody().rol());

        verify(servicio).iniciarSesion(
                datos, request, response);
    }

    // CP-04: Impedir el almacenamiento de la respuesta de autenticación
    @Test
    void debeImpedirCacheDelInicioSesion() {

        when(servicio.iniciarSesion(datos, request, response))
                .thenReturn(usuario);

        var resultado =
                controlador.iniciarSesion(datos, request, response);

        assertEquals(
                "no-store",
                resultado.getHeaders().getCacheControl());
    }

    // CP-05: Consultar correctamente la sesión actual
    @Test
    void debeConsultarSesionActual() {

        when(servicio.consultarSesionActual())
                .thenReturn(usuario);

        var resultado = controlador.consultarSesion();

        assertEquals(HttpStatus.OK, resultado.getStatusCode());
        assertNotNull(resultado.getBody());

        assertEquals(1L, resultado.getBody().idUsuario());
        assertEquals("CLIENTE", resultado.getBody().rol());

        verify(servicio).consultarSesionActual();
    }

    // CP-06: Impedir el almacenamiento de los datos de sesión
    @Test
    void debeImpedirCacheDeSesionActual() {

        when(servicio.consultarSesionActual())
                .thenReturn(usuario);

        var resultado = controlador.consultarSesion();

        assertEquals(
                "no-store",
                resultado.getHeaders().getCacheControl());
    }

    // CP-07: Responder 204 al cerrar sesión
    @Test
    void debeCerrarSesionCorrectamente() {

        ResponseEntity<Void> resultado =
                controlador.cerrarSesion(request, response);

        assertEquals(
                HttpStatus.NO_CONTENT,
                resultado.getStatusCode());

        assertNull(resultado.getBody());

        verify(servicio).cerrarSesion(request, response);
    }

    // CP-08: Impedir el almacenamiento de la respuesta de cierre
    @Test
    void debeImpedirCacheDelCierreSesion() {

        var resultado =
                controlador.cerrarSesion(request, response);

        assertEquals(
                "no-store",
                resultado.getHeaders().getCacheControl());
    }

    // CP-09: Responder 401 ante credenciales incorrectas
    @Test
    void debeResponderErrorDeAutenticacion() {

        var resultado = controlador.manejarErrorAutenticacion(
                new BadCredentialsException(
                        "Credenciales incorrectas"));

        assertEquals(
                HttpStatus.UNAUTHORIZED,
                resultado.getStatusCode());

        assertNotNull(resultado.getBody());

        assertEquals(
                "AUTENTICACION_INVALIDA",
                resultado.getBody().codigo());
    }

    // CP-10: No revelar información interna de autenticación
    @Test
    void noDebeRevelarInformacionInterna() {

        var resultado = controlador.manejarErrorAutenticacion(
                new BadCredentialsException(
                        "Informacion interna confidencial"));

        assertNotNull(resultado.getBody());

        assertEquals(
                "No fue posible autenticar al usuario",
                resultado.getBody().mensaje());

        assertFalse(
                resultado.getBody().mensaje()
                        .contains("confidencial"));

        assertEquals(
                "no-store",
                resultado.getHeaders().getCacheControl());
    }
}