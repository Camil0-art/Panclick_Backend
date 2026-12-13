// Paquete de las pruebas del módulo de usuarios.
package com.panclick.usuarios.service;

import com.panclick.security.CambiosSeguridad;
import java.time.Clock;

// Herramientas para manejar fechas y resultados opcionales.
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

// Anotaciones de JUnit para organizar las pruebas.
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// Permite capturar los objetos enviados al repositorio.
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

// Componentes de Spring Security para simular autenticaciones.
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

// Permite generar y verificar contraseñas mediante BCrypt.
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

// Importa la identidad del usuario autenticado.
import com.panclick.security.UsuarioAutenticado;

// Importa las entidades y enumeraciones necesarias.
import com.panclick.usuarios.model.Rol;
import com.panclick.usuarios.model.Usuario;
import com.panclick.usuarios.model.TipoVerificacion;
import com.panclick.usuarios.model.VerificacionCorreo;

// Importa los repositorios utilizados por el servicio.
import com.panclick.usuarios.repository.UsuarioRepository;
import com.panclick.usuarios.repository.VerificacionCorreoRepository;

// Herramientas para comprobar resultados y simular dependencias.
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// Pruebas unitarias de la verificación y el cambio de correo.
class VerificacionCorreoServiceTest {
    private final CambiosSeguridad cambios = mock(CambiosSeguridad.class);

    // Dependencias utilizadas durante las pruebas.
    private VerificacionCorreoRepository verificacionRepository;
    private UsuarioRepository usuarioRepository;
    private ContrasenaService contrasenaService;
    private TokenService tokenService;
    private VerificacionCorreoService verificacionService;
    private BCryptPasswordEncoder passwordEncoder;

    // Datos ficticios utilizados exclusivamente en las pruebas.
    private static final Long ID_USUARIO = 1L;

    private static final String CORREO_ACTUAL =
            "prueba@example.com";

    private static final String NUEVO_CORREO =
            "nuevo@example.com";

    private static final String CONTRASENA =
            "ClavePrueba2026";

    // Zona horaria utilizada por Panclick.
    private static final ZoneId ZONA_HORARIA =
            ZoneId.of("America/Bogota");

    // Prepara un entorno independiente antes de cada prueba.
    @BeforeEach
    void preparar() {

        // Elimina autenticaciones de pruebas anteriores.
        SecurityContextHolder.clearContext();

        // Simula los repositorios para no modificar MySQL.
        verificacionRepository =
                mock(VerificacionCorreoRepository.class);

        usuarioRepository =
                mock(UsuarioRepository.class);

        contrasenaService =
                mock(ContrasenaService.class);

        // Utiliza el servicio real de generación de tokens.
        tokenService = new TokenService();

        // Utiliza BCrypt con el factor de trabajo de Panclick.
        passwordEncoder =
                new BCryptPasswordEncoder(12);

        // Configura la verificación real de contraseñas.
        when(contrasenaService.verificarContrasena(
                anyString(), anyString()))
            .thenAnswer(invocacion ->
                passwordEncoder.matches(
                    invocacion.getArgument(0, String.class),
                    invocacion.getArgument(1, String.class)
                )
            );

        // Crea una instancia real del servicio que vamos a probar.
        verificacionService = new VerificacionCorreoService(
                Clock.systemUTC(),
            cambios,
            verificacionRepository,
            usuarioRepository,
            tokenService,
            contrasenaService
        );
    }

    // Limpia el contexto de seguridad después de cada prueba.
    @AfterEach
    void cerrar() {

        SecurityContextHolder.clearContext();
    }

    // =====================================================
    // MÉTODOS AUXILIARES
    // =====================================================

    // Crea un usuario ficticio con un estado determinado.
    private Usuario crearUsuario(
            boolean activo,
            boolean verificado) {

        // Crea el rol del usuario.
        Rol rol = new Rol();
        rol.setNombre("CLIENTE");

        // Crea la entidad que utilizarán las pruebas.
        Usuario usuario = new Usuario();

        usuario.setIdUsuario(ID_USUARIO);
        usuario.setNombre("Usuario");
        usuario.setApellido("Prueba");
        usuario.setCorreo(CORREO_ACTUAL);
        usuario.setTelefono("3000000000");
        usuario.setRol(rol);

        // Genera un hash BCrypt real.
        usuario.setHashContrasena(
            passwordEncoder.encode(CONTRASENA)
        );

        // Configura el estado de la cuenta.
        usuario.setEstaActivo(activo);
        usuario.setCorreoVerificado(verificado);
        usuario.setDeclaraMayoriaDeEdad(true);

        return usuario;
    }

    // Simula que un usuario ha iniciado sesión.
    private void autenticarUsuario(
            Long idUsuario,
            String rol) {

        // Crea la identidad utilizada por Panclick.
        UsuarioAutenticado usuario =
                new UsuarioAutenticado(
                    idUsuario,
                    CORREO_ACTUAL,
                    rol
                );

        // Crea una autenticación con los permisos del rol.
        UsernamePasswordAuthenticationToken autenticacion =
                UsernamePasswordAuthenticationToken.authenticated(
                    usuario,
                    null,
                    usuario.getAuthorities()
                );

        // Almacena la autenticación en Spring Security.
        SecurityContextHolder.getContext()
                .setAuthentication(autenticacion);
    }

    // Simula la búsqueda y el bloqueo de un usuario.
    private void prepararUsuario(Usuario usuario) {

        when(usuarioRepository.buscarPorIdConBloqueo(
                usuario.getIdUsuario()))
            .thenReturn(Optional.of(usuario));
    }

    // Prepara una cuenta activa, verificada y autenticada.
    private Usuario prepararTitular() {

        autenticarUsuario(ID_USUARIO, "CLIENTE");

        Usuario usuario = crearUsuario(true, true);

        prepararUsuario(usuario);

        return usuario;
    }

    // Crea una solicitud ficticia de verificación.
    private VerificacionCorreo crearVerificacion(
            Usuario usuario,
            String correo,
            TipoVerificacion tipo,
            String token) {

        VerificacionCorreo verificacion =
                new VerificacionCorreo();

        // Asocia la solicitud con el usuario correspondiente.
        verificacion.setIdVerificacion(1L);
        verificacion.setUsuario(usuario);
        verificacion.setCorreoAVerificar(correo);
        verificacion.setTipoVerificacion(tipo);

        // Almacena el hash real del token.
        verificacion.setTokenHash(
            tokenService.generarHash(token)
        );

        // Establece una fecha de expiración futura.
        verificacion.setFechaExpiracion(
            LocalDateTime.now(ZONA_HORARIA)
                .plusMinutes(30)
        );

        return verificacion;
    }

    // Simula la existencia de una solicitud de verificación.
    private void prepararVerificacion(
            VerificacionCorreo verificacion) {

        when(verificacionRepository.findByTokenHash(
                verificacion.getTokenHash()))
            .thenReturn(Optional.of(verificacion));

        prepararUsuario(verificacion.getUsuario());
    }

    // Captura la entidad enviada al repositorio para guardarla.
    private VerificacionCorreo capturarVerificacion() {

        ArgumentCaptor<VerificacionCorreo> captor =
                ArgumentCaptor.forClass(
                    VerificacionCorreo.class
                );

        verify(verificacionRepository)
            .save(captor.capture());

        return captor.getValue();
    }

    // Comprueba que no se haya guardado ninguna verificación
    // ni solicitado la modificación del usuario.
    private void comprobarSinCambios() {

        verify(verificacionRepository, never())
            .save(any(VerificacionCorreo.class));

        verify(usuarioRepository, never())
            .save(any(Usuario.class));

        verify(verificacionRepository, never())
            .invalidarTokensVigentes(
                anyLong(),
                any(TipoVerificacion.class),
                any(LocalDateTime.class)
            );
    }

    // Comprueba que un usuario no pueda solicitar
    // el cambio de correo de otra persona.
    private void comprobarCambioAjeno(String rol) {

        // Simula un usuario con identificador 1.
        autenticarUsuario(ID_USUARIO, rol);

        // Intenta modificar el correo del usuario 2.
        assertThrows(
            AccessDeniedException.class,
            () -> verificacionService.solicitarCambioCorreo(
                2L,
                NUEVO_CORREO,
                CONTRASENA
            )
        );

        // La operación debe rechazarse antes de consultar
        // los repositorios o comprobar contraseñas.
        verifyNoInteractions(usuarioRepository);
        verifyNoInteractions(verificacionRepository);
        verifyNoInteractions(contrasenaService);
    }

    // =====================================================
    // BLOQUE A: SEGURIDAD DEL CAMBIO DE CORREO
    // =====================================================

    // Prueba 1: Permite solicitar el cambio de correo propio.
    @Test
    void debePermitirSolicitarCambioCorreoPropio() {

        Usuario usuario = prepararTitular();

        // Registra el momento anterior a la solicitud.
        LocalDateTime antes =
                LocalDateTime.now(ZONA_HORARIA);

        // Solicita el cambio de correo.
        String token =
                verificacionService.solicitarCambioCorreo(
                    ID_USUARIO,
                    NUEVO_CORREO,
                    CONTRASENA
                );

        LocalDateTime despues =
                LocalDateTime.now(ZONA_HORARIA);

        // Comprueba que el token tenga el formato esperado.
        assertNotNull(token);
        assertEquals(43, token.length());
        assertTrue(tokenService.esTokenValido(token));

        // Captura la verificación que se intentó guardar.
        VerificacionCorreo verificacion =
                capturarVerificacion();

        // Comprueba que la solicitud corresponda al titular.
        assertEquals(usuario, verificacion.getUsuario());

        assertEquals(
            NUEVO_CORREO,
            verificacion.getCorreoAVerificar()
        );

        assertEquals(
            TipoVerificacion.CAMBIO_CORREO,
            verificacion.getTipoVerificacion()
        );

        // Comprueba que se almacene el hash y no el token original.
        assertEquals(
            tokenService.generarHash(token),
            verificacion.getTokenHash()
        );

        assertEquals(
            64,
            verificacion.getTokenHash().length()
        );

        assertNotEquals(
            token,
            verificacion.getTokenHash()
        );

        // Comprueba que el token expire aproximadamente
        // 30 minutos después de generar la solicitud.
        assertFalse(
            verificacion.getFechaExpiracion()
                .isBefore(antes.plusMinutes(30))
        );

        assertFalse(
            verificacion.getFechaExpiracion()
                .isAfter(despues.plusMinutes(30))
        );

        // Comprueba que primero se invaliden los tokens anteriores
        // y después se guarde la nueva solicitud.
        InOrder orden = inOrder(verificacionRepository);

        orden.verify(verificacionRepository)
            .invalidarTokensVigentes(
                eq(ID_USUARIO),
                eq(TipoVerificacion.CAMBIO_CORREO),
                any(LocalDateTime.class)
            );

        orden.verify(verificacionRepository)
            .save(verificacion);

        // El correo actual debe conservarse hasta verificar el token.
        assertEquals(
            CORREO_ACTUAL,
            usuario.getCorreo()
        );

        verify(usuarioRepository, never())
            .save(any(Usuario.class));
    }

    // Prueba 2: Rechaza solicitudes sin autenticación.
    @Test
    void debeRechazarCambioSinAutenticacion() {

        SecurityContextHolder.clearContext();

        assertThrows(
            AccessDeniedException.class,
            () -> verificacionService.solicitarCambioCorreo(
                ID_USUARIO,
                NUEVO_CORREO,
                CONTRASENA
            )
        );

        verifyNoInteractions(usuarioRepository);
        verifyNoInteractions(verificacionRepository);
        verifyNoInteractions(contrasenaService);
    }

    // Prueba 3: Un cliente no puede cambiar correos ajenos.
    @Test
    void debeRechazarCambioAjenoComoCliente() {

        comprobarCambioAjeno("CLIENTE");
    }

    // Prueba 4: Un vendedor no puede cambiar correos ajenos.
    @Test
    void debeRechazarCambioAjenoComoVendedor() {

        comprobarCambioAjeno("VENDEDOR");
    }

    // Prueba 5: Un administrador tampoco puede utilizar
    // este método para cambiar el correo de otra persona.
    @Test
    void debeRechazarCambioAjenoComoAdministrador() {

        comprobarCambioAjeno("ADMINISTRADOR");
    }

    // Prueba 6: Rechaza una identidad de autenticación inválida.
    @Test
    void debeRechazarIdentidadInvalida() {

        // Simula un principal diferente a UsuarioAutenticado.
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
            () -> verificacionService.solicitarCambioCorreo(
                ID_USUARIO,
                NUEVO_CORREO,
                CONTRASENA
            )
        );

        verifyNoInteractions(usuarioRepository);
        verifyNoInteractions(verificacionRepository);
        verifyNoInteractions(contrasenaService);
    }

    // Prueba 7: Rechaza solicitudes de cuentas desactivadas.
    @Test
    void debeRechazarCambioEnCuentaDesactivada() {

        autenticarUsuario(ID_USUARIO, "CLIENTE");

        Usuario usuario = crearUsuario(false, true);

        prepararUsuario(usuario);

        assertThrows(
            AccessDeniedException.class,
            () -> verificacionService.solicitarCambioCorreo(
                ID_USUARIO,
                NUEVO_CORREO,
                CONTRASENA
            )
        );

        comprobarSinCambios();
    }

    // Prueba 8: Exige que el correo actual esté verificado.
    @Test
    void debeRechazarCambioConCorreoSinVerificar() {

        autenticarUsuario(ID_USUARIO, "CLIENTE");

        Usuario usuario = crearUsuario(true, false);

        prepararUsuario(usuario);

        assertThrows(
            IllegalStateException.class,
            () -> verificacionService.solicitarCambioCorreo(
                ID_USUARIO,
                NUEVO_CORREO,
                CONTRASENA
            )
        );

        comprobarSinCambios();
    }

    // Prueba 9: Rechaza una contraseña actual incorrecta.
    @Test
    void debeRechazarContrasenaActualIncorrecta() {

        prepararTitular();

        assertThrows(
            IllegalArgumentException.class,
            () -> verificacionService.solicitarCambioCorreo(
                ID_USUARIO,
                NUEVO_CORREO,
                "ClaveIncorrecta"
            )
        );

        comprobarSinCambios();
    }

    // Prueba 10: Rechaza un correo igual al actual.
    @Test
    void debeRechazarCorreoIgualAlActual() {

        prepararTitular();

        assertThrows(
            IllegalArgumentException.class,
            () -> verificacionService.solicitarCambioCorreo(
                ID_USUARIO,
                CORREO_ACTUAL,
                CONTRASENA
            )
        );

        comprobarSinCambios();
    }

    // Prueba 11: Rechaza un correo registrado por otro usuario.
    @Test
    void debeRechazarCorreoRegistradoPorOtraPersona() {

        prepararTitular();

        // Simula que el nuevo correo ya está registrado.
        when(usuarioRepository.existsByCorreoAndIdUsuarioNot(
                NUEVO_CORREO,
                ID_USUARIO))
            .thenReturn(true);

        assertThrows(
            IllegalArgumentException.class,
            () -> verificacionService.solicitarCambioCorreo(
                ID_USUARIO,
                NUEVO_CORREO,
                CONTRASENA
            )
        );

        comprobarSinCambios();
    }

    // Prueba 12: Comprueba la normalización del nuevo correo.
    @Test
    void debeNormalizarNuevoCorreo() {

        prepararTitular();

        // Envía el correo con espacios y letras mayúsculas.
        String token =
                verificacionService.solicitarCambioCorreo(
                    ID_USUARIO,
                    "  NUEVO@EXAMPLE.COM  ",
                    CONTRASENA
                );

        assertNotNull(token);

        VerificacionCorreo verificacion =
                capturarVerificacion();

        // Comprueba que se almacene el correo normalizado.
        assertEquals(
            NUEVO_CORREO,
            verificacion.getCorreoAVerificar()
        );

        // Comprueba que la búsqueda utilice el correo normalizado.
        verify(usuarioRepository)
            .existsByCorreoAndIdUsuarioNot(
                NUEVO_CORREO,
                ID_USUARIO
            );
    }

    // =====================================================
    // BLOQUE B: GENERACIÓN Y VERIFICACIÓN DE TOKENS
    // =====================================================

    // Prueba 13: Permite generar una verificación durante
    // el registro sin exigir una sesión previa.
    @Test
    void debeGenerarVerificacionRegistroSinSesion() {

        SecurityContextHolder.clearContext();

        Usuario usuario = crearUsuario(true, false);

        prepararUsuario(usuario);

        // Genera el token correspondiente al registro.
        String token =
                verificacionService.generarVerificacionRegistro(
                    ID_USUARIO
                );

        assertTrue(tokenService.esTokenValido(token));

        VerificacionCorreo verificacion =
                capturarVerificacion();

        assertEquals(
            TipoVerificacion.REGISTRO,
            verificacion.getTipoVerificacion()
        );

        assertEquals(
            CORREO_ACTUAL,
            verificacion.getCorreoAVerificar()
        );

        assertEquals(
            tokenService.generarHash(token),
            verificacion.getTokenHash()
        );

        // Comprueba que se invaliden verificaciones anteriores.
        verify(verificacionRepository)
            .invalidarTokensVigentes(
                eq(ID_USUARIO),
                eq(TipoVerificacion.REGISTRO),
                any(LocalDateTime.class)
            );

        // Generar un token no debe verificar todavía el correo.
        assertFalse(usuario.getCorreoVerificado());
    }

    // Prueba 14: Permite verificar el correo de registro
    // mediante un token válido sin iniciar sesión.
    @Test
    void debeVerificarCorreoRegistroSinSesion() {

        SecurityContextHolder.clearContext();

        Usuario usuario = crearUsuario(true, false);

        String token = tokenService.generarToken();

        VerificacionCorreo verificacion =
                crearVerificacion(
                    usuario,
                    CORREO_ACTUAL,
                    TipoVerificacion.REGISTRO,
                    token
                );

        prepararVerificacion(verificacion);

        // Simula el consumo correcto de un único token.
        when(verificacionRepository.consumirToken(
                eq(verificacion.getTokenHash()),
                any(LocalDateTime.class)))
            .thenReturn(1);

        assertDoesNotThrow(() ->
            verificacionService.verificarCorreo(token)
        );

        // Comprueba que el correo quede verificado.
        assertTrue(usuario.getCorreoVerificado());

        assertNotNull(
            usuario.getFechaVerificacionCorreo()
        );

        assertEquals(
            CORREO_ACTUAL,
            usuario.getCorreo()
        );

        // Comprueba que se consuma el token antes de guardar.
        InOrder orden = inOrder(
            verificacionRepository,
            usuarioRepository
        );

        orden.verify(verificacionRepository)
            .consumirToken(
                eq(verificacion.getTokenHash()),
                any(LocalDateTime.class)
            );

        orden.verify(usuarioRepository)
            .save(usuario);
    }

    // Prueba 15: Rechaza un token que no existe.
    @Test
    void debeRechazarTokenInexistente() {

        String token = tokenService.generarToken();

        String hash = tokenService.generarHash(token);

        when(verificacionRepository.findByTokenHash(hash))
            .thenReturn(Optional.empty());

        assertThrows(
            IllegalArgumentException.class,
            () -> verificacionService.verificarCorreo(token)
        );

        verifyNoInteractions(usuarioRepository);

        verify(verificacionRepository, never())
            .consumirToken(
                anyString(),
                any(LocalDateTime.class)
            );
    }

    // Prueba 16: Rechaza un token que el repositorio
    // no permite consumir.
    @Test
    void debeRechazarTokenNoConsumible() {

        Usuario usuario = crearUsuario(true, false);

        String token = tokenService.generarToken();

        VerificacionCorreo verificacion =
                crearVerificacion(
                    usuario,
                    CORREO_ACTUAL,
                    TipoVerificacion.REGISTRO,
                    token
                );

        prepararVerificacion(verificacion);

        // Simula que el token está vencido, usado o invalidado.
        // El repositorio indica que no actualizó ningún registro.
        when(verificacionRepository.consumirToken(
                eq(verificacion.getTokenHash()),
                any(LocalDateTime.class)))
            .thenReturn(0);

        assertThrows(
            IllegalArgumentException.class,
            () -> verificacionService.verificarCorreo(token)
        );

        // Comprueba que la cuenta continúe sin verificar.
        assertFalse(usuario.getCorreoVerificado());

        assertNull(
            usuario.getFechaVerificacionCorreo()
        );

        verify(usuarioRepository, never())
            .save(any(Usuario.class));
    }

    // Prueba 17: Rechaza tokens con formato incorrecto.
    @Test
    void debeRechazarFormatoTokenInvalido() {

        assertThrows(
            IllegalArgumentException.class,
            () -> verificacionService.verificarCorreo(
                "token-invalido"
            )
        );

        // El formato debe validarse antes de consultar MySQL.
        verifyNoInteractions(verificacionRepository);
        verifyNoInteractions(usuarioRepository);
    }

    // Prueba 18: Rechaza tokens nulos.
    @Test
    void debeRechazarTokenNulo() {

        assertThrows(
            IllegalArgumentException.class,
            () -> verificacionService.verificarCorreo(null)
        );

        verifyNoInteractions(verificacionRepository);
        verifyNoInteractions(usuarioRepository);
    }

    // Prueba 19: Impide generar verificaciones de registro
    // para correos que ya están verificados.
    @Test
    void debeRechazarRegistroConCorreoYaVerificado() {

        Usuario usuario = crearUsuario(true, true);

        prepararUsuario(usuario);

        assertThrows(
            IllegalStateException.class,
            () -> verificacionService.generarVerificacionRegistro(
                ID_USUARIO
            )
        );

        verifyNoInteractions(verificacionRepository);
    }

    // Prueba 20: Impide verificar el correo
    // de una cuenta desactivada.
    @Test
    void debeRechazarVerificacionCuentaDesactivada() {

        Usuario usuario = crearUsuario(false, false);

        String token = tokenService.generarToken();

        VerificacionCorreo verificacion =
                crearVerificacion(
                    usuario,
                    CORREO_ACTUAL,
                    TipoVerificacion.REGISTRO,
                    token
                );

        prepararVerificacion(verificacion);

        assertThrows(
            AccessDeniedException.class,
            () -> verificacionService.verificarCorreo(token)
        );

        assertFalse(usuario.getCorreoVerificado());

        verify(verificacionRepository, never())
            .consumirToken(
                anyString(),
                any(LocalDateTime.class)
            );

        verify(usuarioRepository, never())
            .save(any(Usuario.class));
    }

    // =====================================================
    // BLOQUE C: CONFIRMACIÓN DEL CAMBIO DE CORREO
    // =====================================================

    // Prueba 21: Permite confirmar el cambio de correo
    // mediante un token válido.
    @Test
    void debeConfirmarCambioCorreoConTokenValido() {

        SecurityContextHolder.clearContext();

        Usuario usuario = crearUsuario(true, true);

        String token = tokenService.generarToken();

        VerificacionCorreo verificacion =
                crearVerificacion(
                    usuario,
                    NUEVO_CORREO,
                    TipoVerificacion.CAMBIO_CORREO,
                    token
                );

        prepararVerificacion(verificacion);

        // Simula que el nuevo correo continúa disponible.
        when(usuarioRepository.existsByCorreoAndIdUsuarioNot(
                NUEVO_CORREO,
                ID_USUARIO))
            .thenReturn(false);

        // Simula que el token puede consumirse.
        when(verificacionRepository.consumirToken(
                eq(verificacion.getTokenHash()),
                any(LocalDateTime.class)))
            .thenReturn(1);

        assertDoesNotThrow(() ->
            verificacionService.verificarCorreo(token)
        );

        // Comprueba que el correo haya sido actualizado.
        assertEquals(
            NUEVO_CORREO,
            usuario.getCorreo()
        );

        assertTrue(usuario.getCorreoVerificado());

        assertNotNull(
            usuario.getFechaVerificacionCorreo()
        );

        verify(verificacionRepository)
            .consumirToken(
                eq(verificacion.getTokenHash()),
                any(LocalDateTime.class)
            );

        verify(cambios).invalidarTodo(ID_USUARIO);
        verify(usuarioRepository).save(usuario);
    }

    // Prueba 22: Rechaza el cambio si otra persona
    // registró el nuevo correo antes de confirmar el token.
    @Test
    void debeRechazarCambioSiCorreoYaFueOcupado() {

        Usuario usuario = crearUsuario(true, true);

        String token = tokenService.generarToken();

        VerificacionCorreo verificacion =
                crearVerificacion(
                    usuario,
                    NUEVO_CORREO,
                    TipoVerificacion.CAMBIO_CORREO,
                    token
                );

        prepararVerificacion(verificacion);

        // Simula que el correo dejó de estar disponible.
        when(usuarioRepository.existsByCorreoAndIdUsuarioNot(
                NUEVO_CORREO,
                ID_USUARIO))
            .thenReturn(true);

        assertThrows(
            IllegalStateException.class,
            () -> verificacionService.verificarCorreo(token)
        );

        // Comprueba que se conserve el correo original.
        assertEquals(
            CORREO_ACTUAL,
            usuario.getCorreo()
        );

        verify(verificacionRepository, never())
            .consumirToken(
                anyString(),
                any(LocalDateTime.class)
            );

        verify(usuarioRepository, never())
            .save(any(Usuario.class));
    }

    // =====================================================
    // BLOQUE D: VALIDACIÓN DEL NUEVO CORREO
    // =====================================================

    // Prueba 23: Rechaza un correo vacío.
    @Test
    void debeRechazarNuevoCorreoVacio() {

        prepararTitular();

        assertThrows(
            IllegalArgumentException.class,
            () -> verificacionService.solicitarCambioCorreo(
                ID_USUARIO,
                "   ",
                CONTRASENA
            )
        );

        comprobarSinCambios();
    }

    // Prueba 24: Rechaza un correo superior a 254 caracteres.
    @Test
    void debeRechazarCorreoDemasiadoLargo() {

        prepararTitular();

        // Genera un correo que supera la longitud permitida.
        String correoLargo =
                "a".repeat(255) + "@example.com";

        assertThrows(
            IllegalArgumentException.class,
            () -> verificacionService.solicitarCambioCorreo(
                ID_USUARIO,
                correoLargo,
                CONTRASENA
            )
        );

        comprobarSinCambios();
    }
}