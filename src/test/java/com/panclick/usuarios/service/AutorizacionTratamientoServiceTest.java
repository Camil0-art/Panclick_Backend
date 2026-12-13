package com.panclick.usuarios.service;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.panclick.security.UsuarioAutenticado;
import com.panclick.usuarios.dto.PaginaConsulta;
import com.panclick.usuarios.model.AutorizacionTratamiento;
import com.panclick.usuarios.model.MedioAutorizacion;
import com.panclick.usuarios.model.PoliticaPrivacidad;
import com.panclick.usuarios.model.Usuario;
import com.panclick.usuarios.model.Rol;
import com.panclick.usuarios.repository.AutorizacionTratamientoRepository;
import com.panclick.usuarios.repository.UsuarioRepository;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AutorizacionTratamientoServiceTest {

    // DEPENDENCIAS

    private AutorizacionTratamientoRepository autorizacionRepository;
    private UsuarioRepository usuarioRepository;
    private PoliticaPrivacidadService politicaService;
    private AutorizacionTratamientoService autorizacionService;

    // IDENTIFICADORES

    private static final Long ID_CLIENTE = 1L;
    private static final Long ID_OTRO_CLIENTE = 2L;
    private static final Long ID_ADMINISTRADOR = 3L;
    private static final Long ID_VENDEDOR = 4L;
    private static final Long ID_POLITICA = 1L;
    private static final Long ID_AUTORIZACION = 10L;

    // CONFIGURACIÓN TEMPORAL

    private static final Clock RELOJ = Clock.fixed(
            Instant.parse("2026-12-10T15:30:45.987Z"),
            ZoneId.of("America/Bogota")
    );

    private static final LocalDateTime FECHA_REVOCACION =
            LocalDateTime.of(2026, 12, 10, 10, 30, 45);

    private static final LocalDateTime FECHA_AUTORIZACION =
            LocalDateTime.of(2026, 1, 1, 8, 0);

    // PREPARACIÓN

    @BeforeEach
    void preparar() {

        SecurityContextHolder.clearContext();

        autorizacionRepository =
                mock(AutorizacionTratamientoRepository.class);

        usuarioRepository =
                mock(UsuarioRepository.class);

        politicaService =
                mock(PoliticaPrivacidadService.class);

        autorizacionService =
                new AutorizacionTratamientoService(
                        autorizacionRepository,
                        usuarioRepository,
                        politicaService,
                        RELOJ
                );
    }

    // LIMPIEZA

    @AfterEach
    void limpiar() {

        SecurityContextHolder.clearContext();
    }

    // USUARIOS FICTICIOS

    private Usuario crearUsuario(
            Long id,
            String nombreRol,
            boolean activo) {

        Rol rol = new Rol();
        rol.setNombre(nombreRol);

        Usuario usuario = new Usuario();

        usuario.setIdUsuario(id);
        usuario.setNombre("Usuario");
        usuario.setApellido("Prueba");
        usuario.setCorreo("usuario" + id + "@example.com");
        usuario.setTelefono("3000000000");
        usuario.setRol(rol);
        usuario.setEstaActivo(activo);
        usuario.setCorreoVerificado(true);
        usuario.setDeclaraMayoriaDeEdad(true);

        return usuario;
    }

    // AUTENTICACIÓN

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

    // CONSULTAS SIMULADAS

    private void simularUsuario(Usuario usuario) {

        when(usuarioRepository.findById(
                usuario.getIdUsuario()))
                .thenReturn(Optional.of(usuario));
    }

    private void simularUsuarioConBloqueo(Usuario usuario) {

        when(usuarioRepository.buscarPorIdConBloqueo(
                usuario.getIdUsuario()))
                .thenReturn(Optional.of(usuario));
    }

    // POLÍTICA FICTICIA

    private PoliticaPrivacidad crearPolitica() {

        PoliticaPrivacidad politica =
                new PoliticaPrivacidad();

        politica.setIdPolitica(ID_POLITICA);
        politica.setVersion("1.0");

        return politica;
    }

    // AUTORIZACIÓN FICTICIA

    private AutorizacionTratamiento crearAutorizacion(
            Usuario titular) {

        AutorizacionTratamiento autorizacion =
                new AutorizacionTratamiento();

        autorizacion.setIdAutorizacion(ID_AUTORIZACION);
        autorizacion.setUsuario(titular);
        autorizacion.setPolitica(crearPolitica());

        autorizacion.setMedioAutorizacion(
                MedioAutorizacion.REGISTRO_WEB
        );

        return autorizacion;
    }

    // POLÍTICA VIGENTE

    private void simularPoliticaVigente() {

        PoliticaPrivacidad politica = crearPolitica();

        when(politicaService.bloquearParaConsentimiento(
                ID_POLITICA))
                .thenReturn(politica);

        when(politicaService.instanteConsentimiento(
                ID_POLITICA))
                .thenReturn(FECHA_AUTORIZACION);

        when(politicaService.obtenerPoliticaVigente())
                .thenReturn(politica);
    }

    // PREPARACIÓN DE REVOCACIÓN

    private Usuario prepararRevocacionPropia() {

        Usuario cliente = crearUsuario(
                ID_CLIENTE,
                "CLIENTE",
                true
        );

        autenticar(ID_CLIENTE, "CLIENTE");

        simularUsuario(cliente);
        simularUsuarioConBloqueo(cliente);

        when(autorizacionRepository.findById(
                ID_AUTORIZACION))
                .thenReturn(Optional.of(
                        crearAutorizacion(cliente)
                ));

        return cliente;
    }

    // PRUEBA 1: REGISTRO INICIAL

    @Test
    void debeRegistrarAutorizacionInicial() {

        Usuario cliente = crearUsuario(
                ID_CLIENTE,
                "CLIENTE",
                true
        );

        simularUsuarioConBloqueo(cliente);
        simularPoliticaVigente();

        autorizacionService.registrarAutorizacionInicial(
                ID_CLIENTE,
                ID_POLITICA,
                true
        );

        ArgumentCaptor<AutorizacionTratamiento> captor =
                ArgumentCaptor.forClass(
                        AutorizacionTratamiento.class
                );

        verify(autorizacionRepository)
                .save(captor.capture());

        AutorizacionTratamiento resultado =
                captor.getValue();

        assertSame(cliente, resultado.getUsuario());

        assertEquals(
                FECHA_AUTORIZACION,
                resultado.getFechaAutorizacion()
        );

        assertEquals(
                ID_POLITICA,
                resultado.getPolitica().getIdPolitica()
        );

        assertEquals(
                MedioAutorizacion.REGISTRO_WEB,
                resultado.getMedioAutorizacion()
        );

        assertTrue(
                resultado.getTextoAutorizacion()
                        .contains("versión 1.0")
        );
    }

    // PRUEBA 2: CONSENTIMIENTO NO ACEPTADO

    @Test
    void debeRechazarConsentimientoNoAceptado() {

        assertThrows(
                IllegalArgumentException.class,
                () -> autorizacionService
                        .registrarAutorizacionInicial(
                                ID_CLIENTE,
                                ID_POLITICA,
                                false
                        )
        );

        verifyNoInteractions(
                autorizacionRepository,
                usuarioRepository,
                politicaService
        );
    }

    // PRUEBA 3: USUARIO INEXISTENTE

    @Test
    void debeRechazarUsuarioInexistente() {

        when(usuarioRepository.buscarPorIdConBloqueo(
                ID_CLIENTE))
                .thenReturn(Optional.empty());

        assertThrows(
                IllegalArgumentException.class,
                () -> autorizacionService
                        .registrarAutorizacionInicial(
                                ID_CLIENTE,
                                ID_POLITICA,
                                true
                        )
        );

        verifyNoInteractions(autorizacionRepository);
    }

    // PRUEBA 4: CUENTA DESACTIVADA

    @Test
    void debeRechazarCuentaDesactivada() {

        Usuario cliente = crearUsuario(
                ID_CLIENTE,
                "CLIENTE",
                false
        );

        simularUsuarioConBloqueo(cliente);

        assertThrows(
                AccessDeniedException.class,
                () -> autorizacionService
                        .registrarAutorizacionInicial(
                                ID_CLIENTE,
                                ID_POLITICA,
                                true
                        )
        );

        verifyNoInteractions(autorizacionRepository);
    }

    // PRUEBA 5: POLÍTICA NO VIGENTE

    @Test
    void debeRechazarPoliticaNoVigente() {

        Usuario cliente = crearUsuario(
                ID_CLIENTE,
                "CLIENTE",
                true
        );

        simularUsuarioConBloqueo(cliente);

        when(politicaService.bloquearParaConsentimiento(
                ID_POLITICA))
                .thenThrow(new IllegalArgumentException(
                        "La política no está vigente"
                ));

        assertThrows(
                IllegalArgumentException.class,
                () -> autorizacionService
                        .registrarAutorizacionInicial(
                                ID_CLIENTE,
                                ID_POLITICA,
                                true
                        )
        );

        verifyNoInteractions(autorizacionRepository);
    }

    // PRUEBA 6: AUTORIZACIÓN DUPLICADA

    @Test
    void debeRechazarAutorizacionDuplicada() {

        Usuario cliente = crearUsuario(
                ID_CLIENTE,
                "CLIENTE",
                true
        );

        simularUsuarioConBloqueo(cliente);
        simularPoliticaVigente();

        when(autorizacionRepository
                .tieneConsentimientoEfectivo(eq(ID_CLIENTE), any(PoliticaPrivacidad.class)))
                .thenReturn(true);

        assertThrows(
                IllegalStateException.class,
                () -> autorizacionService
                        .registrarAutorizacionInicial(
                                ID_CLIENTE,
                                ID_POLITICA,
                                true
                        )
        );

        verify(autorizacionRepository, never())
                .save(any(AutorizacionTratamiento.class));
    }

    // PRUEBA 7: ACTUALIZACIÓN PROPIA

    @Test
    void debeActualizarAutorizacionPropia() {

        Usuario cliente = crearUsuario(
                ID_CLIENTE,
                "CLIENTE",
                true
        );

        autenticar(ID_CLIENTE, "CLIENTE");

        simularUsuarioConBloqueo(cliente);
        simularPoliticaVigente();

        autorizacionService.actualizarAutorizacion(
                ID_CLIENTE,
                ID_POLITICA,
                true
        );

        ArgumentCaptor<AutorizacionTratamiento> captor =
                ArgumentCaptor.forClass(
                        AutorizacionTratamiento.class
                );

        verify(autorizacionRepository)
                .save(captor.capture());

        assertSame(
                cliente,
                captor.getValue().getUsuario()
        );

        assertEquals(
                MedioAutorizacion.ACTUALIZACION_WEB,
                captor.getValue().getMedioAutorizacion()
        );
    }

    // PRUEBA 8: ACTUALIZACIÓN SIN AUTENTICACIÓN

    @Test
    void debeRechazarActualizacionSinAutenticacion() {

        assertThrows(
                AccessDeniedException.class,
                () -> autorizacionService
                        .actualizarAutorizacion(
                                ID_CLIENTE,
                                ID_POLITICA,
                                true
                        )
        );

        verifyNoInteractions(autorizacionRepository);
    }

    // PRUEBA 9: ACTUALIZACIÓN AJENA

    @Test
    void debeRechazarActualizacionDeOtroUsuario() {

        autenticar(ID_CLIENTE, "CLIENTE");

        assertThrows(
                AccessDeniedException.class,
                () -> autorizacionService
                        .actualizarAutorizacion(
                                ID_OTRO_CLIENTE,
                                ID_POLITICA,
                                true
                        )
        );

        verifyNoInteractions(
                autorizacionRepository,
                usuarioRepository
        );
    }

    // PRUEBA 10: CONSENTIMIENTO AJENO POR ADMINISTRADOR

    @Test
    void debeRechazarConsentimientoAjenoPorAdministrador() {

        autenticar(
                ID_ADMINISTRADOR,
                "ADMINISTRADOR"
        );

        assertThrows(
                AccessDeniedException.class,
                () -> autorizacionService
                        .actualizarAutorizacion(
                                ID_CLIENTE,
                                ID_POLITICA,
                                true
                        )
        );

        verifyNoInteractions(autorizacionRepository);
    }

    // PRUEBA 11: AUTORIZACIÓN VIGENTE

    @Test
    void debeConfirmarAutorizacionVigente() {

        Usuario cliente = crearUsuario(
                ID_CLIENTE,
                "CLIENTE",
                true
        );

        autenticar(ID_CLIENTE, "CLIENTE");

        simularUsuario(cliente);
        simularPoliticaVigente();

        when(autorizacionRepository
                .tieneConsentimientoEfectivo(eq(ID_CLIENTE), any(PoliticaPrivacidad.class)))
                .thenReturn(true);

        assertTrue(
                autorizacionService
                        .tieneAutorizacionVigente(ID_CLIENTE)
        );
    }

    // PRUEBA 12: AUSENCIA DE AUTORIZACIÓN

    @Test
    void debeConfirmarAusenciaDeAutorizacionVigente() {

        Usuario cliente = crearUsuario(
                ID_CLIENTE,
                "CLIENTE",
                true
        );

        autenticar(ID_CLIENTE, "CLIENTE");

        simularUsuario(cliente);
        simularPoliticaVigente();

        when(autorizacionRepository
                .tieneConsentimientoEfectivo(eq(ID_CLIENTE), any(PoliticaPrivacidad.class)))
                .thenReturn(false);

        assertFalse(
                autorizacionService
                        .tieneAutorizacionVigente(ID_CLIENTE)
        );
    }

    // Aísla la selección de grupo y comprueba que una decisión revocada no busque evidencias anteriores.
    @Test
    void decisionEfectivaUsaRaizYRespetaLegadoYRevocacion() {
        var repositorio = mock(AutorizacionTratamientoRepository.class, CALLS_REAL_METHODS);
        var base = crearPolitica();
        base.setEstadoActual(com.panclick.usuarios.model.EstadoPoliticaPrivacidad.PUBLICADA);
        var editorial = new PoliticaPrivacidad();
        editorial.setIdPolitica(ID_POLITICA + 1);
        editorial.clasificarConsentimiento(base);
        var activa = new AutorizacionTratamiento();
        var revocada = new AutorizacionTratamiento();
        revocada.setFechaRevocacion(FECHA_REVOCACION);
        var limite = org.springframework.data.domain.PageRequest.of(0, 1);
        doReturn(List.of(revocada), List.of(activa)).when(repositorio)
                .buscarDecisiones(ID_CLIENTE, ID_POLITICA, true, limite);
        doReturn(List.of(activa)).when(repositorio)
                .buscarDecisiones(ID_CLIENTE, ID_POLITICA, false, limite);

        assertFalse(repositorio.tieneConsentimientoEfectivo(ID_CLIENTE, editorial));
        assertTrue(repositorio.tieneConsentimientoEfectivo(ID_CLIENTE, editorial));
        assertTrue(repositorio.tieneConsentimientoEfectivo(ID_CLIENTE, base));
    }

    // PRUEBA 13: HISTORIAL PROPIO

    @Test
    void debeConsultarHistorialPropio() {

        Usuario cliente = crearUsuario(
                ID_CLIENTE,
                "CLIENTE",
                true
        );

        autenticar(ID_CLIENTE, "CLIENTE");

        simularUsuario(cliente);

        AutorizacionTratamiento autorizacion =
                crearAutorizacion(cliente);

        when(autorizacionRepository
                .findByUsuario_IdUsuarioOrderByFechaAutorizacionDesc(
                        ID_CLIENTE
                ))
                .thenReturn(List.of(autorizacion));

        assertEquals(
                List.of(autorizacion),
                autorizacionService
                        .consultarHistorial(ID_CLIENTE)
        );
    }

    // PRUEBA 14: HISTORIAL AJENO

    @Test
    void debeRechazarHistorialAjeno() {

        Usuario cliente = crearUsuario(
                ID_CLIENTE,
                "CLIENTE",
                true
        );

        autenticar(ID_CLIENTE, "CLIENTE");

        simularUsuario(cliente);

        assertThrows(
                AccessDeniedException.class,
                () -> autorizacionService
                        .consultarHistorial(ID_OTRO_CLIENTE)
        );

        verifyNoInteractions(autorizacionRepository);
    }

    // PRUEBA 15: HISTORIAL AJENO POR VENDEDOR

    @Test
    void debeRechazarHistorialAjenoPorVendedor() {

        Usuario vendedor = crearUsuario(
                ID_VENDEDOR,
                "VENDEDOR",
                true
        );

        autenticar(ID_VENDEDOR, "VENDEDOR");

        simularUsuario(vendedor);

        assertThrows(
                AccessDeniedException.class,
                () -> autorizacionService
                        .consultarHistorial(ID_CLIENTE)
        );

        verifyNoInteractions(autorizacionRepository);
    }

    // PRUEBA 16: CONSULTA ADMINISTRATIVA

    @Test
    void debePermitirConsultaPorAdministrador() {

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

        autenticar(
                ID_ADMINISTRADOR,
                "ADMINISTRADOR"
        );

        simularUsuario(administrador);

        AutorizacionTratamiento autorizacion =
                crearAutorizacion(cliente);

        when(autorizacionRepository
                .findByUsuario_IdUsuarioOrderByFechaAutorizacionDesc(
                        ID_CLIENTE
                ))
                .thenReturn(List.of(autorizacion));

        assertEquals(
                List.of(autorizacion),
                autorizacionService
                        .consultarHistorial(ID_CLIENTE)
        );
    }

    // PRUEBA 17: ROL ADMINISTRATIVO MODIFICADO

    @Test
    void debeRechazarAdministradorConRolModificado() {

        Usuario usuario = crearUsuario(
                ID_ADMINISTRADOR,
                "CLIENTE",
                true
        );

        autenticar(
                ID_ADMINISTRADOR,
                "ADMINISTRADOR"
        );

        simularUsuario(usuario);

        assertThrows(
                AccessDeniedException.class,
                () -> autorizacionService
                        .consultarHistorial(ID_CLIENTE)
        );

        verifyNoInteractions(autorizacionRepository);
    }

    // PRUEBA 18: CONSULTA DE CUENTA DESACTIVADA

    @Test
    void debeRechazarConsultaDeCuentaDesactivada() {

        Usuario cliente = crearUsuario(
                ID_CLIENTE,
                "CLIENTE",
                false
        );

        autenticar(ID_CLIENTE, "CLIENTE");

        simularUsuario(cliente);

        assertThrows(
                AccessDeniedException.class,
                () -> autorizacionService
                        .consultarHistorial(ID_CLIENTE)
        );

        verifyNoInteractions(autorizacionRepository);
    }

    // PRUEBA 19: AUTORIZACIONES ACTIVAS

    @Test
    void debeConsultarAutorizacionesActivas() {

        Usuario cliente = crearUsuario(
                ID_CLIENTE,
                "CLIENTE",
                true
        );

        autenticar(ID_CLIENTE, "CLIENTE");

        simularUsuario(cliente);

        AutorizacionTratamiento autorizacion =
                crearAutorizacion(cliente);

        when(autorizacionRepository
                .findByUsuario_IdUsuarioAndFechaRevocacionIsNull(
                        ID_CLIENTE
                ))
                .thenReturn(List.of(autorizacion));

        assertEquals(
                List.of(autorizacion),
                autorizacionService
                        .consultarAutorizacionesActivas(
                                ID_CLIENTE
                        )
        );
    }

    // PRUEBA 20: CONSULTA SIN AUTENTICACIÓN

    @Test
    void debeRechazarConsultaSinAutenticacion() {

        assertThrows(
                AccessDeniedException.class,
                () -> autorizacionService
                        .consultarHistorial(ID_CLIENTE)
        );

        verifyNoInteractions(
                autorizacionRepository,
                usuarioRepository
        );
    }

    // PRUEBA 21: REVOCACIÓN PROPIA Y FECHA EXACTA

    @Test
    void debeRevocarAutorizacionPropia() {

        Usuario cliente = prepararRevocacionPropia();

        when(autorizacionRepository.revocarAutorizacion(
                eq(ID_AUTORIZACION),
                any(LocalDateTime.class),
                eq("Retiro mi consentimiento"),
                eq(cliente)
        ))
                .thenReturn(1);

        autorizacionService.revocarAutorizacion(
                ID_AUTORIZACION,
                ID_CLIENTE,
                "  Retiro mi consentimiento  "
        );

        verify(autorizacionRepository)
                .revocarAutorizacion(
                        eq(ID_AUTORIZACION),
                        eq(FECHA_REVOCACION),
                        eq("Retiro mi consentimiento"),
                        eq(cliente)
                );
    }

    // La elección de una evidencia anterior no deja activa la que controla el mismo ámbito.
    @Test
    void revocarEvidenciaAnteriorRevocaLaDecisionActualDelGrupo() {
        Usuario cliente = prepararRevocacionPropia();
        AutorizacionTratamiento vigente = crearAutorizacion(cliente);
        vigente.setIdAutorizacion(ID_AUTORIZACION + 1);
        when(autorizacionRepository.ultimaDecision(ID_CLIENTE, ID_POLITICA, true))
                .thenReturn(Optional.of(vigente));
        when(autorizacionRepository.revocarAutorizacion(anyLong(), eq(FECHA_REVOCACION), eq("Retiro grupal"), eq(cliente)))
                .thenReturn(1);

        autorizacionService.revocarAutorizacion(ID_AUTORIZACION, ID_CLIENTE, "Retiro grupal");

        var orden = inOrder(autorizacionRepository);
        orden.verify(autorizacionRepository).revocarAutorizacion(
                ID_AUTORIZACION, FECHA_REVOCACION, "Retiro grupal", cliente);
        orden.verify(autorizacionRepository).revocarAutorizacion(
                vigente.getIdAutorizacion(), FECHA_REVOCACION, "Retiro grupal", cliente);
    }

    // PRUEBA 22: SUPLANTACIÓN DEL RESPONSABLE

    @Test
    void debeRechazarResponsableSuplantado() {

        autenticar(ID_CLIENTE, "CLIENTE");

        assertThrows(
                AccessDeniedException.class,
                () -> autorizacionService
                        .revocarAutorizacion(
                                ID_AUTORIZACION,
                                ID_OTRO_CLIENTE,
                                "Motivo de prueba"
                        )
        );

        verifyNoInteractions(
                autorizacionRepository,
                usuarioRepository
        );
    }

    // PRUEBA 23: MOTIVOS INVÁLIDOS

    @Test
    void debeRechazarMotivosInvalidos() {

        autenticar(ID_CLIENTE, "CLIENTE");

        String[] motivos = {
                null,
                "",
                "   ",
                "a".repeat(501)
        };

        for (String motivo : motivos) {

            assertThrows(
                    IllegalArgumentException.class,
                    () -> autorizacionService
                            .revocarAutorizacion(
                                    ID_AUTORIZACION,
                                    ID_CLIENTE,
                                    motivo
                            )
            );
        }

        verifyNoInteractions(autorizacionRepository);
    }

    // PRUEBA 24: REVOCACIÓN ADMINISTRATIVA

    @Test
    void debePermitirRevocacionPorAdministrador() {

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

        autenticar(
                ID_ADMINISTRADOR,
                "ADMINISTRADOR"
        );

        simularUsuario(administrador);
        simularUsuarioConBloqueo(administrador);
        simularUsuarioConBloqueo(cliente);

        when(autorizacionRepository.findById(
                ID_AUTORIZACION))
                .thenReturn(Optional.of(
                        crearAutorizacion(cliente)
                ));

        when(autorizacionRepository.revocarAutorizacion(
                eq(ID_AUTORIZACION),
                any(LocalDateTime.class),
                eq("Solicitud del titular"),
                eq(administrador)
        ))
                .thenReturn(1);

        autorizacionService.revocarAutorizacion(
                ID_AUTORIZACION,
                ID_ADMINISTRADOR,
                "Solicitud del titular"
        );

        verify(autorizacionRepository)
                .revocarAutorizacion(
                        eq(ID_AUTORIZACION),
                        eq(FECHA_REVOCACION),
                        eq("Solicitud del titular"),
                        eq(administrador)
                );
    }

    // PRUEBA 25: REVOCACIÓN AJENA E INEXISTENTE

    @Test
    void revocacionAjenaEInexistenteDanLaMismaDenegacion() {

        autenticar(ID_OTRO_CLIENTE, "CLIENTE");

        Usuario cliente = crearUsuario(
                ID_CLIENTE,
                "CLIENTE",
                true
        );

        when(autorizacionRepository.findById(
                ID_AUTORIZACION))
                .thenReturn(Optional.of(
                        crearAutorizacion(cliente)
                ));

        for (Long id : List.of(ID_AUTORIZACION, 9999L)) {

            AccessDeniedException excepcion =
                    assertThrows(
                            AccessDeniedException.class,
                            () -> autorizacionService
                                    .revocarAutorizacion(
                                            id,
                                            ID_OTRO_CLIENTE,
                                            "Solicitud ficticia"
                                    )
                    );

            assertEquals(
                    "Recurso no disponible",
                    excepcion.getMessage()
            );
        }

        verify(autorizacionRepository, never())
                .revocarAutorizacion(
                        anyLong(),
                        any(),
                        anyString(),
                        any()
                );
    }

    // PRUEBA 26: HISTORIAL PAGINADO

    @Test
    void historialPaginadoSeLimitaAlTitularAutorizado() {

        autenticar(ID_CLIENTE, "CLIENTE");

        simularUsuario(
                crearUsuario(
                        ID_CLIENTE,
                        "CLIENTE",
                        true
                )
        );

        assertThrows(
                AccessDeniedException.class,
                () -> autorizacionService.historial(
                        ID_OTRO_CLIENTE,
                        0,
                        100
                )
        );

        autorizacionService.historial(
                ID_CLIENTE,
                1,
                10
        );

        verify(autorizacionRepository)
                .consultarEvidencia(
                        ID_CLIENTE,
                        PaginaConsulta.de(
                                1,
                                10,
                                "idAutorizacion"
                        )
                );
    }

    // PRUEBA 27: REVOCACIÓN NO REALIZADA

    @Test
    void debeRechazarRevocacionNoRealizada() {

        Usuario cliente = prepararRevocacionPropia();

        when(autorizacionRepository.revocarAutorizacion(
                eq(ID_AUTORIZACION),
                any(LocalDateTime.class),
                eq("Retiro mi consentimiento"),
                eq(cliente)
        ))
                .thenReturn(0);

        assertThrows(
                IllegalStateException.class,
                () -> autorizacionService
                        .revocarAutorizacion(
                                ID_AUTORIZACION,
                                ID_CLIENTE,
                                "Retiro mi consentimiento"
                        )
        );
    }
}
