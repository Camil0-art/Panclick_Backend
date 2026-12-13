
// Paquete de las pruebas de seguridad de Panclick.
package com.panclick.security;

import java.time.Clock;

// Herramientas para manejar listas y resultados opcionales.
import java.util.List;
import java.util.Optional;
import java.time.LocalDateTime;

// Componentes de persistencia y validación.
import jakarta.persistence.EntityManager;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

// Anotaciones de JUnit.
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

// Componentes para crear un contexto de Spring.
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

// Permite comprobar si Spring creó un proxy de seguridad.
import org.springframework.aop.support.AopUtils;

// Componentes de Spring Security.
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;

// DTO del módulo de usuarios.
import com.panclick.usuarios.dto.ActualizarPerfilDTO;
import com.panclick.usuarios.dto.CambiarContrasenaDTO;
import com.panclick.usuarios.dto.RegistroUsuarioDTO;

// Entidades necesarias para las pruebas.
import com.panclick.usuarios.model.Usuario;
import com.panclick.usuarios.model.Rol;
import com.panclick.usuarios.model.PoliticaPrivacidad;
import com.panclick.usuarios.model.EstadoPoliticaPrivacidad;

// Repositorios del módulo de usuarios.
import com.panclick.usuarios.repository.UsuarioRepository;
import com.panclick.usuarios.repository.RolRepository;
import com.panclick.usuarios.repository.PoliticaPrivacidadRepository;
import com.panclick.usuarios.repository.AutorizacionTratamientoRepository;
import com.panclick.usuarios.repository.VerificacionCorreoRepository;

// Servicios del módulo de usuarios.
import com.panclick.usuarios.service.UsuarioService;
import com.panclick.usuarios.service.RolService;
import com.panclick.usuarios.service.PoliticaPrivacidadService;
import com.panclick.usuarios.service.AutorizacionTratamientoService;
import com.panclick.usuarios.service.AutenticacionService;
import com.panclick.usuarios.service.VerificacionCorreoService;
import com.panclick.usuarios.service.ContrasenaService;
import com.panclick.usuarios.service.RecuperacionContrasenaService;
import com.panclick.usuarios.service.TokenService;

// Herramientas de JUnit y Mockito.
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// Carga un contexto reducido de Spring para comprobar
// la ejecución real de las anotaciones PreAuthorize.
@SpringJUnitConfig(
    AutorizacionSeguridadTest.ConfiguracionPruebas.class
)
class AutorizacionSeguridadTest {

    // Configuración exclusiva de las pruebas.
    // No modifica la configuración principal de Panclick.
    @TestConfiguration(proxyBeanMethods = false)
    @EnableMethodSecurity
    static class ConfiguracionPruebas {

        // Repositorios simulados para evitar utilizar MySQL.
        @Bean
        UsuarioRepository usuarioRepository() {
            return mock(UsuarioRepository.class);
        }

        @Bean
        RolRepository rolRepository() {
            return mock(RolRepository.class);
        }

        @Bean
        PoliticaPrivacidadRepository politicaRepository() {
            return mock(PoliticaPrivacidadRepository.class);
        }

        @Bean
        AutorizacionTratamientoRepository autorizacionRepository() {
            return mock(AutorizacionTratamientoRepository.class);
        }

        @Bean
        VerificacionCorreoRepository verificacionRepository() {
            return mock(VerificacionCorreoRepository.class);
        }

        // Dependencias auxiliares simuladas.
        @Bean
        ContrasenaService contrasenaService() {

            ContrasenaService servicio =
                    mock(ContrasenaService.class);

            when(servicio.generarHash(anyString()))
                .thenReturn("hash-ficticio");

            return servicio;
        }

        @Bean
        RecuperacionContrasenaService recuperacionService() {
            return mock(RecuperacionContrasenaService.class);
        }

        @Bean
        EntityManager entityManager() {
            return mock(EntityManager.class);
        }

        // Servicio real para generar y proteger tokens.
        @Bean
        TokenService tokenService() {
            return new TokenService();
        }

        // Crea un validador real y libera sus recursos
        // cuando finalice el contexto de pruebas.
        @Bean(destroyMethod = "close")
        ValidatorFactory validatorFactory() {

            return Validation
                .buildDefaultValidatorFactory();
        }

        @Bean
        Validator validator(ValidatorFactory factory) {
            return factory.getValidator();
        }

        // Servicios reales administrados por Spring.
        @Bean
        RolService rolService(RolRepository repositorio) {
            return new RolService(repositorio);
        }

        @Bean
        PoliticaPrivacidadService politicaService(
                PoliticaPrivacidadRepository repositorio, UsuarioRepository usuarios, RolRepository roles) {

            return new PoliticaPrivacidadService(
                repositorio, usuarios, roles, Clock.systemUTC()
            );
        }

        @Bean
        AutorizacionTratamientoService autorizacionService(
                AutorizacionTratamientoRepository autorizaciones,
                UsuarioRepository usuarios,
                PoliticaPrivacidadService politicas) {

           return new AutorizacionTratamientoService(
        autorizaciones,
        usuarios,
        politicas,
        java.time.Clock.system(
                java.time.ZoneId.of("America/Bogota")
        )
);
        }

        @Bean
        VerificacionCorreoService verificacionService(
                VerificacionCorreoRepository verificaciones,
                UsuarioRepository usuarios,
                TokenService tokens,
                ContrasenaService contrasenas) {

            return new VerificacionCorreoService(
                Clock.systemUTC(),
                mock(CambiosSeguridad.class),
                verificaciones,
                usuarios,
                tokens,
                contrasenas
            );
        }

        @Bean
        AutenticacionService autenticacionService(
                UsuarioRepository usuarios,
                ContrasenaService contrasenas,
                RecuperacionContrasenaService recuperaciones,
                Validator validator) {

            return new AutenticacionService(
                mock(CambiosSeguridad.class),
                usuarios,
                contrasenas,
                recuperaciones,
                validator
            );
        }

        @Bean
        UsuarioService usuarioService(
                UsuarioRepository usuarios,
                RolService roles,
                ContrasenaService contrasenas,
                PoliticaPrivacidadService politicas,
                AutorizacionTratamientoService autorizaciones,
                VerificacionCorreoService verificaciones,
                EntityManager entityManager,
                Validator validator) {

            return new UsuarioService(
                mock(CambiosSeguridad.class),
                usuarios,
                roles,
                contrasenas,
                politicas,
                autorizaciones,
                verificaciones,
                entityManager,
                validator
            );
        }
    }

    // Spring inyecta los servicios protegidos mediante proxies.
    @Autowired
    private UsuarioService usuarioService;

    @Autowired
    private RolService rolService;

    @Autowired
    private PoliticaPrivacidadService politicaService;

    @Autowired
    private AutorizacionTratamientoService autorizacionService;

    @Autowired
    private AutenticacionService autenticacionService;

    @Autowired
    private VerificacionCorreoService verificacionService;

    // Repositorios simulados administrados por Spring.
    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private RolRepository rolRepository;

    @Autowired
    private PoliticaPrivacidadRepository politicaRepository;

    @Autowired
    private AutorizacionTratamientoRepository autorizacionRepository;

    @Autowired
    private VerificacionCorreoRepository verificacionRepository;

    @Autowired
    private ContrasenaService contrasenaService;

    @Autowired
    private RecuperacionContrasenaService recuperacionService;

    @Autowired
    private EntityManager entityManager;

    // Identificadores ficticios.
    private static final Long ID_CLIENTE = 1L;
    private static final Long ID_ADMINISTRADOR = 2L;
    private static final Long ID_VENDEDOR = 3L;
    private static final Long ID_OTRO_CLIENTE = 4L;

    // Limpia la autenticación y los repositorios simulados.
    @BeforeEach
    void preparar() {

        SecurityContextHolder.clearContext();

        reset(
            usuarioRepository,
            rolRepository,
            politicaRepository,
            autorizacionRepository,
            verificacionRepository,
            contrasenaService,
            recuperacionService,
            entityManager
        );

        when(contrasenaService.generarHash(anyString()))
            .thenReturn("hash-ficticio");
    }

    // Evita compartir autenticaciones entre pruebas.
    @AfterEach
    void limpiar() {

        SecurityContextHolder.clearContext();
    }

    // Crea un rol ficticio.
    private Rol crearRol(Long id, String nombre) {

        Rol rol = new Rol();

        rol.setIdRol(id);
        rol.setNombre(nombre);

        return rol;
    }

    // Crea un usuario ficticio.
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
        usuario.setNombre("Usuario");
        usuario.setApellido("Prueba");
        usuario.setCorreo("usuario" + id + "@example.com");
        usuario.setTelefono("3000000000");
        usuario.setHashContrasena("hash-ficticio");

        usuario.setRol(
            crearRol(idRol, nombreRol)
        );

        usuario.setEstaActivo(activo);
        usuario.setCorreoVerificado(true);
        usuario.setDeclaraMayoriaDeEdad(true);

        return usuario;
    }

    // Simula una sesión utilizando el principal real de Panclick.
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

    // Crea una política publicada ficticia.
    private PoliticaPrivacidad crearPolitica() {

        PoliticaPrivacidad politica =
                new PoliticaPrivacidad();

        politica.setIdPolitica(1L);
        politica.setVersion("1.0");
        politica.setTitulo("Política de privacidad");
        politica.setContenido("Contenido ficticio");

        politica.setEstadoActual(
            EstadoPoliticaPrivacidad.PUBLICADA
        );

        politica.setFechaPublicacion(
            LocalDateTime.of(2026, 1, 1, 8, 0)
        );

        politica.setFechaInicioVigencia(
            LocalDateTime.of(2026, 1, 1, 8, 0)
        );

        return politica;
    }

    // Prueba 1: Confirmar que Spring protege los servicios.
    @Test
    void debeCrearProxiesDeSeguridad() {

        assertTrue(AopUtils.isAopProxy(usuarioService));
        assertTrue(AopUtils.isAopProxy(rolService));
        assertTrue(AopUtils.isAopProxy(politicaService));
        assertTrue(AopUtils.isAopProxy(autorizacionService));
        assertTrue(AopUtils.isAopProxy(autenticacionService));
        assertTrue(AopUtils.isAopProxy(verificacionService));
    }

    // Prueba 2: Bloquear la consulta de perfil sin autenticación.
    @Test
    void debeBloquearPerfilSinAutenticacion() {

        assertThrows(
            AuthenticationCredentialsNotFoundException.class,
            () -> usuarioService.consultarPerfil(ID_CLIENTE)
        );

        verifyNoInteractions(usuarioRepository);
    }

    // Prueba 3: Permitir consultar el perfil propio.
    @Test
    void debePermitirPerfilPropio() {

        Usuario cliente = crearUsuario(
            ID_CLIENTE, "CLIENTE", true
        );

        autenticar(ID_CLIENTE, "CLIENTE");

        when(usuarioRepository.findById(ID_CLIENTE))
            .thenReturn(Optional.of(cliente));

        assertEquals(
            ID_CLIENTE,
            usuarioService.consultarPerfil(
                ID_CLIENTE
            ).idUsuario()
        );
    }

    // Prueba 4: Bloquear la consulta de un perfil ajeno.
    @Test
    void debeBloquearPerfilAjeno() {

        autenticar(ID_CLIENTE, "CLIENTE");

        assertThrows(
            AccessDeniedException.class,
            () -> usuarioService.consultarPerfil(
                ID_OTRO_CLIENTE
            )
        );

        verifyNoInteractions(usuarioRepository);
    }

    // Prueba 5: Bloquear la modificación de un perfil ajeno.
    @Test
    void debeBloquearActualizacionAjena() {

        autenticar(ID_CLIENTE, "CLIENTE");

        ActualizarPerfilDTO datos =
                new ActualizarPerfilDTO(
                    "Usuario",
                    "Prueba",
                    "3000000000"
                );

        assertThrows(
            AccessDeniedException.class,
            () -> usuarioService.actualizarPerfil(
                ID_OTRO_CLIENTE,
                datos
            )
        );

        verifyNoInteractions(usuarioRepository);
    }

    // Prueba 6: Bloquear el listado administrativo por un cliente.
    @Test
    void debeBloquearListadoPorCliente() {

        autenticar(ID_CLIENTE, "CLIENTE");

        assertThrows(
            AccessDeniedException.class,
            () -> usuarioService.listarUsuarios(ID_CLIENTE)
        );

        // PreAuthorize debe impedir que se ejecute el método.
        verifyNoInteractions(usuarioRepository);
    }

    // Prueba 7: Bloquear el listado administrativo por un vendedor.
    @Test
    void debeBloquearListadoPorVendedor() {

        autenticar(ID_VENDEDOR, "VENDEDOR");

        assertThrows(
            AccessDeniedException.class,
            () -> usuarioService.listarUsuarios(ID_VENDEDOR)
        );

        verifyNoInteractions(usuarioRepository);
    }

    // Prueba 8: Permitir el listado administrativo.
    @Test
    void debePermitirListadoPorAdministrador() {

        Usuario administrador = crearUsuario(
            ID_ADMINISTRADOR,
            "ADMINISTRADOR",
            true
        );

        autenticar(ID_ADMINISTRADOR, "ADMINISTRADOR");

        when(usuarioRepository.findById(ID_ADMINISTRADOR))
            .thenReturn(Optional.of(administrador));

        var pagina = com.panclick.usuarios.dto.PaginaConsulta.de(0, 20, "idUsuario");
        when(usuarioRepository.findAll(pagina))
            .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(administrador)));

        assertEquals(
            1,
            usuarioService.listarUsuarios(
                ID_ADMINISTRADOR
            ).size()
        );

        verify(usuarioRepository).findAll(pagina);
    }

    // Prueba 9: Bloquear la asignación de roles por un cliente.
    @Test
    void debeBloquearAsignacionPorCliente() {

        autenticar(ID_CLIENTE, "CLIENTE");

        assertThrows(
            AccessDeniedException.class,
            () -> usuarioService.asignarRol(
                ID_CLIENTE,
                1L,
                ID_CLIENTE
            )
        );

        verifyNoInteractions(
            usuarioRepository,
            rolRepository
        );
    }

    // Prueba 10: Bloquear la asignación de roles por un vendedor.
    @Test
    void debeBloquearAsignacionPorVendedor() {

        autenticar(ID_VENDEDOR, "VENDEDOR");

        assertThrows(
            AccessDeniedException.class,
            () -> usuarioService.asignarRol(
                ID_CLIENTE,
                1L,
                ID_VENDEDOR
            )
        );

        verifyNoInteractions(
            usuarioRepository,
            rolRepository
        );
    }

    // Prueba 11: Permitir asignar roles como administrador.
    @Test
    void debePermitirAsignacionPorAdministrador() {

        Usuario administrador = crearUsuario(
            ID_ADMINISTRADOR,
            "ADMINISTRADOR",
            true
        );

        Usuario cliente = crearUsuario(
            ID_CLIENTE,
            "CLIENTE",
            true
        );

        Rol vendedor = crearRol(2L, "VENDEDOR");

        autenticar(ID_ADMINISTRADOR, "ADMINISTRADOR");

        when(usuarioRepository.buscarPorIdConBloqueo(
                ID_ADMINISTRADOR))
            .thenReturn(Optional.of(administrador));

        when(usuarioRepository.buscarPorIdConBloqueo(
                ID_CLIENTE))
            .thenReturn(Optional.of(cliente));

        when(rolRepository.findById(2L))
            .thenReturn(Optional.of(vendedor));

        assertEquals(
            "VENDEDOR",
            usuarioService.asignarRol(
                ID_CLIENTE,
                2L,
                ID_ADMINISTRADOR
            ).rol()
        );

        verify(usuarioRepository).saveAndFlush(cliente);
    }

    // Prueba 12: Impedir suplantar a otro administrador.
    @Test
    void debeBloquearSuplantacionAdministrativa() {

        autenticar(ID_ADMINISTRADOR, "ADMINISTRADOR");

        assertThrows(
            AccessDeniedException.class,
            () -> usuarioService.asignarRol(
                ID_CLIENTE,
                2L,
                99L
            )
        );

        verifyNoInteractions(usuarioRepository);
    }

    // Prueba 13: Bloquear la desactivación por un cliente.
    @Test
    void debeBloquearDesactivacionPorCliente() {

        autenticar(ID_CLIENTE, "CLIENTE");

        assertThrows(
            AccessDeniedException.class,
            () -> usuarioService.cambiarEstadoUsuario(
                ID_OTRO_CLIENTE,
                false,
                ID_CLIENTE
            )
        );

        verifyNoInteractions(usuarioRepository);
    }

    // Prueba 14: Bloquear la desactivación por un vendedor.
    @Test
    void debeBloquearDesactivacionPorVendedor() {

        autenticar(ID_VENDEDOR, "VENDEDOR");

        assertThrows(
            AccessDeniedException.class,
            () -> usuarioService.cambiarEstadoUsuario(
                ID_CLIENTE,
                false,
                ID_VENDEDOR
            )
        );

        verifyNoInteractions(usuarioRepository);
    }

    // Prueba 15: Impedir al cliente consultar el listado de roles.
    @Test
    void debeBloquearListadoDeRolesPorCliente() {

        autenticar(ID_CLIENTE, "CLIENTE");

        assertThrows(
            AccessDeniedException.class,
            () -> rolService.listarRoles()
        );

        verifyNoInteractions(rolRepository);
    }

    // Prueba 16: Permitir al administrador listar los roles.
    @Test
    void debePermitirListadoDeRolesPorAdministrador() {

        autenticar(ID_ADMINISTRADOR, "ADMINISTRADOR");

        when(rolRepository.findAll())
            .thenReturn(List.of(
                crearRol(1L, "ADMINISTRADOR"),
                crearRol(2L, "VENDEDOR"),
                crearRol(3L, "CLIENTE")
            ));

        assertEquals(
            3,
            rolService.listarRoles().size()
        );
    }

    // Prueba 17: Permitir consultar la política pública
    // sin iniciar sesión.
    @Test
    void debePermitirConsultaPublicaDePolitica() {

        when(politicaRepository.buscarPoliticasVigentes(
                eq(EstadoPoliticaPrivacidad.PUBLICADA),
                any(LocalDateTime.class)))
            .thenReturn(List.of(crearPolitica()));

        assertNotNull(
            politicaService.consultarPoliticaVigente()
        );
    }

    // Prueba 18: Impedir que un cliente consulte políticas
    // mediante una operación administrativa.
    @Test
    void debeBloquearConsultaAdministrativaDePolitica() {

        autenticar(ID_CLIENTE, "CLIENTE");

        assertThrows(
            AccessDeniedException.class,
            () -> politicaService.consultarPorId(1L)
        );

        verifyNoInteractions(politicaRepository);
    }

    // Prueba 19: Impedir que un vendedor consulte
    // el historial administrativo de políticas.
    @Test
    void debeBloquearHistorialDePoliticasPorVendedor() {

        autenticar(ID_VENDEDOR, "VENDEDOR");

        assertThrows(
            AccessDeniedException.class,
            () -> politicaService.listarPoliticas()
        );

        verifyNoInteractions(politicaRepository);
    }

    // Prueba 20: Impedir consultar autorizaciones ajenas.
    @Test
    void debeBloquearHistorialDeAutorizacionesAjeno() {

        Usuario cliente = crearUsuario(
            ID_CLIENTE, "CLIENTE", true
        );

        autenticar(ID_CLIENTE, "CLIENTE");

        when(usuarioRepository.findById(ID_CLIENTE))
            .thenReturn(Optional.of(cliente));

        assertThrows(
            AccessDeniedException.class,
            () -> autorizacionService.consultarHistorial(
                ID_OTRO_CLIENTE
            )
        );

        verifyNoInteractions(autorizacionRepository);
    }

    // Prueba 21: Impedir suplantar al responsable
    // de una revocación.
    @Test
    void debeBloquearRevocacionConIdentidadAjena() {

        autenticar(ID_CLIENTE, "CLIENTE");

        assertThrows(
            AccessDeniedException.class,
            () -> autorizacionService.revocarAutorizacion(
                1L,
                ID_OTRO_CLIENTE,
                "Motivo de prueba"
            )
        );

        verifyNoInteractions(
            usuarioRepository,
            autorizacionRepository
        );
    }

    // Prueba 22: Impedir cambiar la contraseña de otro usuario.
    @Test
    void debeBloquearCambioDeContrasenaAjena() {

        autenticar(ID_CLIENTE, "CLIENTE");

        CambiarContrasenaDTO datos =
                new CambiarContrasenaDTO(
                    "Anterior2026!",
                    "Nueva2026!",
                    "Nueva2026!"
                );

        assertThrows(
            AccessDeniedException.class,
            () -> autenticacionService.cambiarContrasena(
                ID_OTRO_CLIENTE,
                datos
            )
        );

        verifyNoInteractions(usuarioRepository);
    }

    // Prueba 23: Impedir cambiar el correo de otro usuario.
    @Test
    void debeBloquearCambioDeCorreoAjeno() {

        autenticar(ID_CLIENTE, "CLIENTE");

        assertThrows(
            AccessDeniedException.class,
            () -> verificacionService.solicitarCambioCorreo(
                ID_OTRO_CLIENTE,
                "nuevo@example.com",
                "Contrasena2026!"
            )
        );

        verifyNoInteractions(
            usuarioRepository,
            verificacionRepository
        );
    }

    // Prueba 24: Comprobar que el registro público funcione
    // sin autenticación y con los servicios protegidos por Spring.
    @Test
    void debePermitirRegistroPublico() {

        Rol cliente = crearRol(3L, "CLIENTE");

        when(rolRepository.findByNombre("CLIENTE"))
            .thenReturn(Optional.of(cliente));

        when(politicaRepository.buscarPoliticasVigentes(
                eq(EstadoPoliticaPrivacidad.PUBLICADA),
                any(LocalDateTime.class)))
            .thenReturn(List.of(crearPolitica()));

        // Simula la creación del usuario y su posterior consulta.
        when(politicaRepository.bloquearParaConsentimiento(1L)).thenReturn(Optional.of(crearPolitica()));
        when(usuarioRepository.saveAndFlush(
                any(Usuario.class)))
            .thenAnswer(invocacion -> {

                Usuario usuario = invocacion.getArgument(0);

                usuario.setIdUsuario(ID_CLIENTE);

                when(usuarioRepository.buscarPorIdConBloqueo(
                        ID_CLIENTE))
                    .thenReturn(Optional.of(usuario));

                return usuario;
            });

        RegistroUsuarioDTO datos =
                new RegistroUsuarioDTO(
                    "Usuario",
                    "Prueba",
                    "cliente@example.com",
                    "3000000000",
                    "Contrasena2026!",
                    "Contrasena2026!",
                    true,
                    true,
                    1L
                );

        UsuarioService.ResultadoRegistro resultado =
                usuarioService.registrarUsuario(datos);

        assertEquals(
            "CLIENTE",
            resultado.usuario().rol()
        );

        assertFalse(
            resultado.usuario().correoVerificado()
        );

        assertNotNull(resultado.tokenVerificacion());

        assertEquals(
            43,
            resultado.tokenVerificacion().length()
        );

        // Comprueba que los servicios internos pudieron
        // registrar el consentimiento y la verificación.
        verify(autorizacionRepository).save(any());
        verify(verificacionRepository).save(any());
    }
}
