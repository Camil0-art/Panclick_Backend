package com.panclick.security;

// Herramientas para controlar el tiempo.
import java.time.Instant;
import java.time.Duration;

// Herramientas para comprobar solicitudes simultáneas.
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Future;

// Componentes de JUnit.
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// Componentes de Spring Security.
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

// Componentes de Panclick.
import com.panclick.usuarios.dto.InicioSesionDTO;
import com.panclick.usuarios.dto.UsuarioRespuestaDTO;
import com.panclick.usuarios.service.AutenticacionService;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// Comprueba el funcionamiento del proveedor de autenticación.
class ProveedorAutenticacionTest {

    // Servicio simulado para evitar consultas reales a MySQL.
    private AutenticacionService autenticacionService;

    // Proveedor real que vamos a evaluar.
    private ProveedorAutenticacion proveedor;

    // Servicio real para comprobar el control de intentos.
    private ControlIntentosService controlIntentosService;

    // Reloj controlado para probar los bloqueos.
    private RelojPruebas reloj;

    // Prepara los componentes antes de cada prueba.
    @BeforeEach
    void preparar() {

        autenticacionService = mock(AutenticacionService.class);

        // Configura un reloj controlado para las pruebas.
        reloj = new RelojPruebas(
            Instant.parse("2026-12-08T17:00:00Z")
        );

        // Inicializa el control real de intentos.
        controlIntentosService =
                new ControlIntentosService(reloj);

        // Inyecta ambos servicios en el proveedor.
        proveedor = new ProveedorAutenticacion(
            autenticacionService,
            controlIntentosService
        );
    }

    // Crea un usuario ficticio con el rol recibido.
    private UsuarioRespuestaDTO crearUsuario(String rol) {

        return new UsuarioRespuestaDTO(
            1L,
            "Usuario",
            "Prueba",
            "prueba@example.com",
            "3000000000",
            rol,
            true,
            true,
            true,
            null,
            null
        );
    }

    // Prueba 1: Comprueba una autenticación correcta.
    @Test
    void debeAutenticarCredencialesCorrectas() {

        InicioSesionDTO datos = new InicioSesionDTO(
            "prueba@example.com",
            "ClavePrueba2026"
        );

        // Simula una respuesta exitosa del servicio.
        when(autenticacionService.autenticar(datos))
            .thenReturn(crearUsuario("CLIENTE"));

        Authentication solicitud =
            UsernamePasswordAuthenticationToken.unauthenticated(
                datos.correo(),
                datos.contrasena()
            );

        Authentication resultado =
            proveedor.authenticate(solicitud);

        // Comprueba que la autenticación fue exitosa.
        assertTrue(resultado.isAuthenticated());

        UsuarioAutenticado principal = assertInstanceOf(
            UsuarioAutenticado.class,
            resultado.getPrincipal()
        );

        // Comprueba los datos del usuario autenticado.
        assertEquals(1L, principal.getIdUsuario());
        assertEquals(datos.correo(), principal.getCorreo());
        assertEquals("CLIENTE", principal.getRol());

        verify(autenticacionService).autenticar(datos);
    }

    // Prueba 2: Rechaza credenciales incorrectas.
    @Test
    void debeRechazarCredencialesIncorrectas() {

        InicioSesionDTO datos = new InicioSesionDTO(
            "prueba@example.com",
            "ClaveIncorrecta"
        );

        when(autenticacionService.autenticar(datos))
            .thenThrow(new BadCredentialsException(
                "Correo o contraseña incorrectos"
            ));

        Authentication solicitud =
            UsernamePasswordAuthenticationToken.unauthenticated(
                datos.correo(),
                datos.contrasena()
            );

        BadCredentialsException excepcion = assertThrows(
            BadCredentialsException.class,
            () -> proveedor.authenticate(solicitud)
        );

        // Verifica que el mensaje no revele información interna.
        assertEquals(
            "Correo o contraseña incorrectos",
            excepcion.getMessage()
        );
    }

    // Prueba 3: Rechaza una contraseña nula.
    @Test
    void debeRechazarCredencialesNulas() {

        Authentication solicitud =
            UsernamePasswordAuthenticationToken.unauthenticated(
                "prueba@example.com",
                null
            );

        assertThrows(
            BadCredentialsException.class,
            () -> proveedor.authenticate(solicitud)
        );

        // Verifica que no se haya utilizado el servicio.
        verifyNoInteractions(autenticacionService);
    }

    // Prueba 4: Comprueba las autoridades de los tres roles.
    @Test
    void debeAsignarAutoridadesCorrectas() {

        String[] roles = {
            "ADMINISTRADOR",
            "VENDEDOR",
            "CLIENTE"
        };

        InicioSesionDTO datos = new InicioSesionDTO(
            "prueba@example.com",
            "ClavePrueba2026"
        );

        // Recorre y comprueba cada rol permitido.
        for (String rol : roles) {

            when(autenticacionService.autenticar(datos))
                .thenReturn(crearUsuario(rol));

            Authentication solicitud =
                UsernamePasswordAuthenticationToken.unauthenticated(
                    datos.correo(),
                    datos.contrasena()
                );

            Authentication resultado =
                proveedor.authenticate(solicitud);

            assertEquals(
                1,
                resultado.getAuthorities().size()
            );

            // Verifica que la autoridad corresponda al rol.
            assertTrue(
                resultado.getAuthorities()
                    .stream()
                    .anyMatch(autoridad ->
                        autoridad.getAuthority()
                            .equals("ROLE_" + rol)
                    )
            );
        }
    }

    // Prueba 5: Comprueba que no se conserve la contraseña.
    @Test
    void noDebeAlmacenarContrasena() {

        InicioSesionDTO datos = new InicioSesionDTO(
            "prueba@example.com",
            "ClavePrueba2026"
        );

        when(autenticacionService.autenticar(datos))
            .thenReturn(crearUsuario("CLIENTE"));

        Authentication solicitud =
            UsernamePasswordAuthenticationToken.unauthenticated(
                datos.correo(),
                datos.contrasena()
            );

        Authentication resultado =
            proveedor.authenticate(solicitud);

        // Las credenciales deben ser nulas después de autenticar.
        assertNull(resultado.getCredentials());
    }

    // Prueba 6: Comprueba el tipo de autenticación admitido.
    @Test
    void debeAdmitirTipoDeAutenticacionCorrecto() {

        assertTrue(
            proveedor.supports(
                UsernamePasswordAuthenticationToken.class
            )
        );

        // No admite cualquier tipo genérico de autenticación.
        assertFalse(
            proveedor.supports(Authentication.class)
        );
    }

    // Método auxiliar para comprobar el rechazo de roles inválidos.
    private void comprobarRechazoRol(String rol) {

        InicioSesionDTO datos = new InicioSesionDTO(
            "prueba@example.com",
            "ClavePrueba2026"
        );

        when(autenticacionService.autenticar(datos))
            .thenReturn(crearUsuario(rol));

        Authentication solicitud =
            UsernamePasswordAuthenticationToken.unauthenticated(
                datos.correo(),
                datos.contrasena()
            );

        BadCredentialsException excepcion = assertThrows(
            BadCredentialsException.class,
            () -> proveedor.authenticate(solicitud)
        );

        // Comprueba que no se revele el motivo interno del rechazo.
        assertEquals(
            "Correo o contraseña incorrectos",
            excepcion.getMessage()
        );

        verify(autenticacionService).autenticar(datos);
    }

    // Prueba 7: Visitante no es un rol del sistema.
    @Test
    void debeRechazarRolVisitante() {

        comprobarRechazoRol("VISITANTE");
    }

    // Prueba 8: Domiciliario no pertenece al alcance del proyecto.
    @Test
    void debeRechazarRolDomiciliario() {

        comprobarRechazoRol("DOMICILIARIO");
    }

    // Prueba 9: Rechaza roles que no están definidos.
    @Test
    void debeRechazarRolDesconocido() {

        comprobarRechazoRol("SUPERADMINISTRADOR");
    }

    // Prueba 10: Rechaza usuarios sin un rol asignado.
    @Test
    void debeRechazarRolNulo() {

        comprobarRechazoRol(null);
    }

    // Prueba 11: Rechaza un rol sin contenido.
    @Test
    void debeRechazarRolVacio() {

        comprobarRechazoRol("");
    }

    // Prueba 12: Exige el nombre exacto del rol oficial.
    @Test
    void debeRechazarRolEnMinusculas() {

        comprobarRechazoRol("administrador");
    }

    // Prueba 13: Bloquea después de cinco intentos fallidos.
    @Test
    void debeBloquearDespuesDeCincoFallos() {

        String correo = "prueba@example.com";

        when(autenticacionService.autenticar(any(InicioSesionDTO.class)))
            .thenThrow(new BadCredentialsException(
                "Credenciales incorrectas"
            ));

        Authentication solicitud =
            UsernamePasswordAuthenticationToken.unauthenticated(
                correo,
                "ClaveIncorrecta"
            );

        // Simula cinco intentos fallidos.
        for (int i = 0; i < 5; i++) {

            assertThrows(
                BadCredentialsException.class,
                () -> proveedor.authenticate(solicitud)
            );
        }

        assertTrue(
            controlIntentosService.estaBloqueado(correo)
        );

        // El sexto intento no debe consultar el servicio.
        assertThrows(
            BadCredentialsException.class,
            () -> proveedor.authenticate(solicitud)
        );

        verify(autenticacionService, times(5))
            .autenticar(any(InicioSesionDTO.class));
    }

    // Prueba 14: Restablece el contador después de un acceso correcto.
    @Test
    void debeRestablecerIntentosDespuesDeAutenticar() {

        String correo = "prueba@example.com";

        controlIntentosService.registrarFallo(correo);
        controlIntentosService.registrarFallo(correo);

        when(autenticacionService.autenticar(any(InicioSesionDTO.class)))
            .thenReturn(crearUsuario("CLIENTE"));

        Authentication solicitud =
            UsernamePasswordAuthenticationToken.unauthenticated(
                correo,
                "ClavePrueba2026"
            );

        assertTrue(
            proveedor.authenticate(solicitud).isAuthenticated()
        );

        // Comprueba que se hayan eliminado los fallos anteriores.
        assertEquals(
            0,
            controlIntentosService.consultarIntentos(correo)
        );
    }

    // Prueba 15: Permite autenticar después de finalizar el bloqueo.
    @Test
    void debePermitirAutenticacionDespuesDelBloqueo() {

        String correo = "prueba@example.com";

        for (int i = 0; i < 5; i++) {

            controlIntentosService.registrarFallo(correo);
        }

        assertTrue(
            controlIntentosService.estaBloqueado(correo)
        );

        // Simula el transcurso de los 15 minutos.
        reloj.avanzar(Duration.ofMinutes(15));

        when(autenticacionService.autenticar(any(InicioSesionDTO.class)))
            .thenReturn(crearUsuario("CLIENTE"));

        Authentication solicitud =
            UsernamePasswordAuthenticationToken.unauthenticated(
                correo,
                "ClavePrueba2026"
            );

        assertTrue(
            proveedor.authenticate(solicitud).isAuthenticated()
        );

        assertFalse(
            controlIntentosService.estaBloqueado(correo)
        );
    }

    // Prueba 16: Impide superar el límite con solicitudes simultáneas.
    @Test
    void noDebeSuperarLimiteConIntentosSimultaneos()
            throws Exception {

        String correo = "prueba@example.com";

        when(autenticacionService.autenticar(any(InicioSesionDTO.class)))
            .thenThrow(new BadCredentialsException(
                "Credenciales incorrectas"
            ));

        // Permite iniciar las solicitudes simultáneamente.
        CountDownLatch inicio = new CountDownLatch(1);

        List<Future<?>> resultados = new ArrayList<>();

        var ejecutor = Executors.newFixedThreadPool(10);

        try {

            // Prepara diez solicitudes para el mismo correo.
            for (int i = 0; i < 10; i++) {

                resultados.add(ejecutor.submit(() -> {

                    inicio.await();

                    Authentication solicitud =
                        UsernamePasswordAuthenticationToken
                            .unauthenticated(
                                correo,
                                "ClaveIncorrecta"
                            );

                    assertThrows(
                        BadCredentialsException.class,
                        () -> proveedor.authenticate(solicitud)
                    );

                    return null;
                }));
            }

            // Libera las solicitudes simultáneamente.
            inicio.countDown();

            // Espera la finalización de las solicitudes.
            for (Future<?> resultado : resultados) {

                resultado.get(5, TimeUnit.SECONDS);
            }

            // Solo cinco solicitudes deben validar credenciales.
            verify(autenticacionService, times(5))
                .autenticar(any(InicioSesionDTO.class));

            assertTrue(
                controlIntentosService.estaBloqueado(correo)
            );

        } finally {

            // Finaliza los hilos utilizados durante la prueba.
            ejecutor.shutdownNow();
        }
    }
}