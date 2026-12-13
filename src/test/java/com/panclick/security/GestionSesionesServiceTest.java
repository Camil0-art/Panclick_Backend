package com.panclick.security;

import java.time.Clock;
import java.time.Duration;
import org.springframework.transaction.support.TransactionOperations;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;

import com.panclick.config.SecurityConfig;
import com.panclick.usuarios.dto.InicioSesionDTO;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// Pruebas unitarias del servicio de gestión de sesiones
class GestionSesionesServiceTest {

    private AuthenticationManager authenticationManager;
    private SecurityContextRepository securityContextRepository;
    private SessionAuthenticationStrategy estrategiaSesion;

    private GestionSesionesService servicio;

    private MockHttpServletRequest request;
    private MockHttpServletResponse response;

    private UsuarioAutenticado usuario;
    private Authentication autenticacion;
    private InicioSesionDTO datos;

    // Preparar los componentes antes de cada prueba
    @BeforeEach
    void prepararPruebas() {

        SecurityContextHolder.clearContext();

        authenticationManager = mock(AuthenticationManager.class);
        estrategiaSesion = mock(SessionAuthenticationStrategy.class);

        securityContextRepository =
                new SecurityConfig().securityContextRepository();

        servicio = new GestionSesionesService(
                authenticationManager,
                securityContextRepository,
                estrategiaSesion,
                new ControlIntentosIpService(Clock.systemUTC(), 1, Duration.ofMinutes(15),
                        20, Duration.ofMinutes(15), 10000), new RegistroSesiones(),
                TransactionOperations.withoutTransaction());

        request = new MockHttpServletRequest();
        response = new MockHttpServletResponse();

        usuario = new UsuarioAutenticado(
                1L,
                "cliente@example.com",
                "CLIENTE");

        autenticacion =
                UsernamePasswordAuthenticationToken.authenticated(
                        usuario,
                        null,
                        usuario.getAuthorities());

        datos = new InicioSesionDTO(
                "cliente@example.com",
                "ClavePrueba123!");
    }

    // Limpiar el contexto para evitar interferencias entre pruebas
    @AfterEach
    void limpiarContexto() {

        SecurityContextHolder.clearContext();
    }

    // Preparar una autenticación exitosa
    private void prepararAutenticacionExitosa() {

        when(authenticationManager.authenticate(
                any(Authentication.class)))
                .thenReturn(autenticacion);
    }

    // CP-IP-22. La segunda solicitud de la misma IP se rechaza antes del proveedor.
    @Test
    void limiteIpProtegeProveedor() {
        prepararAutenticacionExitosa();
        servicio.iniciarSesion(datos, request, response);
        assertThrows(BadCredentialsException.class, () -> servicio.iniciarSesion(datos, request, response));
        verify(authenticationManager, times(1)).authenticate(any());
    }

    // CP-01: Iniciar sesión correctamente
    @Test
    void debeIniciarSesionCorrectamente() {

        prepararAutenticacionExitosa();

        UsuarioAutenticado resultado =
                servicio.iniciarSesion(datos, request, response);

        assertEquals(usuario, resultado);

        assertEquals(
                autenticacion,
                SecurityContextHolder.getContext()
                        .getAuthentication());
    }

    // CP-02: Ejecutar la estrategia de seguridad de sesión
    @Test
    void debeEjecutarEstrategiaDeSesion() {

        prepararAutenticacionExitosa();

        servicio.iniciarSesion(datos, request, response);

        verify(estrategiaSesion).onAuthentication(
                autenticacion,
                request,
                response);
    }

    // CP-03: Guardar el contexto dentro de la sesión HTTP
    @Test
    void debeGuardarContextoEnSesion() {

        prepararAutenticacionExitosa();

        servicio.iniciarSesion(datos, request, response);

        assertNotNull(request.getSession(false));

        SecurityContext contexto = (SecurityContext)
                request.getSession(false).getAttribute(
                        "SPRING_SECURITY_CONTEXT");

        assertNotNull(contexto);
        assertEquals(autenticacion, contexto.getAuthentication());
    }

    // CP-04: Rechazar credenciales incorrectas
    @Test
    void debeRechazarCredencialesIncorrectas() {

        when(authenticationManager.authenticate(
                any(Authentication.class)))
                .thenThrow(new BadCredentialsException(
                        "Correo o contraseña incorrectos"));

        assertThrows(
                BadCredentialsException.class,
                () -> servicio.iniciarSesion(
                        datos, request, response));

        assertNull(
                SecurityContextHolder.getContext()
                        .getAuthentication());

        assertNull(request.getSession(false));

        verifyNoInteractions(estrategiaSesion);
    }

    // CP-05: Rechazar una solicitud sin datos
    @Test
    void debeRechazarDatosNulos() {

        assertThrows(
                BadCredentialsException.class,
                () -> servicio.iniciarSesion(
                        null, request, response));

        verifyNoInteractions(authenticationManager);
        verifyNoInteractions(estrategiaSesion);
    }

    // CP-06: Rechazar una autenticación no confirmada
    @Test
    void debeRechazarAutenticacionNoConfirmada() {

        Authentication autenticacionInvalida =
                UsernamePasswordAuthenticationToken.unauthenticated(
                        datos.correo(),
                        datos.contrasena());

        when(authenticationManager.authenticate(
                any(Authentication.class)))
                .thenReturn(autenticacionInvalida);

        assertThrows(
                BadCredentialsException.class,
                () -> servicio.iniciarSesion(
                        datos, request, response));

        verifyNoInteractions(estrategiaSesion);
    }

    // CP-07: Rechazar una identidad que no pertenece a Panclick
    @Test
    void debeRechazarPrincipalInvalido() {

        Authentication autenticacionInvalida =
                UsernamePasswordAuthenticationToken.authenticated(
                        "usuario-invalido",
                        null,
                        usuario.getAuthorities());

        when(authenticationManager.authenticate(
                any(Authentication.class)))
                .thenReturn(autenticacionInvalida);

        assertThrows(
                BadCredentialsException.class,
                () -> servicio.iniciarSesion(
                        datos, request, response));

        verifyNoInteractions(estrategiaSesion);
    }

    // CP-08: Consultar la identidad autenticada
    @Test
    void debeConsultarSesionActual() {

        SecurityContextHolder.getContext()
                .setAuthentication(autenticacion);

        UsuarioAutenticado resultado =
                servicio.consultarSesionActual();

        assertEquals(usuario, resultado);
        assertEquals("CLIENTE", resultado.getRol());
    }

    // CP-09: Impedir consultas sin autenticación
    @Test
    void debeRechazarConsultaSinAutenticacion() {

        assertThrows(
                BadCredentialsException.class,
                servicio::consultarSesionActual);
    }

    // CP-10: Invalidar la sesión al cerrar sesión
    @Test
    void debeCerrarSesionCorrectamente() {

        prepararAutenticacionExitosa();

        servicio.iniciarSesion(datos, request, response);

        MockHttpSession sesion =
                (MockHttpSession) request.getSession(false);

        assertNotNull(sesion);

        servicio.cerrarSesion(request, response);

        assertTrue(sesion.isInvalid());

        assertNull(
                SecurityContextHolder.getContext()
                        .getAuthentication());
    }
}