
// Paquete de las pruebas del módulo de usuarios.
package com.panclick.usuarios.service;

import com.panclick.security.CambiosSeguridad;

// Herramientas para manejar listas y resultados opcionales.
import java.util.List;
import java.util.Optional;

// Componentes de persistencia y validación.
import jakarta.persistence.EntityManager;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;

// Anotaciones de JUnit.
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

// Permite capturar objetos enviados al repositorio.
import org.mockito.ArgumentCaptor;

// Componentes de Spring Security.
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

// Identidad utilizada por Panclick.
import com.panclick.security.UsuarioAutenticado;

// DTO del módulo de usuarios.
import com.panclick.usuarios.dto.RegistroUsuarioDTO;
import com.panclick.usuarios.dto.ActualizarPerfilDTO;
import com.panclick.usuarios.dto.UsuarioRespuestaDTO;

// Entidades del módulo de usuarios.
import com.panclick.usuarios.model.Usuario;
import com.panclick.usuarios.model.Rol;
import com.panclick.usuarios.model.MedioDeclaracionMayoriaEdad;

// Repositorio de usuarios.
import com.panclick.usuarios.repository.UsuarioRepository;

// Herramientas de JUnit y Mockito.
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// Pruebas unitarias del servicio de usuarios.
class UsuarioServiceTest {
    private final CambiosSeguridad cambios = mock(CambiosSeguridad.class);

    // Dependencias simuladas del servicio.
    private UsuarioRepository usuarioRepository;
    private RolService rolService;
    private ContrasenaService contrasenaService;
    private PoliticaPrivacidadService politicaService;
    private AutorizacionTratamientoService autorizacionService;
    private VerificacionCorreoService verificacionService;
    private EntityManager entityManager;

    // Validador real de las restricciones de los DTO.
    private ValidatorFactory validatorFactory;

    // Servicio real que se desea comprobar.
    private UsuarioService usuarioService;

    // Identificadores ficticios.
    private static final Long ID_CLIENTE = 1L;
    private static final Long ID_OTRO_CLIENTE = 2L;
    private static final Long ID_ADMINISTRADOR = 3L;
    private static final Long ID_VENDEDOR = 4L;
    private static final Long ID_POLITICA = 1L;

    // Datos ficticios utilizados exclusivamente en las pruebas.
    private static final String CONTRASENA = "PruebaSegura2026!";
    private static final String HASH = "hash-ficticio-de-prueba";
    private static final String TOKEN = "token-ficticio-de-prueba";

    // Prepara las dependencias antes de cada prueba.
    @BeforeEach
    void preparar() {

        SecurityContextHolder.clearContext();

        usuarioRepository = mock(UsuarioRepository.class);
        rolService = mock(RolService.class);
        contrasenaService = mock(ContrasenaService.class);

        politicaService =
                mock(PoliticaPrivacidadService.class);

        autorizacionService =
                mock(AutorizacionTratamientoService.class);

        verificacionService =
                mock(VerificacionCorreoService.class);

        entityManager = mock(EntityManager.class);

        // Crea el validador real de Jakarta Validation.
        validatorFactory =
                Validation.buildDefaultValidatorFactory();

        usuarioService = new UsuarioService(
            cambios,
            usuarioRepository,
            rolService,
            contrasenaService,
            politicaService,
            autorizacionService,
            verificacionService,
            entityManager,
            validatorFactory.getValidator()
        );
    }

    // Libera los recursos utilizados después de cada prueba.
    @AfterEach
    void limpiar() {

        SecurityContextHolder.clearContext();

        validatorFactory.close();
    }

    // Crea un rol ficticio.
    private Rol crearRol(Long id, String nombre) {

        Rol rol = new Rol();

        rol.setIdRol(id);
        rol.setNombre(nombre);

        return rol;
    }

    // Crea un usuario ficticio con los datos necesarios.
    private Usuario crearUsuario(
            Long id,
            String nombreRol,
            boolean activo) {

        Long idRol = switch (nombreRol) {
            case "ADMINISTRADOR" -> 1L;
            case "VENDEDOR" -> 2L;
            default -> 3L;
        };

        Usuario usuario = new Usuario();

        usuario.setIdUsuario(id);
        usuario.setNombre("Camilo");
        usuario.setApellido("Prueba");
        usuario.setCorreo("usuario" + id + "@example.com");
        usuario.setTelefono("3000000000");
        usuario.setHashContrasena(HASH);

        usuario.setRol(
            crearRol(idRol, nombreRol)
        );

        usuario.setEstaActivo(activo);
        usuario.setCorreoVerificado(true);
        usuario.setDeclaraMayoriaDeEdad(true);

        return usuario;
    }

    // Simula la autenticación de un usuario de Panclick.
    private void autenticar(Long id, String rol) {

        UsuarioAutenticado principal =
                new UsuarioAutenticado(
                    id,
                    "usuario" + id + "@example.com",
                    rol
                );

        UsernamePasswordAuthenticationToken autenticacion =
                UsernamePasswordAuthenticationToken.authenticated(
                    principal,
                    null,
                    principal.getAuthorities()
                );

        SecurityContextHolder.getContext()
            .setAuthentication(autenticacion);
    }

    // Simula una consulta normal del usuario.
    private void simularUsuario(Usuario usuario) {

        when(usuarioRepository.findById(
                usuario.getIdUsuario()))
            .thenReturn(Optional.of(usuario));
    }

    // Simula una consulta con bloqueo del usuario.
    private void simularUsuarioConBloqueo(Usuario usuario) {

        when(usuarioRepository.buscarPorIdConBloqueo(
                usuario.getIdUsuario()))
            .thenReturn(Optional.of(usuario));
    }

    // Prepara un administrador activo y autenticado.
    private Usuario prepararAdministrador() {

        Usuario administrador = crearUsuario(
            ID_ADMINISTRADOR,
            "ADMINISTRADOR",
            true
        );

        autenticar(
            ID_ADMINISTRADOR,
            "ADMINISTRADOR"
        );

        simularUsuario(administrador);
        simularUsuarioConBloqueo(administrador);

        return administrador;
    }

    // Construye los datos de un registro válido.
    private RegistroUsuarioDTO crearRegistro(
            boolean mayorDeEdad,
            boolean autoriza,
            String confirmacion) {

        return new RegistroUsuarioDTO(
            " Camilo ",
            " Prueba ",
            "CLIENTE@EXAMPLE.COM",
            "3000000000",
            CONTRASENA,
            confirmacion,
            mayorDeEdad,
            autoriza,
            ID_POLITICA
        );
    }

    // Construye los datos válidos para actualizar un perfil.
    private ActualizarPerfilDTO crearActualizacion() {

        return new ActualizarPerfilDTO(
            " Andrés ",
            " García ",
            "3100000000"
        );
    }

    // Prueba 1: Permitir el registro público de un cliente.
    @Test
    void debeRegistrarClienteSinAutenticacion() {

        Rol rolCliente = crearRol(3L, "CLIENTE");

        when(rolService.buscarPorNombre("CLIENTE"))
            .thenReturn(rolCliente);

        when(contrasenaService.generarHash(CONTRASENA))
            .thenReturn(HASH);

        when(verificacionService
                .generarVerificacionRegistro(ID_CLIENTE))
            .thenReturn(TOKEN);

        // Simula el identificador generado por MySQL.
        when(usuarioRepository.saveAndFlush(
                any(Usuario.class)))
            .thenAnswer(invocacion -> {

                Usuario usuario = invocacion.getArgument(0);

                usuario.setIdUsuario(ID_CLIENTE);

                return usuario;
            });

        UsuarioService.ResultadoRegistro resultado =
                usuarioService.registrarUsuario(
                    crearRegistro(true, true, CONTRASENA)
                );

        ArgumentCaptor<Usuario> captor =
                ArgumentCaptor.forClass(Usuario.class);

        verify(usuarioRepository)
            .saveAndFlush(captor.capture());

        Usuario usuarioGuardado = captor.getValue();

        assertEquals(ID_CLIENTE, resultado.usuario().idUsuario());
        assertEquals("CLIENTE", resultado.usuario().rol());
        assertEquals("Camilo", resultado.usuario().nombre());
        assertEquals("Prueba", resultado.usuario().apellido());

        assertEquals(
            "cliente@example.com",
            resultado.usuario().correo()
        );

        assertTrue(resultado.usuario().estaActivo());
        assertFalse(resultado.usuario().correoVerificado());
        assertTrue(resultado.usuario().declaraMayoriaDeEdad());

        assertEquals(HASH, usuarioGuardado.getHashContrasena());
        assertNotNull(
            usuarioGuardado.getFechaDeclaracionMayoriaEdad()
        );

        assertEquals(
            MedioDeclaracionMayoriaEdad.REGISTRO_WEB,
            usuarioGuardado.getMedioDeclaracionMayoriaEdad()
        );

        assertEquals(TOKEN, resultado.tokenVerificacion());

        verify(contrasenaService).validarConfirmacion(
            CONTRASENA,
            CONTRASENA
        );

        verify(politicaService)
            .validarPoliticaVigente(ID_POLITICA);

        verify(rolService).buscarPorNombre("CLIENTE");

        verify(autorizacionService)
            .registrarAutorizacionInicial(
                ID_CLIENTE,
                ID_POLITICA,
                true
            );

        verify(verificacionService)
            .generarVerificacionRegistro(ID_CLIENTE);

        verify(entityManager).refresh(usuarioGuardado);
    }

    // Prueba 2: Rechazar un correo registrado previamente.
    @Test
    void debeRechazarCorreoDuplicado() {

        when(usuarioRepository.existsByCorreo(
                "cliente@example.com"))
            .thenReturn(true);

        assertThrows(
            IllegalArgumentException.class,
            () -> usuarioService.registrarUsuario(
                crearRegistro(true, true, CONTRASENA)
            )
        );

        verify(usuarioRepository, never())
            .saveAndFlush(any(Usuario.class));

        verifyNoInteractions(
            autorizacionService,
            verificacionService
        );
    }

    // Prueba 3: Rechazar el registro sin mayoría de edad.
    @Test
    void debeRechazarRegistroSinMayoriaDeEdad() {

        assertThrows(
            IllegalArgumentException.class,
            () -> usuarioService.registrarUsuario(
                crearRegistro(false, true, CONTRASENA)
            )
        );

        verifyNoInteractions(usuarioRepository);
    }

    // Prueba 4: Rechazar el registro sin consentimiento.
    @Test
    void debeRechazarRegistroSinConsentimiento() {

        assertThrows(
            IllegalArgumentException.class,
            () -> usuarioService.registrarUsuario(
                crearRegistro(true, false, CONTRASENA)
            )
        );

        verifyNoInteractions(usuarioRepository);
    }

    // Prueba 5: Rechazar contraseñas diferentes.
    @Test
    void debeRechazarContrasenasDiferentes() {

        assertThrows(
            IllegalArgumentException.class,
            () -> usuarioService.registrarUsuario(
                crearRegistro(
                    true,
                    true,
                    "OtraContrasena2026!"
                )
            )
        );

        verifyNoInteractions(usuarioRepository);
    }

    // Prueba 6: Rechazar un registro sin datos.
    @Test
    void debeRechazarRegistroNulo() {

        assertThrows(
            IllegalArgumentException.class,
            () -> usuarioService.registrarUsuario(null)
        );

        verifyNoInteractions(usuarioRepository);
    }

    // Prueba 7: Rechazar una política que no está vigente.
    @Test
    void debeRechazarPoliticaNoVigente() {

        when(contrasenaService.generarHash(CONTRASENA))
            .thenReturn(HASH);

        when(politicaService.validarPoliticaVigente(ID_POLITICA))
            .thenThrow(new IllegalArgumentException(
                "La política no está vigente"
            ));

        assertThrows(
            IllegalArgumentException.class,
            () -> usuarioService.registrarUsuario(
                crearRegistro(true, true, CONTRASENA)
            )
        );

        verify(usuarioRepository, never())
            .saveAndFlush(any(Usuario.class));

        verifyNoInteractions(
            autorizacionService,
            verificacionService
        );
    }

    // Prueba 8: Permitir consultar el perfil propio.
    @Test
    void debeConsultarPerfilPropio() {

        Usuario cliente = crearUsuario(
            ID_CLIENTE, "CLIENTE", true
        );

        autenticar(ID_CLIENTE, "CLIENTE");
        simularUsuario(cliente);

        UsuarioRespuestaDTO resultado =
                usuarioService.consultarPerfil(ID_CLIENTE);

        assertEquals(ID_CLIENTE, resultado.idUsuario());
        assertEquals(cliente.getCorreo(), resultado.correo());
        assertEquals("CLIENTE", resultado.rol());
    }

    // Prueba 9: Impedir consultar un perfil sin autenticación.
    @Test
    void debeRechazarConsultaSinAutenticacion() {

        assertThrows(
            AccessDeniedException.class,
            () -> usuarioService.consultarPerfil(ID_CLIENTE)
        );

        verifyNoInteractions(usuarioRepository);
    }

    // Prueba 10: Impedir consultar el perfil de otra persona.
    @Test
    void debeRechazarConsultaDePerfilAjeno() {

        autenticar(ID_CLIENTE, "CLIENTE");

        assertThrows(
            AccessDeniedException.class,
            () -> usuarioService.consultarPerfil(
                ID_OTRO_CLIENTE
            )
        );

        verifyNoInteractions(usuarioRepository);
    }

    // Prueba 11: Impedir consultar desde una cuenta desactivada.
    @Test
    void debeRechazarPerfilDeCuentaDesactivada() {

        Usuario cliente = crearUsuario(
            ID_CLIENTE, "CLIENTE", false
        );

        autenticar(ID_CLIENTE, "CLIENTE");
        simularUsuario(cliente);

        assertThrows(
            AccessDeniedException.class,
            () -> usuarioService.consultarPerfil(ID_CLIENTE)
        );
    }

    // Prueba 12: Actualizar los datos permitidos del perfil propio.
    @Test
    void debeActualizarPerfilPropio() {

        Usuario cliente = crearUsuario(
            ID_CLIENTE, "CLIENTE", true
        );

        autenticar(ID_CLIENTE, "CLIENTE");
        simularUsuarioConBloqueo(cliente);

        String correoOriginal = cliente.getCorreo();

        UsuarioRespuestaDTO resultado =
                usuarioService.actualizarPerfil(
                    ID_CLIENTE,
                    crearActualizacion()
                );

        assertEquals("Andrés", resultado.nombre());
        assertEquals("García", resultado.apellido());
        assertEquals("3100000000", resultado.telefono());

        // Comprueba que no se modifiquen datos protegidos.
        assertEquals(correoOriginal, resultado.correo());
        assertEquals("CLIENTE", resultado.rol());
        assertEquals(HASH, cliente.getHashContrasena());
        assertTrue(resultado.estaActivo());
        assertTrue(resultado.correoVerificado());

        verify(usuarioRepository).saveAndFlush(cliente);
        verify(entityManager).refresh(cliente);
    }

    // Prueba 13: Impedir actualizar el perfil de otra persona.
    @Test
    void debeRechazarActualizacionDePerfilAjeno() {

        autenticar(ID_CLIENTE, "CLIENTE");

        assertThrows(
            AccessDeniedException.class,
            () -> usuarioService.actualizarPerfil(
                ID_OTRO_CLIENTE,
                crearActualizacion()
            )
        );

        verifyNoInteractions(usuarioRepository);
    }

    // Prueba 14: Rechazar una actualización con teléfono inválido.
    @Test
    void debeRechazarTelefonoInvalido() {

        autenticar(ID_CLIENTE, "CLIENTE");

        ActualizarPerfilDTO datos =
                new ActualizarPerfilDTO(
                    "Camilo",
                    "Prueba",
                    "12345"
                );

        assertThrows(
            IllegalArgumentException.class,
            () -> usuarioService.actualizarPerfil(
                ID_CLIENTE,
                datos
            )
        );

        verifyNoInteractions(usuarioRepository);
    }

    // Prueba 15: Impedir modificar una cuenta desactivada.
    @Test
    void debeRechazarActualizacionDeCuentaDesactivada() {

        Usuario cliente = crearUsuario(
            ID_CLIENTE, "CLIENTE", false
        );

        autenticar(ID_CLIENTE, "CLIENTE");
        simularUsuarioConBloqueo(cliente);

        assertThrows(
            AccessDeniedException.class,
            () -> usuarioService.actualizarPerfil(
                ID_CLIENTE,
                crearActualizacion()
            )
        );

        verify(usuarioRepository, never())
            .saveAndFlush(any(Usuario.class));
    }

    @Test
    void consultaAdministrativaUsaElUsuarioSolicitadoYVerificaExistencia() {
        prepararAdministrador();
        simularUsuario(crearUsuario(ID_CLIENTE, "CLIENTE", true));
        assertEquals(ID_CLIENTE, usuarioService.consultarCuenta(ID_ADMINISTRADOR, ID_CLIENTE).idUsuario());
        assertThrows(IllegalArgumentException.class, () -> usuarioService.consultarCuenta(ID_ADMINISTRADOR, 999L));
    }

    @Test
    void impidePaginasInvalidasAntesDeConsultarElListado() {
        prepararAdministrador();
        for (int[] pagina : List.of(new int[]{-1, 20}, new int[]{0, 0}, new int[]{0, 101},
                new int[]{Integer.MAX_VALUE, 100})) {
            assertThrows(IllegalArgumentException.class, () ->
                    usuarioService.listarUsuarios(ID_ADMINISTRADOR, pagina[0], pagina[1]));
        }
        verify(usuarioRepository, never()).findAll(any(org.springframework.data.domain.Pageable.class));
    }

    @Test
    void registroYPerfilAdmitenHastaCienLetrasUnicode() {
        try (var fabrica = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            var validador = fabrica.getValidator();
            for (String valido : List.of("Al", "Ána", "O’Neil", "Jean-Luc", "De la Cruz", "𐐀".repeat(100))) {
                assertTrue(validador.validate(new ActualizarPerfilDTO(valido, valido, "3000000000")).isEmpty());
                var registro = new RegistroUsuarioDTO(valido, valido, "  DOS@Example.invalid ", "3000000000",
                        CONTRASENA, CONTRASENA, true, true, 1L);
                assertTrue(validador.validate(registro).isEmpty());
                assertEquals("dos@example.invalid", registro.correo());
            }
            for (String invalido : List.of("A", "Ab2", "An@", "𐐀".repeat(101))) {
                assertFalse(validador.validate(new ActualizarPerfilDTO("Ana", invalido, "3000000000")).isEmpty());
                assertFalse(validador.validate(new RegistroUsuarioDTO(invalido, "Ana", "a@example.invalid",
                        "3000000000", CONTRASENA, CONTRASENA, true, true, 1L)).isEmpty());
            }
        }
    }

    // Prueba 16: Permitir al administrador listar usuarios.
    @Test
    void debeListarUsuariosComoAdministrador() {

        Usuario administrador = prepararAdministrador();

        Usuario cliente = crearUsuario(
            ID_CLIENTE, "CLIENTE", true
        );

        var pagina = com.panclick.usuarios.dto.PaginaConsulta.de(0, 20, "idUsuario");
        when(usuarioRepository.findAll(pagina))
            .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(administrador, cliente)));

        List<UsuarioRespuestaDTO> resultado =
                usuarioService.listarUsuarios(ID_ADMINISTRADOR);

        assertEquals(2, resultado.size());
        assertEquals("ADMINISTRADOR", resultado.get(0).rol());
        assertEquals("CLIENTE", resultado.get(1).rol());

        verify(usuarioRepository).findAll(pagina);
    }

    // Prueba 17: Impedir que un cliente liste usuarios.
    @Test
    void debeRechazarListadoPorCliente() {

        Usuario cliente = crearUsuario(
            ID_CLIENTE, "CLIENTE", true
        );

        autenticar(ID_CLIENTE, "CLIENTE");
        simularUsuario(cliente);

        assertThrows(
            AccessDeniedException.class,
            () -> usuarioService.listarUsuarios(ID_CLIENTE)
        );

        verify(usuarioRepository, never()).findAll();
    }

    // Prueba 18: Impedir la suplantación de un administrador.
    @Test
    void debeRechazarIdentificadorAdministrativoAjeno() {

        autenticar(ID_CLIENTE, "CLIENTE");

        assertThrows(
            AccessDeniedException.class,
            () -> usuarioService.listarUsuarios(
                ID_ADMINISTRADOR
            )
        );

        verifyNoInteractions(usuarioRepository);
    }

    // Prueba 19: Permitir asignar un rol oficial a otro usuario.
    @Test
    void debeAsignarRolComoAdministrador() {

        Usuario administrador = prepararAdministrador();

        Usuario cliente = crearUsuario(
            ID_CLIENTE, "CLIENTE", true
        );

        simularUsuarioConBloqueo(cliente);

        Rol vendedor = crearRol(2L, "VENDEDOR");

        when(rolService.buscarPorId(2L))
            .thenReturn(vendedor);

        UsuarioRespuestaDTO resultado =
                usuarioService.asignarRol(
                    ID_CLIENTE,
                    2L,
                    ID_ADMINISTRADOR
                );

        verify(cambios).invalidarTodo(ID_CLIENTE);
        assertEquals("VENDEDOR", resultado.rol());
        assertSame(vendedor, cliente.getRol());

        assertSame(
            administrador,
            cliente.getUsuarioQueAsignaRol()
        );

        verify(usuarioRepository).saveAndFlush(cliente);
        verify(entityManager).refresh(cliente);
    }

    // Prueba 20: Impedir que un vendedor asigne roles.
    @Test
    void debeRechazarAsignacionPorVendedor() {

        Usuario vendedor = crearUsuario(
            ID_VENDEDOR, "VENDEDOR", true
        );

        autenticar(ID_VENDEDOR, "VENDEDOR");
        simularUsuarioConBloqueo(vendedor);

        assertThrows(
            AccessDeniedException.class,
            () -> usuarioService.asignarRol(
                ID_CLIENTE,
                1L,
                ID_VENDEDOR
            )
        );

        verifyNoInteractions(rolService);

        verify(usuarioRepository, never())
            .saveAndFlush(any(Usuario.class));
    }

    // Prueba 21: Rechazar permisos administrativos desactualizados.
    @Test
    void debeRechazarAdministradorConRolModificado() {

        Usuario usuario = crearUsuario(
            ID_ADMINISTRADOR, "CLIENTE", true
        );

        // La sesión conserva el rol anterior.
        autenticar(ID_ADMINISTRADOR, "ADMINISTRADOR");

        simularUsuarioConBloqueo(usuario);

        assertThrows(
            AccessDeniedException.class,
            () -> usuarioService.asignarRol(
                ID_CLIENTE,
                2L,
                ID_ADMINISTRADOR
            )
        );

        verifyNoInteractions(rolService);
    }

    // Prueba 22: Impedir que el administrador cambie su propio rol.
    @Test
    void debeRechazarCambioDeRolPropio() {

        prepararAdministrador();

        assertThrows(
            IllegalArgumentException.class,
            () -> usuarioService.asignarRol(
                ID_ADMINISTRADOR,
                3L,
                ID_ADMINISTRADOR
            )
        );

        verifyNoInteractions(rolService);

        verify(usuarioRepository, never())
            .saveAndFlush(any(Usuario.class));
    }

    // Prueba 23: Rechazar un rol que no pertenece a Panclick.
    @Test
    void debeRechazarAsignacionDeRolNoPermitido() {

        prepararAdministrador();

        Usuario cliente = crearUsuario(
            ID_CLIENTE, "CLIENTE", true
        );

        simularUsuarioConBloqueo(cliente);

        when(rolService.buscarPorId(99L))
            .thenReturn(crearRol(99L, "DOMICILIARIO"));

        assertThrows(
            IllegalArgumentException.class,
            () -> usuarioService.asignarRol(
                ID_CLIENTE,
                99L,
                ID_ADMINISTRADOR
            )
        );

        assertEquals("CLIENTE", cliente.getRol().getNombre());

        verify(usuarioRepository, never())
            .saveAndFlush(any(Usuario.class));
    }

    // Prueba 24: Permitir desactivar y reactivar una cuenta.
    @Test
    void debeCambiarEstadoDeOtroUsuario() {

        prepararAdministrador();

        Usuario cliente = crearUsuario(
            ID_CLIENTE, "CLIENTE", true
        );

        simularUsuarioConBloqueo(cliente);

        UsuarioRespuestaDTO desactivado =
                usuarioService.cambiarEstadoUsuario(
                    ID_CLIENTE,
                    false,
                    ID_ADMINISTRADOR
                );

        assertFalse(desactivado.estaActivo());

        UsuarioRespuestaDTO reactivado =
                usuarioService.cambiarEstadoUsuario(
                    ID_CLIENTE,
                    true,
                    ID_ADMINISTRADOR
                );

        assertTrue(reactivado.estaActivo());
        verify(cambios).invalidarTodo(ID_CLIENTE);

        verify(usuarioRepository, times(2))
            .saveAndFlush(cliente);

        // La desactivación no elimina físicamente al usuario.
        verify(usuarioRepository, never()).delete(cliente);

        verify(usuarioRepository, never())
            .deleteById(ID_CLIENTE);
    }

    // Prueba 25: Impedir que el administrador desactive su cuenta.
    @Test
    void debeRechazarDesactivacionDeCuentaPropia() {

        prepararAdministrador();

        assertThrows(
            IllegalArgumentException.class,
            () -> usuarioService.cambiarEstadoUsuario(
                ID_ADMINISTRADOR,
                false,
                ID_ADMINISTRADOR
            )
        );

        verify(usuarioRepository, never())
            .saveAndFlush(any(Usuario.class));
    }
}
