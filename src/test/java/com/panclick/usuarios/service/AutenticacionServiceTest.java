// Paquete de las pruebas del módulo de usuarios.
package com.panclick.usuarios.service;

import com.panclick.security.CambiosSeguridad;
import java.util.List;

// Permite manejar resultados opcionales de las consultas.
import java.util.Optional;

// Herramientas para validar los datos de los DTO.
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;

// Anotaciones de JUnit para ejecutar y organizar las pruebas.
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// Componentes de Spring Security para simular usuarios autenticados.
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

// Permite generar y verificar hashes BCrypt reales.
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

// Importa la identidad utilizada por Panclick.
import com.panclick.security.UsuarioAutenticado;

// Importa los DTO necesarios para las pruebas.
import com.panclick.usuarios.dto.InicioSesionDTO;
import com.panclick.usuarios.dto.CambiarContrasenaDTO;
import com.panclick.usuarios.dto.UsuarioRespuestaDTO;

// Importa las entidades y el repositorio de usuarios.
import com.panclick.usuarios.model.Usuario;
import com.panclick.usuarios.model.Rol;
import com.panclick.usuarios.repository.UsuarioRepository;

// Herramientas para comprobar los resultados de las pruebas.
import static org.junit.jupiter.api.Assertions.*;

// Herramientas para simular dependencias y verificar operaciones.
import static org.mockito.Mockito.*;

// Pruebas unitarias del servicio de autenticación
// y de la seguridad del cambio de contraseña.
class AutenticacionServiceTest {
    private final CambiosSeguridad cambios = mock(CambiosSeguridad.class);

    // Dependencias utilizadas durante las pruebas.
    private UsuarioRepository usuarioRepository;
    private ContrasenaService contrasenaService;
    private RecuperacionContrasenaService recuperacionService;
    private AutenticacionService autenticacionService;
    private ValidatorFactory validatorFactory;
    private BCryptPasswordEncoder passwordEncoder;

    // Datos ficticios utilizados exclusivamente en las pruebas.
    private static final String CORREO =
            "prueba@example.com";

    private static final String CONTRASENA =
            "ClavePrueba2026";

    private static final String NUEVA_CONTRASENA =
            "NuevaClavePrueba2026";

    private static final String MENSAJE_ERROR =
            "Correo o contraseña incorrectos";

    // Se ejecuta antes de cada prueba.
    // Prepara las dependencias y establece un entorno independiente.
    @BeforeEach
    void preparar() {

        // Limpia cualquier autenticación de pruebas anteriores.
        SecurityContextHolder.clearContext();

        // Simula los repositorios y servicios mediante Mockito.
        usuarioRepository =
                mock(UsuarioRepository.class);

        contrasenaService =
                mock(ContrasenaService.class);

        recuperacionService =
                mock(RecuperacionContrasenaService.class);

        // Crea un validador real para comprobar los DTO.
        validatorFactory =
                Validation.buildDefaultValidatorFactory();

        // Utiliza BCrypt con el factor de trabajo definido en Panclick.
        passwordEncoder =
                new BCryptPasswordEncoder(12);

        // Configura el servicio simulado para generar hashes reales.
        when(contrasenaService.generarHash(anyString()))
            .thenAnswer(invocacion ->
                passwordEncoder.encode(
                    invocacion.getArgument(0, String.class)
                )
            );

        // Configura el servicio simulado para verificar
        // las contraseñas mediante BCrypt real.
        when(contrasenaService.verificarContrasena(
                anyString(), anyString()))
            .thenAnswer(invocacion ->
                passwordEncoder.matches(
                    invocacion.getArgument(0, String.class),
                    invocacion.getArgument(1, String.class)
                )
            );

        // Crea una instancia real del servicio que vamos a probar.
        autenticacionService = new AutenticacionService(
            cambios,
            usuarioRepository,
            contrasenaService,
            recuperacionService,
            validatorFactory.getValidator()
        );
    }

    // Se ejecuta después de cada prueba.
    // Libera los recursos y elimina la autenticación simulada.
    @AfterEach
    void cerrar() {

        SecurityContextHolder.clearContext();

        validatorFactory.close();
    }

    // Creacion un usuario ficticio con los datos necesarios

    // Crea un usuario ficticio con los datos necesarios
    // para comprobar el comportamiento del servicio.
    private Usuario crearUsuario(
            boolean activo,
            boolean verificado) {

        // Crea el rol del usuario.
        Rol rol = new Rol();
        rol.setNombre("CLIENTE");

        // Crea una instancia de la entidad Usuario.
        Usuario usuario = new Usuario();

        // Asigna los datos ficticios.
        usuario.setIdUsuario(1L);
        usuario.setNombre("Usuario");
        usuario.setApellido("Prueba");
        usuario.setCorreo(CORREO);
        usuario.setTelefono("3000000000");
        usuario.setRol(rol);

        // Genera un hash BCrypt real para la contraseña.
        usuario.setHashContrasena(
            passwordEncoder.encode(CONTRASENA)
        );

        // Configura el estado de la cuenta.
        usuario.setEstaActivo(activo);
        usuario.setCorreoVerificado(verificado);
        usuario.setDeclaraMayoriaDeEdad(true);

        return usuario;
    }

    // Simula el inicio de sesión de un usuario.
    // Permite establecer diferentes identificadores y roles.
    private void autenticarUsuario(
            Long idUsuario,
            String rol) {

        // Crea la identidad utilizada por Spring Security.
        UsuarioAutenticado usuario =
                new UsuarioAutenticado(
                    idUsuario,
                    CORREO,
                    rol
                );

        // Crea una autenticación válida con los permisos del rol.
        UsernamePasswordAuthenticationToken autenticacion =
                UsernamePasswordAuthenticationToken.authenticated(
                    usuario,
                    null,
                    usuario.getAuthorities()
                );

        // Almacena la autenticación en el contexto de seguridad.
        SecurityContextHolder.getContext()
                .setAuthentication(autenticacion);
    }

    // Crea un DTO con datos válidos para cambiar la contraseña.
    private CambiarContrasenaDTO crearDatosCambio() {

        return new CambiarContrasenaDTO(
            CONTRASENA,
            NUEVA_CONTRASENA,
            NUEVA_CONTRASENA
        );
    }

    // Comprueba que un intento de inicio de sesión sea rechazado.
    private void comprobarRechazo(InicioSesionDTO datos) {

        // Comprueba que se genere la excepción esperada.
        BadCredentialsException excepcion = assertThrows(
            BadCredentialsException.class,
            () -> autenticacionService.autenticar(datos)
        );

        // Comprueba que el mensaje sea genérico.
        assertEquals(
            MENSAJE_ERROR,
            excepcion.getMessage()
        );
    }

    // Comprueba que un usuario no pueda cambiar
    // la contraseña de una cuenta que no le pertenece.
    private void comprobarCambioAjeno(String rol) {

        // Simula un usuario autenticado con identificador 1.
        autenticarUsuario(1L, rol);

        // Intenta cambiar la contraseña del usuario 2.
        assertThrows(
            AccessDeniedException.class,
            () -> autenticacionService.cambiarContrasena(
                2L,
                crearDatosCambio()
            )
        );

        // Comprueba que no se haya consultado ninguna cuenta.
        verifyNoInteractions(usuarioRepository);

        // Comprueba que no se hayan invalidado tokens.
        verifyNoInteractions(recuperacionService);
    }

    // =====================================================
    // BLOQUE A: PRUEBAS DE INICIO DE SESIÓN
    // =====================================================

    // Prueba 1: Credenciales correctas.
    @Test
    void debeAutenticarUsuarioCorrectamente() {

        Usuario usuario = crearUsuario(true, true);

        // Simula que el correo existe en la base de datos.
        when(usuarioRepository.buscarPorCorreoConBloqueo(CORREO))
            .thenReturn(Optional.of(usuario));

        InicioSesionDTO datos = new InicioSesionDTO(
            CORREO,
            CONTRASENA
        );

        // Ejecuta el proceso de autenticación.
        UsuarioRespuestaDTO resultado =
                autenticacionService.autenticar(datos);

        // Comprueba los datos del usuario autenticado.
        assertNotNull(resultado);
        assertEquals(1L, resultado.idUsuario());
        assertEquals(CORREO, resultado.correo());
        assertEquals("CLIENTE", resultado.rol());
        assertTrue(resultado.estaActivo());
        assertTrue(resultado.correoVerificado());

        // Comprueba que se haya consultado el correo correcto.
        verify(usuarioRepository).buscarPorCorreoConBloqueo(CORREO);
    }

    // CP-AUT-23. La identidad devuelta por MySQL debe coincidir con el correo normalizado.
    @Test void exigirCoincidenciaDelTitular() {
        Usuario usuario = crearUsuario(true, true);
        usuario.setCorreo("otra@example.invalid");
        when(usuarioRepository.buscarPorCorreoConBloqueo(CORREO)).thenReturn(Optional.of(usuario));
        assertThrows(BadCredentialsException.class, () ->
                autenticacionService.autenticar(new InicioSesionDTO(CORREO, CONTRASENA)));
    }

    // Prueba 2: Contraseña incorrecta.
    @Test
    void debeRechazarContrasenaIncorrecta() {

        Usuario usuario = crearUsuario(true, true);

        when(usuarioRepository.buscarPorCorreoConBloqueo(CORREO))
            .thenReturn(Optional.of(usuario));

        comprobarRechazo(
            new InicioSesionDTO(
                CORREO,
                "ClaveIncorrecta"
            )
        );
    }

    // Prueba 3: Correo inexistente.
    @Test
    void debeRechazarCorreoInexistente() {

        // Simula que el correo no se encuentra registrado.
        when(usuarioRepository.buscarPorCorreoConBloqueo(CORREO))
            .thenReturn(Optional.empty());

        comprobarRechazo(
            new InicioSesionDTO(
                CORREO,
                CONTRASENA
            )
        );
    }

    // Prueba 4: Cuenta desactivada.
    @Test
    void debeRechazarCuentaDesactivada() {

        Usuario usuario = crearUsuario(false, true);

        when(usuarioRepository.buscarPorCorreoConBloqueo(CORREO))
            .thenReturn(Optional.of(usuario));

        comprobarRechazo(
            new InicioSesionDTO(
                CORREO,
                CONTRASENA
            )
        );
    }

    // Prueba 5: Correo sin verificar.
    @Test
    void debeRechazarCorreoSinVerificar() {

        Usuario usuario = crearUsuario(true, false);

        when(usuarioRepository.buscarPorCorreoConBloqueo(CORREO))
            .thenReturn(Optional.of(usuario));

        comprobarRechazo(
            new InicioSesionDTO(
                CORREO,
                CONTRASENA
            )
        );
    }

    // Prueba 6: Credenciales vacías.
    @Test
    void debeRechazarCredencialesVacias() {

        comprobarRechazo(
            new InicioSesionDTO("", "")
        );

        // Los datos inválidos deben rechazarse
        // antes de consultar la base de datos.
        verifyNoInteractions(usuarioRepository);
    }

    // Prueba 7: Datos nulos.
    @Test
    void debeRechazarDatosNulos() {

        comprobarRechazo(null);

        verifyNoInteractions(usuarioRepository);
    }

    // Prueba 8: Correo con formato incorrecto.
    @Test
    void debeRechazarCorreoInvalido() {

        comprobarRechazo(
            new InicioSesionDTO(
                "correo-invalido",
                CONTRASENA
            )
        );

        verifyNoInteractions(usuarioRepository);
    }

    // Prueba 9: Normalización del correo.
    @Test
    void debeNormalizarCorreoElectronico() {

        Usuario usuario = crearUsuario(true, true);

        when(usuarioRepository.buscarPorCorreoConBloqueo(CORREO))
            .thenReturn(Optional.of(usuario));

        // Envía el correo utilizando letras mayúsculas.
        UsuarioRespuestaDTO resultado =
                autenticacionService.autenticar(
                    new InicioSesionDTO(
                        "PRUEBA@EXAMPLE.COM",
                        CONTRASENA
                    )
                );

        // Comprueba que el correo haya sido normalizado.
        assertEquals(CORREO, resultado.correo());

        verify(usuarioRepository).buscarPorCorreoConBloqueo(CORREO);
    }

    // Prueba 10: Uso del hash auxiliar.
    @Test
    void debeUtilizarHashAuxiliar() {

        when(usuarioRepository.buscarPorCorreoConBloqueo(CORREO))
            .thenReturn(Optional.empty());

        comprobarRechazo(
            new InicioSesionDTO(
                CORREO,
                CONTRASENA
            )
        );

        // Comprueba que se haya generado el hash auxiliar.
        verify(contrasenaService)
            .generarHash(anyString());

        // Comprueba que se utilice un hash BCrypt
        // incluso cuando el correo no existe.
        verify(contrasenaService)
            .verificarContrasena(
                eq(CONTRASENA),
                argThat(hash ->
                    hash != null
                    && hash.startsWith("$2a$12$")
                )
            );
    }

    // =====================================================
    // BLOQUE B: PRUEBAS DE CAMBIO DE CONTRASEÑA
    // =====================================================

    // Prueba 11: Permite cambiar la contraseña propia.
    @Test
    void debePermitirCambiarContrasenaPropia() {

        // Simula que el titular ha iniciado sesión.
        autenticarUsuario(1L, "CLIENTE");

        Usuario usuario = crearUsuario(true, true);

        // Conserva el hash anterior para comprobar el cambio.
        String hashAnterior =
                usuario.getHashContrasena();

        // Simula la búsqueda y el bloqueo del usuario.
        when(usuarioRepository.buscarPorIdConBloqueo(1L))
            .thenReturn(Optional.of(usuario));

        // Ejecuta el cambio de contraseña.
        assertDoesNotThrow(() ->
            autenticacionService.cambiarContrasena(
                1L,
                crearDatosCambio()
            )
        );

        // Comprueba que el hash haya cambiado.
        assertNotEquals(
            hashAnterior,
            usuario.getHashContrasena()
        );

        // Comprueba que la nueva contraseña sea correcta.
        assertTrue(
            passwordEncoder.matches(
                NUEVA_CONTRASENA,
                usuario.getHashContrasena()
            )
        );

        // Comprueba que la contraseña anterior ya no sea válida.
        assertFalse(
            passwordEncoder.matches(
                CONTRASENA,
                usuario.getHashContrasena()
            )
        );

        // Comprueba que se hayan ejecutado las validaciones.
        verify(contrasenaService).validarConfirmacion(
            NUEVA_CONTRASENA,
            NUEVA_CONTRASENA
        );

        verify(contrasenaService).validarContrasena(
            NUEVA_CONTRASENA
        );

        // Comprueba que se haya solicitado guardar el usuario.
        verify(usuarioRepository).saveAndFlush(usuario);

        // Comprueba que se invaliden los tokens de recuperación.
        verify(recuperacionService)
            .invalidarRecuperaciones(1L);
        verify(cambios).invalidarVerificacionesYSesiones(1L);
    }

    // Prueba 12: Rechaza el cambio sin autenticación.
    @Test
    void debeRechazarCambioSinAutenticacion() {

        // Garantiza que no exista una sesión autenticada.
        SecurityContextHolder.clearContext();

        assertThrows(
            AccessDeniedException.class,
            () -> autenticacionService.cambiarContrasena(
                1L,
                crearDatosCambio()
            )
        );

        // La operación debe rechazarse antes de consultar MySQL.
        verifyNoInteractions(usuarioRepository);

        verifyNoInteractions(recuperacionService);
    }

    // Prueba 13: Un cliente no puede cambiar
    // la contraseña de otra persona.
    @Test
    void debeRechazarCambioAjenoComoCliente() {

        comprobarCambioAjeno("CLIENTE");
    }

    // Prueba 14: Un vendedor tampoco puede cambiar
    // la contraseña de otra persona.
    @Test
    void debeRechazarCambioAjenoComoVendedor() {

        comprobarCambioAjeno("VENDEDOR");
    }

    // Prueba 15: Un administrador no puede utilizar
    // este método para cambiar contraseñas ajenas.
    @Test
    void debeRechazarCambioAjenoComoAdministrador() {

        comprobarCambioAjeno("ADMINISTRADOR");
    }

    // Prueba 16: Rechaza una autenticación cuya identidad
    // no corresponde a UsuarioAutenticado de Panclick.
    @Test
    void debeRechazarIdentidadInvalida() {

        // Simula una autenticación con un principal incorrecto.
        UsernamePasswordAuthenticationToken autenticacion =
                UsernamePasswordAuthenticationToken.authenticated(
                    "identidad-invalida",
                    null,
                    List.of()
                );

        SecurityContextHolder.getContext()
                .setAuthentication(autenticacion);

        assertThrows(
            AccessDeniedException.class,
            () -> autenticacionService.cambiarContrasena(
                1L,
                crearDatosCambio()
            )
        );

        verifyNoInteractions(usuarioRepository);

        verifyNoInteractions(recuperacionService);
    }

    // Prueba 17: Rechaza el cambio de contraseña
    // cuando la cuenta se encuentra desactivada.
    @Test
    void debeRechazarCambioEnCuentaDesactivada() {

        autenticarUsuario(1L, "CLIENTE");

        Usuario usuario = crearUsuario(false, true);

        when(usuarioRepository.buscarPorIdConBloqueo(1L))
            .thenReturn(Optional.of(usuario));

        assertThrows(
            AccessDeniedException.class,
            () -> autenticacionService.cambiarContrasena(
                1L,
                crearDatosCambio()
            )
        );

        // Comprueba que no se haya guardado ningún cambio.
        verify(usuarioRepository, never())
            .saveAndFlush(any(Usuario.class));

        verifyNoInteractions(recuperacionService);
    }

    // Prueba 18: Rechaza el cambio de contraseña
    // cuando el correo todavía no está verificado.
    @Test
    void debeRechazarCambioConCorreoSinVerificar() {

        autenticarUsuario(1L, "CLIENTE");

        Usuario usuario = crearUsuario(true, false);

        when(usuarioRepository.buscarPorIdConBloqueo(1L))
            .thenReturn(Optional.of(usuario));

        assertThrows(
            AccessDeniedException.class,
            () -> autenticacionService.cambiarContrasena(
                1L,
                crearDatosCambio()
            )
        );

        verify(usuarioRepository, never())
            .saveAndFlush(any(Usuario.class));

        verifyNoInteractions(recuperacionService);
    }

    // Prueba 19: Rechaza el cambio cuando
    // la contraseña actual es incorrecta.
    @Test
    void debeRechazarContrasenaActualIncorrecta() {

        autenticarUsuario(1L, "CLIENTE");

        Usuario usuario = crearUsuario(true, true);

        String hashAnterior =
                usuario.getHashContrasena();

        when(usuarioRepository.buscarPorIdConBloqueo(1L))
            .thenReturn(Optional.of(usuario));

        // Crea un DTO con una contraseña actual incorrecta.
        CambiarContrasenaDTO datos =
                new CambiarContrasenaDTO(
                    "ClaveIncorrecta",
                    NUEVA_CONTRASENA,
                    NUEVA_CONTRASENA
                );

        assertThrows(
            BadCredentialsException.class,
            () -> autenticacionService.cambiarContrasena(
                1L,
                datos
            )
        );

        // Comprueba que la contraseña original se conserve.
        assertEquals(
            hashAnterior,
            usuario.getHashContrasena()
        );

        verify(usuarioRepository, never())
            .saveAndFlush(any(Usuario.class));

        verifyNoInteractions(recuperacionService);
    }

    // Prueba 20: Rechaza la reutilización
    // de la contraseña que actualmente tiene el usuario.
    @Test
    void debeRechazarReutilizacionDeContrasena() {

        autenticarUsuario(1L, "CLIENTE");

        Usuario usuario = crearUsuario(true, true);

        String hashAnterior =
                usuario.getHashContrasena();

        when(usuarioRepository.buscarPorIdConBloqueo(1L))
            .thenReturn(Optional.of(usuario));

        // Utiliza la misma contraseña como actual y nueva.
        CambiarContrasenaDTO datos =
                new CambiarContrasenaDTO(
                    CONTRASENA,
                    CONTRASENA,
                    CONTRASENA
                );

        assertThrows(
            IllegalArgumentException.class,
            () -> autenticacionService.cambiarContrasena(
                1L,
                datos
            )
        );

        // Comprueba que el hash original no haya cambiado.
        assertEquals(
            hashAnterior,
            usuario.getHashContrasena()
        );

        verify(usuarioRepository, never())
            .saveAndFlush(any(Usuario.class));

        verifyNoInteractions(recuperacionService);
    }

    // Prueba 21: Rechaza una solicitud
    // de cambio de contraseña con datos nulos.
    @Test
    void debeRechazarDatosNulosEnCambio() {

        autenticarUsuario(1L, "CLIENTE");

        assertThrows(
            IllegalArgumentException.class,
            () -> autenticacionService.cambiarContrasena(
                1L,
                null
            )
        );

        // Los datos inválidos deben rechazarse
        // antes de consultar el repositorio.
        verifyNoInteractions(usuarioRepository);

        verifyNoInteractions(recuperacionService);
    }

    // Prueba 22: Rechaza el cambio cuando el usuario
    // autenticado ya no existe en la base de datos.
    @Test
    void debeRechazarCambioDeUsuarioInexistente() {

        autenticarUsuario(1L, "CLIENTE");

        // Simula que la cuenta ya no existe.
        when(usuarioRepository.buscarPorIdConBloqueo(1L))
            .thenReturn(Optional.empty());

        assertThrows(
            IllegalArgumentException.class,
            () -> autenticacionService.cambiarContrasena(
                1L,
                crearDatosCambio()
            )
        );

        // Comprueba que no se haya solicitado guardar cambios.
        verify(usuarioRepository, never())
            .saveAndFlush(any(Usuario.class));

        verifyNoInteractions(recuperacionService);
    }
}