package com.panclick.usuarios.service;

// Herramientas para manejar resultados opcionales.
import java.util.Optional;

// Componentes de persistencia y validación.
import jakarta.persistence.EntityManager;
import jakarta.validation.Validator;

// Anotaciones de JUnit.
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

// Permite verificar el orden de ejecución de las operaciones.
import org.mockito.InOrder;

// Componentes de seguridad de Spring.
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

// Componentes de seguridad de Panclick.
import com.panclick.security.CambiosSeguridad;
import com.panclick.security.UsuarioAutenticado;

// Entidades del módulo de usuarios.
import com.panclick.usuarios.model.Usuario;
import com.panclick.usuarios.model.Rol;

// DTO de respuesta.
import com.panclick.usuarios.dto.UsuarioRespuestaDTO;

// Repositorio de usuarios.
import com.panclick.usuarios.repository.UsuarioRepository;

// Herramientas de JUnit y Mockito.
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// Comprueba los controles administrativos de Panclick.
//
// Estas pruebas verifican los permisos, el orden de bloqueo,
// la protección del administrador responsable y la invalidación
// de sesiones y tokens.
//
// Los repositorios son simulados mediante Mockito.
// La concurrencia real se comprobará posteriormente con MySQL.
class AdministracionUsuariosTest {

    // =========================================================
    // DEPENDENCIAS
    // =========================================================

    private UsuarioRepository usuarioRepository;

    private RolService rolService;

    private CambiosSeguridad cambiosSeguridad;

    private EntityManager entityManager;

    private UsuarioService usuarioService;

    // Identificadores ficticios de usuarios.
    private static final Long ID_MENOR = 1L;

    private static final Long ID_MAYOR = 5L;

    // Identificadores de los roles oficiales.
    private static final Long ROL_ADMINISTRADOR = 1L;

    private static final Long ROL_VENDEDOR = 2L;

    private static final Long ROL_CLIENTE = 3L;

    // =========================================================
    // PREPARACIÓN DE LAS PRUEBAS
    // =========================================================

    // Inicializa las dependencias antes de cada prueba.
    @BeforeEach
    void preparar() {

        // Elimina cualquier autenticación anterior.
        SecurityContextHolder.clearContext();

        // Crea las dependencias simuladas.
        usuarioRepository = mock(UsuarioRepository.class);

        rolService = mock(RolService.class);

        cambiosSeguridad = mock(CambiosSeguridad.class);

        entityManager = mock(EntityManager.class);

        // Crea el servicio real que se desea comprobar.
        usuarioService = new UsuarioService(
                cambiosSeguridad,
                usuarioRepository,
                rolService,
                mock(ContrasenaService.class),
                mock(PoliticaPrivacidadService.class),
                mock(AutorizacionTratamientoService.class),
                mock(VerificacionCorreoService.class),
                entityManager,
                mock(Validator.class)
        );
    }

    // Limpia la autenticación después de cada prueba.
    @AfterEach
    void limpiar() {

        SecurityContextHolder.clearContext();
    }

    // =========================================================
    // MÉTODOS AUXILIARES
    // =========================================================

    // Crea uno de los roles oficiales de Panclick.
    private Rol crearRol(String nombre) {

        Rol rol = new Rol();

        Long identificador = switch (nombre) {

            case "ADMINISTRADOR" -> ROL_ADMINISTRADOR;

            case "VENDEDOR" -> ROL_VENDEDOR;

            case "CLIENTE" -> ROL_CLIENTE;

            default -> throw new IllegalArgumentException(
                    "Rol de prueba no permitido"
            );
        };

        rol.setIdRol(identificador);

        rol.setNombre(nombre);

        return rol;
    }

    // Crea un usuario ficticio con los datos necesarios.
    private Usuario crearUsuario(
            Long identificador,
            String nombreRol,
            boolean activo,
            boolean verificado) {

        Usuario usuario = new Usuario();

        usuario.setIdUsuario(identificador);

        usuario.setNombre("Usuario");

        usuario.setApellido("Prueba");

        usuario.setCorreo(
                "usuario" + identificador + "@example.invalid"
        );

        usuario.setTelefono("3000000000");

        usuario.setHashContrasena("hash-ficticio");

        usuario.setRol(
                crearRol(nombreRol)
        );

        usuario.setEstaActivo(activo);

        usuario.setCorreoVerificado(verificado);

        usuario.setDeclaraMayoriaDeEdad(true);

        return usuario;
    }

    // Simula una sesión autenticada.
    private void autenticar(
            Long identificador,
            String nombreRol) {

        UsuarioAutenticado principal =
                new UsuarioAutenticado(
                        identificador,
                        "usuario" + identificador + "@example.invalid",
                        nombreRol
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

    // Simula la consulta de un usuario con bloqueo.
    private void simularBloqueo(Usuario usuario) {

        when(usuarioRepository.buscarPorIdConBloqueo(
                usuario.getIdUsuario()
        )).thenReturn(
                Optional.of(usuario)
        );
    }

    // Prepara un administrador activo, verificado y autenticado.
    private Usuario prepararAdministrador(Long identificador) {

        Usuario administrador = crearUsuario(
                identificador,
                "ADMINISTRADOR",
                true,
                true
        );

        autenticar(
                identificador,
                "ADMINISTRADOR"
        );

        simularBloqueo(administrador);

        return administrador;
    }

    // Comprueba que una operación rechazada no produzca
    // modificaciones ni invalidaciones de seguridad.
    private void verificarSinModificaciones() {

        verify(usuarioRepository, never())
                .saveAndFlush(any(Usuario.class));

        verify(entityManager, never())
                .refresh(any(Usuario.class));

        verifyNoInteractions(cambiosSeguridad);
    }

    // =========================================================
    // PROTECCIÓN DEL ADMINISTRADOR
    // =========================================================

    // Prueba 1:
    // Impide que un administrador elimine su propio rol.
    @Test
    void debeImpedirCambioDeRolDelAdministradorResponsable() {

        Usuario administrador =
                prepararAdministrador(ID_MENOR);

        assertThrows(
                IllegalArgumentException.class,
                () -> usuarioService.asignarRol(
                        ID_MENOR,
                        ROL_CLIENTE,
                        ID_MENOR
                )
        );

        assertEquals(
                "ADMINISTRADOR",
                administrador.getRol().getNombre()
        );

        assertTrue(administrador.getEstaActivo());

        assertTrue(administrador.getCorreoVerificado());

        verificarSinModificaciones();

        verifyNoInteractions(rolService);
    }

    // Prueba 2:
    // Impide que un administrador desactive su propia cuenta.
    @Test
    void debeImpedirDesactivacionDelAdministradorResponsable() {

        Usuario administrador =
                prepararAdministrador(ID_MENOR);

        assertThrows(
                IllegalArgumentException.class,
                () -> usuarioService.cambiarEstadoUsuario(
                        ID_MENOR,
                        false,
                        ID_MENOR
                )
        );

        assertTrue(administrador.getEstaActivo());

        verificarSinModificaciones();
    }

    // Prueba 3:
    // Permite desactivar otro administrador conservando
    // activo y verificado al administrador responsable.
    @Test
    void debeConservarAdministradorResponsableAlDesactivarOtro() {

        Usuario responsable =
                prepararAdministrador(ID_MENOR);

        Usuario objetivo = crearUsuario(
                ID_MAYOR,
                "ADMINISTRADOR",
                true,
                true
        );

        simularBloqueo(objetivo);

        UsuarioRespuestaDTO resultado =
                usuarioService.cambiarEstadoUsuario(
                        ID_MAYOR,
                        false,
                        ID_MENOR
                );

        assertFalse(resultado.estaActivo());

        assertTrue(responsable.getEstaActivo());

        assertTrue(responsable.getCorreoVerificado());

        assertEquals(
                "ADMINISTRADOR",
                responsable.getRol().getNombre()
        );

        verify(usuarioRepository)
                .saveAndFlush(objetivo);

        verify(cambiosSeguridad)
                .invalidarTodo(ID_MAYOR);

        verify(cambiosSeguridad, never())
                .invalidarTodo(ID_MENOR);
    }

    // Prueba 4:
    // Permite modificar el rol de otro administrador
    // conservando los permisos del responsable.
    @Test
    void debeConservarAdministradorResponsableAlCambiarOtroRol() {

        Usuario responsable =
                prepararAdministrador(ID_MENOR);

        Usuario objetivo = crearUsuario(
                ID_MAYOR,
                "ADMINISTRADOR",
                true,
                true
        );

        simularBloqueo(objetivo);

        Rol vendedor = crearRol("VENDEDOR");

        when(rolService.buscarPorId(ROL_VENDEDOR))
                .thenReturn(vendedor);

        UsuarioRespuestaDTO resultado =
                usuarioService.asignarRol(
                        ID_MAYOR,
                        ROL_VENDEDOR,
                        ID_MENOR
                );

        assertEquals("VENDEDOR", resultado.rol());

        assertEquals(
                "ADMINISTRADOR",
                responsable.getRol().getNombre()
        );

        assertTrue(responsable.getEstaActivo());

        assertTrue(responsable.getCorreoVerificado());

        assertSame(
                responsable,
                objetivo.getUsuarioQueAsignaRol()
        );

        verify(cambiosSeguridad)
                .invalidarTodo(ID_MAYOR);

        verify(cambiosSeguridad, never())
                .invalidarTodo(ID_MENOR);
    }

    // =========================================================
    // REVALIDACIÓN DE PERMISOS
    // =========================================================

    // Prueba 5:
    // Rechaza un administrador cuya cuenta fue desactivada.
    @Test
    void debeRechazarAdministradorDesactivado() {

        Usuario administrador = crearUsuario(
                ID_MAYOR,
                "ADMINISTRADOR",
                false,
                true
        );

        Usuario objetivo = crearUsuario(
                ID_MENOR,
                "CLIENTE",
                true,
                true
        );

        autenticar(ID_MAYOR, "ADMINISTRADOR");

        simularBloqueo(administrador);

        simularBloqueo(objetivo);

        assertThrows(
                AccessDeniedException.class,
                () -> usuarioService.cambiarEstadoUsuario(
                        ID_MENOR,
                        false,
                        ID_MAYOR
                )
        );

        assertTrue(objetivo.getEstaActivo());

        verificarSinModificaciones();
    }

    // Prueba 6:
    // Rechaza administradores sin correo verificado.
    @Test
    void debeRechazarAdministradorNoVerificado() {

        Usuario administrador = crearUsuario(
                ID_MENOR,
                "ADMINISTRADOR",
                true,
                false
        );

        autenticar(ID_MENOR, "ADMINISTRADOR");

        simularBloqueo(administrador);

        assertThrows(
                AccessDeniedException.class,
                () -> usuarioService.asignarRol(
                        ID_MAYOR,
                        ROL_VENDEDOR,
                        ID_MENOR
                )
        );

        verificarSinModificaciones();

        verifyNoInteractions(rolService);

        // No debe consultar al objetivo cuando puede
        // rechazar primero al administrador responsable.
        verify(usuarioRepository, never())
                .buscarPorIdConBloqueo(ID_MAYOR);
    }

    // Prueba 7:
    // Rechaza una sesión que conserva permisos administrativos
    // aunque el usuario ya tenga otro rol en MySQL.
    @Test
    void debeRechazarPermisosAdministrativosDesactualizados() {

        Usuario responsable = crearUsuario(
                ID_MAYOR,
                "VENDEDOR",
                true,
                true
        );

        Usuario objetivo = crearUsuario(
                ID_MENOR,
                "CLIENTE",
                true,
                true
        );

        // La sesión conserva el rol anterior.
        autenticar(ID_MAYOR, "ADMINISTRADOR");

        simularBloqueo(responsable);

        simularBloqueo(objetivo);

        assertThrows(
                AccessDeniedException.class,
                () -> usuarioService.asignarRol(
                        ID_MENOR,
                        ROL_ADMINISTRADOR,
                        ID_MAYOR
                )
        );

        assertEquals(
                "CLIENTE",
                objetivo.getRol().getNombre()
        );

        verificarSinModificaciones();

        verifyNoInteractions(rolService);
    }

    // Prueba 8:
    // Impide utilizar el identificador de otro administrador.
    @Test
    void debeRechazarSuplantacionDelAdministrador() {

        autenticar(ID_MENOR, "ADMINISTRADOR");

        assertThrows(
                AccessDeniedException.class,
                () -> usuarioService.cambiarEstadoUsuario(
                        ID_MENOR,
                        false,
                        ID_MAYOR
                )
        );

        verifyNoInteractions(usuarioRepository);

        verifyNoInteractions(cambiosSeguridad);
    }

    // =========================================================
    // ORDEN DE ADQUISICIÓN DE BLOQUEOS
    // =========================================================

    // Prueba 9:
    // Bloquea primero al objetivo cuando su ID es menor.
    @Test
    void debeBloquearPrimeroAlUsuarioConIdentificadorMenor() {

        prepararAdministrador(ID_MAYOR);

        Usuario objetivo = crearUsuario(
                ID_MENOR,
                "CLIENTE",
                true,
                true
        );

        simularBloqueo(objetivo);

        usuarioService.cambiarEstadoUsuario(
                ID_MENOR,
                false,
                ID_MAYOR
        );

        // Comprueba el orden de las consultas al repositorio.
        InOrder orden = inOrder(usuarioRepository);

        orden.verify(usuarioRepository)
                .buscarPorIdConBloqueo(ID_MENOR);

        orden.verify(usuarioRepository)
                .buscarPorIdConBloqueo(ID_MAYOR);

        orden.verify(usuarioRepository)
                .saveAndFlush(objetivo);
    }

    // Prueba 10:
    // Bloquea primero al administrador cuando su ID es menor.
    @Test
    void debeBloquearPrimeroAlAdministradorConIdentificadorMenor() {

        prepararAdministrador(ID_MENOR);

        Usuario objetivo = crearUsuario(
                ID_MAYOR,
                "CLIENTE",
                true,
                true
        );

        simularBloqueo(objetivo);

        usuarioService.cambiarEstadoUsuario(
                ID_MAYOR,
                false,
                ID_MENOR
        );

        InOrder orden = inOrder(usuarioRepository);

        orden.verify(usuarioRepository)
                .buscarPorIdConBloqueo(ID_MENOR);

        orden.verify(usuarioRepository)
                .buscarPorIdConBloqueo(ID_MAYOR);

        orden.verify(usuarioRepository)
                .saveAndFlush(objetivo);
    }

    // Prueba 11:
    // Comprueba el orden de bloqueo al asignar roles
    // cuando el administrador tiene el identificador mayor.
    @Test
    void debeRespetarOrdenDeBloqueoAlAsignarRol() {

        prepararAdministrador(ID_MAYOR);

        Usuario objetivo = crearUsuario(
                ID_MENOR,
                "CLIENTE",
                true,
                true
        );

        simularBloqueo(objetivo);

        when(rolService.buscarPorId(ROL_VENDEDOR))
                .thenReturn(crearRol("VENDEDOR"));

        usuarioService.asignarRol(
                ID_MENOR,
                ROL_VENDEDOR,
                ID_MAYOR
        );

        InOrder orden = inOrder(
                usuarioRepository,
                rolService
        );

        orden.verify(usuarioRepository)
                .buscarPorIdConBloqueo(ID_MENOR);

        orden.verify(usuarioRepository)
                .buscarPorIdConBloqueo(ID_MAYOR);

        orden.verify(rolService)
                .buscarPorId(ROL_VENDEDOR);

        orden.verify(usuarioRepository)
                .saveAndFlush(objetivo);
    }

    // Prueba 12:
    // Comprueba el orden de bloqueo al asignar roles
    // cuando el administrador tiene el identificador menor.
    @Test
    void debeRespetarOrdenAlAsignarRolDesdeIdentificadorMenor() {

        prepararAdministrador(ID_MENOR);

        Usuario objetivo = crearUsuario(
                ID_MAYOR,
                "CLIENTE",
                true,
                true
        );

        simularBloqueo(objetivo);

        when(rolService.buscarPorId(ROL_VENDEDOR))
                .thenReturn(crearRol("VENDEDOR"));

        usuarioService.asignarRol(
                ID_MAYOR,
                ROL_VENDEDOR,
                ID_MENOR
        );

        InOrder orden = inOrder(
                usuarioRepository,
                rolService
        );

        orden.verify(usuarioRepository)
                .buscarPorIdConBloqueo(ID_MENOR);

        orden.verify(usuarioRepository)
                .buscarPorIdConBloqueo(ID_MAYOR);

        orden.verify(rolService)
                .buscarPorId(ROL_VENDEDOR);

        orden.verify(usuarioRepository)
                .saveAndFlush(objetivo);
    }

    // Prueba 13:
    // Simula que el administrador perdió sus permisos
    // antes de adquirir el bloqueo de su cuenta.
    @Test
    void debeRevalidarPermisosDespuesDeBloquearAlObjetivo() {

        Usuario administrador =
                prepararAdministrador(ID_MAYOR);

        Usuario objetivo = crearUsuario(
                ID_MENOR,
                "CLIENTE",
                true,
                true
        );

        // Simula un cambio previo en el estado del administrador.
        when(usuarioRepository.buscarPorIdConBloqueo(ID_MENOR))
                .thenAnswer(invocacion -> {

                    administrador.setEstaActivo(false);

                    return Optional.of(objetivo);
                });

        assertThrows(
                AccessDeniedException.class,
                () -> usuarioService.cambiarEstadoUsuario(
                        ID_MENOR,
                        false,
                        ID_MAYOR
                )
        );

        assertTrue(objetivo.getEstaActivo());

        verificarSinModificaciones();

        InOrder orden = inOrder(usuarioRepository);

        orden.verify(usuarioRepository)
                .buscarPorIdConBloqueo(ID_MENOR);

        orden.verify(usuarioRepository)
                .buscarPorIdConBloqueo(ID_MAYOR);
    }

    // =========================================================
    // OPERACIONES SIN CAMBIOS
    // =========================================================

    // Prueba 14:
    // Evita escrituras cuando el usuario ya tiene el rol solicitado.
    @Test
    void debeEvitarEscriturasAlAsignarElMismoRol() {

        prepararAdministrador(ID_MENOR);

        Usuario objetivo = crearUsuario(
                ID_MAYOR,
                "CLIENTE",
                true,
                true
        );

        simularBloqueo(objetivo);

        when(rolService.buscarPorId(ROL_CLIENTE))
                .thenReturn(crearRol("CLIENTE"));

        UsuarioRespuestaDTO resultado =
                usuarioService.asignarRol(
                        ID_MAYOR,
                        ROL_CLIENTE,
                        ID_MENOR
                );

        assertEquals("CLIENTE", resultado.rol());

        verificarSinModificaciones();
    }

    // Prueba 15:
    // Evita escrituras cuando una cuenta ya está activa.
    @Test
    void debeEvitarEscriturasAlMantenerCuentaActiva() {

        prepararAdministrador(ID_MENOR);

        Usuario objetivo = crearUsuario(
                ID_MAYOR,
                "CLIENTE",
                true,
                true
        );

        simularBloqueo(objetivo);

        UsuarioRespuestaDTO resultado =
                usuarioService.cambiarEstadoUsuario(
                        ID_MAYOR,
                        true,
                        ID_MENOR
                );

        assertTrue(resultado.estaActivo());

        verificarSinModificaciones();
    }

    // Prueba 16:
    // Evita repetir la invalidación de sesiones y tokens
    // cuando una cuenta ya está desactivada.
    @Test
    void debeEvitarEscriturasAlMantenerCuentaDesactivada() {

        prepararAdministrador(ID_MENOR);

        Usuario objetivo = crearUsuario(
                ID_MAYOR,
                "CLIENTE",
                false,
                true
        );

        simularBloqueo(objetivo);

        UsuarioRespuestaDTO resultado =
                usuarioService.cambiarEstadoUsuario(
                        ID_MAYOR,
                        false,
                        ID_MENOR
                );

        assertFalse(resultado.estaActivo());

        verificarSinModificaciones();
    }

    // =========================================================
    // INVALIDACIÓN DE SESIONES Y TOKENS
    // =========================================================

    // Prueba 17:
    // Invalida las sesiones y tokens ante un cambio efectivo de rol.
    @Test
    void debeInvalidarSeguridadAlCambiarRol() {

        Usuario administrador =
                prepararAdministrador(ID_MENOR);

        Usuario objetivo = crearUsuario(
                ID_MAYOR,
                "CLIENTE",
                true,
                true
        );

        simularBloqueo(objetivo);

        Rol vendedor = crearRol("VENDEDOR");

        when(rolService.buscarPorId(ROL_VENDEDOR))
                .thenReturn(vendedor);

        UsuarioRespuestaDTO resultado =
                usuarioService.asignarRol(
                        ID_MAYOR,
                        ROL_VENDEDOR,
                        ID_MENOR
                );

        assertEquals("VENDEDOR", resultado.rol());

        assertSame(
                administrador,
                objetivo.getUsuarioQueAsignaRol()
        );

        verify(cambiosSeguridad, times(1))
                .invalidarTodo(ID_MAYOR);

        verify(usuarioRepository)
                .saveAndFlush(objetivo);

        verify(entityManager)
                .refresh(objetivo);
    }

    // Prueba 18:
    // Invalida las sesiones y tokens al desactivar una cuenta.
    @Test
    void debeInvalidarSeguridadAlDesactivarCuenta() {

        prepararAdministrador(ID_MENOR);

        Usuario objetivo = crearUsuario(
                ID_MAYOR,
                "CLIENTE",
                true,
                true
        );

        simularBloqueo(objetivo);

        UsuarioRespuestaDTO resultado =
                usuarioService.cambiarEstadoUsuario(
                        ID_MAYOR,
                        false,
                        ID_MENOR
                );

        assertFalse(resultado.estaActivo());

        verify(cambiosSeguridad, times(1))
                .invalidarTodo(ID_MAYOR);

        verify(usuarioRepository)
                .saveAndFlush(objetivo);

        // La desactivación no elimina físicamente al usuario.
        verify(usuarioRepository, never())
                .delete(objetivo);

        verify(usuarioRepository, never())
                .deleteById(ID_MAYOR);
    }

    // Prueba 19:
    // Permite reactivar una cuenta sin repetir
    // la invalidación de sesiones y tokens.
    @Test
    void debeReactivarCuentaSinInvalidacionInnecesaria() {

        prepararAdministrador(ID_MENOR);

        Usuario objetivo = crearUsuario(
                ID_MAYOR,
                "CLIENTE",
                false,
                true
        );

        simularBloqueo(objetivo);

        UsuarioRespuestaDTO resultado =
                usuarioService.cambiarEstadoUsuario(
                        ID_MAYOR,
                        true,
                        ID_MENOR
                );

        assertTrue(resultado.estaActivo());

        verify(usuarioRepository)
                .saveAndFlush(objetivo);

        verifyNoInteractions(cambiosSeguridad);
    }

    // =========================================================
    // VALIDACIÓN DE IDENTIFICADORES Y DATOS
    // =========================================================

    // Prueba 20:
    // Rechaza identificadores de usuario inválidos.
    @Test
    void debeRechazarIdentificadoresDeUsuarioInvalidos() {

        autenticar(ID_MENOR, "ADMINISTRADOR");

        Long[] identificadores = {
                null,
                0L,
                -1L
        };

        for (Long identificador : identificadores) {

            assertThrows(
                    IllegalArgumentException.class,
                    () -> usuarioService.asignarRol(
                            identificador,
                            ROL_CLIENTE,
                            ID_MENOR
                    )
            );

            assertThrows(
                    IllegalArgumentException.class,
                    () -> usuarioService.cambiarEstadoUsuario(
                            identificador,
                            false,
                            ID_MENOR
                    )
            );
        }

        verifyNoInteractions(usuarioRepository);

        verifyNoInteractions(rolService);

        verifyNoInteractions(cambiosSeguridad);
    }

    // Prueba 21:
    // Rechaza identificadores de rol inválidos.
    @Test
    void debeRechazarIdentificadoresDeRolInvalidos() {

        autenticar(ID_MENOR, "ADMINISTRADOR");

        Long[] identificadores = {
                null,
                0L,
                -1L
        };

        for (Long identificador : identificadores) {

            assertThrows(
                    IllegalArgumentException.class,
                    () -> usuarioService.asignarRol(
                            ID_MAYOR,
                            identificador,
                            ID_MENOR
                    )
            );
        }

        verifyNoInteractions(usuarioRepository);

        verifyNoInteractions(rolService);

        verifyNoInteractions(cambiosSeguridad);
    }

    // Prueba 22:
    // Rechaza una solicitud que no indica el estado de la cuenta.
    @Test
    void debeRechazarEstadoNulo() {

        autenticar(ID_MENOR, "ADMINISTRADOR");

        assertThrows(
                IllegalArgumentException.class,
                () -> usuarioService.cambiarEstadoUsuario(
                        ID_MAYOR,
                        null,
                        ID_MENOR
                )
        );

        verifyNoInteractions(usuarioRepository);

        verifyNoInteractions(cambiosSeguridad);
    }

    // =========================================================
    // USUARIOS INEXISTENTES
    // =========================================================

    // Prueba 23:
    // Rechaza la asignación de roles a un usuario inexistente.
    @Test
    void debeRechazarAsignacionDeRolAUsuarioInexistente() {

        prepararAdministrador(ID_MENOR);

        when(usuarioRepository.buscarPorIdConBloqueo(ID_MAYOR))
                .thenReturn(Optional.empty());

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> usuarioService.asignarRol(
                        ID_MAYOR,
                        ROL_CLIENTE,
                        ID_MENOR
                )
        );

        verificarSinModificaciones();

        verifyNoInteractions(rolService);
    }

    // Prueba 24:
    // Rechaza el cambio de estado de un usuario inexistente.
    @Test
    void debeRechazarCambioDeEstadoDeUsuarioInexistente() {

        prepararAdministrador(ID_MAYOR);

        when(usuarioRepository.buscarPorIdConBloqueo(ID_MENOR))
                .thenReturn(Optional.empty());

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> usuarioService.cambiarEstadoUsuario(
                        ID_MENOR,
                        false,
                        ID_MAYOR
                )
        );

        verificarSinModificaciones();
    }

    // Prueba 25:
    // No revela la inexistencia del usuario objetivo
    // cuando el responsable carece de permisos administrativos.
    @Test
    void debePriorizarValidacionDePermisosSobreUsuarioInexistente() {

        Usuario responsable = crearUsuario(
                ID_MAYOR,
                "CLIENTE",
                true,
                true
        );

        // Simula una sesión administrativa desactualizada.
        autenticar(ID_MAYOR, "ADMINISTRADOR");

        simularBloqueo(responsable);

        when(usuarioRepository.buscarPorIdConBloqueo(ID_MENOR))
                .thenReturn(Optional.empty());

        assertThrows(
                AccessDeniedException.class,
                () -> usuarioService.cambiarEstadoUsuario(
                        ID_MENOR,
                        false,
                        ID_MAYOR
                )
        );

        verificarSinModificaciones();
    }
}