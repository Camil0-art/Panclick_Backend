
// Paquete de las pruebas del módulo de usuarios.
package com.panclick.usuarios.service;

// Permite manejar fechas, listas y resultados opcionales.
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

// Anotaciones utilizadas para ejecutar las pruebas.
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// Importa el DTO, las entidades y el repositorio.
import com.panclick.usuarios.dto.PoliticaPrivacidadDTO;
import com.panclick.usuarios.dto.BorradorPoliticaDTO;
import com.panclick.usuarios.dto.EditarPoliticaDTO;
import com.panclick.usuarios.model.TipoCambioPolitica;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import com.panclick.usuarios.dto.PublicarPoliticaDTO;
import com.panclick.usuarios.model.PoliticaPrivacidad;
import com.panclick.usuarios.model.EstadoPoliticaPrivacidad;
import com.panclick.usuarios.repository.PoliticaPrivacidadRepository;
import com.panclick.usuarios.repository.UsuarioRepository;
import com.panclick.usuarios.repository.RolRepository;
import com.panclick.usuarios.model.Rol;
import com.panclick.usuarios.model.Usuario;
import com.panclick.security.UsuarioAutenticado;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

// Herramientas para comprobar resultados y simular dependencias.
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// Pruebas unitarias del servicio de políticas de privacidad.
class PoliticaPrivacidadServiceTest {

    // Repositorio simulado de políticas.
    private PoliticaPrivacidadRepository politicaRepository;
    private UsuarioRepository usuarios;
    private RolRepository roles;
    private final java.time.Clock reloj = java.time.Clock.fixed(java.time.Instant.parse("2026-12-10T17:00:00Z"),
            java.time.ZoneOffset.UTC);

    // Servicio que se desea comprobar.
    private PoliticaPrivacidadService politicaService;

    // Prepara las dependencias antes de cada prueba.
    @BeforeEach
    void preparar() {

        politicaRepository =
                mock(PoliticaPrivacidadRepository.class);

        usuarios = mock(UsuarioRepository.class);
        roles = mock(RolRepository.class);
        politicaService = new PoliticaPrivacidadService(politicaRepository, usuarios, roles, reloj);
    }

    @org.junit.jupiter.api.AfterEach
    void limpiarIdentidad() {
        SecurityContextHolder.clearContext();
    }

    // Configura el actor y las filas que protegerían la transacción en InnoDB.
    private Usuario administrador() {
        var principal = new UsuarioAutenticado(7L, "admin@example.invalid", "ADMINISTRADOR");
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities()));
        Rol rol = new Rol();
        rol.setNombre("ADMINISTRADOR");
        Usuario actor = new Usuario();
        actor.setRol(rol);
        actor.setEstaActivo(true);
        actor.setCorreoVerificado(true);
        when(usuarios.findById(7L)).thenReturn(Optional.of(actor));
        when(usuarios.buscarPorIdConBloqueo(7L)).thenReturn(Optional.of(actor));
        when(roles.bloquearPublicaciones()).thenReturn(Optional.of(rol));
        return actor;
    }

    // Crea una política ficticia con los datos necesarios.
    private PoliticaPrivacidad crearPolitica(
            Long id,
            String version,
            EstadoPoliticaPrivacidad estado) {

        PoliticaPrivacidad politica =
                new PoliticaPrivacidad();

        politica.setIdPolitica(id);
        politica.setVersion(version);
        politica.setTitulo("Política de privacidad Panclick");
        politica.setContenido("Contenido ficticio de prueba");
        politica.setEstadoActual(estado);

        // Establece fechas ficticias para las políticas publicadas.
        if (estado == EstadoPoliticaPrivacidad.PUBLICADA) {

            politica.setFechaPublicacion(
                LocalDateTime.of(2026, 1, 1, 8, 0)
            );

            politica.setFechaInicioVigencia(
                LocalDateTime.of(2026, 1, 1, 8, 0)
            );
        }

        return politica;
    }

    // Crea una política publicada para reutilizarla.
    private PoliticaPrivacidad crearPoliticaVigente() {

        return crearPolitica(
            1L,
            "1.0",
            EstadoPoliticaPrivacidad.PUBLICADA
        );
    }

    // Simula la consulta de políticas vigentes del repositorio.
    private void simularPoliticasVigentes(
            List<PoliticaPrivacidad> politicas) {

        when(politicaRepository.buscarPoliticasVigentes(
                eq(EstadoPoliticaPrivacidad.PUBLICADA),
                any(LocalDateTime.class)))
            .thenReturn(politicas);
    }

    // Prueba 1: Buscar una política mediante su ID.
    @Test
    void debeBuscarPoliticaPorId() {

        PoliticaPrivacidad politica = crearPoliticaVigente();

        when(politicaRepository.findById(1L))
            .thenReturn(Optional.of(politica));

        assertSame(
            politica,
            politicaService.buscarPorId(1L)
        );
    }

    // Prueba 2: Rechazar una política inexistente.
    @Test
    void debeRechazarPoliticaInexistente() {

        when(politicaRepository.findById(99L))
            .thenReturn(Optional.empty());

        assertThrows(
            IllegalArgumentException.class,
            () -> politicaService.buscarPorId(99L)
        );
    }

    // Prueba 3: Buscar una política mediante su versión.
    @Test
    void debeBuscarPoliticaPorVersion() {

        PoliticaPrivacidad politica = crearPoliticaVigente();

        when(politicaRepository.findByVersion("1.0"))
            .thenReturn(Optional.of(politica));

        assertSame(
            politica,
            politicaService.buscarPorVersion("1.0")
        );
    }

    // Prueba 4: Rechazar una versión inexistente.
    @Test
    void debeRechazarVersionInexistente() {

        when(politicaRepository.findByVersion("99.0"))
            .thenReturn(Optional.empty());

        assertThrows(
            IllegalArgumentException.class,
            () -> politicaService.buscarPorVersion("99.0")
        );
    }

    // Prueba 5: Comprobar que una versión existe.
    @Test
    void debeConfirmarVersionExistente() {

        when(politicaRepository.existsByVersion("1.0"))
            .thenReturn(true);

        assertTrue(politicaService.existeVersion("1.0"));
    }

    // Prueba 6: Comprobar que una versión no existe.
    @Test
    void debeConfirmarVersionInexistente() {

        when(politicaRepository.existsByVersion("2.0"))
            .thenReturn(false);

        assertFalse(politicaService.existeVersion("2.0"));
    }

    // Prueba 7: Obtener la única política vigente.
    @Test
    void debeObtenerPoliticaVigente() {

        PoliticaPrivacidad politica = crearPoliticaVigente();

        simularPoliticasVigentes(List.of(politica));

        assertSame(
            politica,
            politicaService.obtenerPoliticaVigente()
        );

        // Comprueba que solamente se consulten políticas publicadas.
        verify(politicaRepository).buscarPoliticasVigentes(
            eq(EstadoPoliticaPrivacidad.PUBLICADA),
            any(LocalDateTime.class)
        );
    }

    // Prueba 8: Impedir continuar sin una política vigente.
    @Test
    void debeRechazarAusenciaDePoliticaVigente() {

        simularPoliticasVigentes(List.of());

        assertThrows(
            IllegalStateException.class,
            () -> politicaService.obtenerPoliticaVigente()
        );
    }

    // Prueba 9: Impedir continuar con varias políticas vigentes.
    @Test
    void debeRechazarVariasPoliticasVigentes() {

        PoliticaPrivacidad primera = crearPoliticaVigente();

        PoliticaPrivacidad segunda = crearPolitica(
            2L,
            "2.0",
            EstadoPoliticaPrivacidad.PUBLICADA
        );

        simularPoliticasVigentes(
            List.of(primera, segunda)
        );

        assertThrows(
            IllegalStateException.class,
            () -> politicaService.obtenerPoliticaVigente()
        );
    }

    // Prueba 10: Aceptar el identificador de la política vigente.
    @Test
    void debeValidarPoliticaVigente() {

        PoliticaPrivacidad politica = crearPoliticaVigente();

        simularPoliticasVigentes(List.of(politica));

        assertSame(
            politica,
            politicaService.validarPoliticaVigente(1L)
        );
    }

    // Prueba 11: Rechazar una política diferente de la vigente.
    @Test
    void debeRechazarPoliticaNoVigente() {

        simularPoliticasVigentes(
            List.of(crearPoliticaVigente())
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> politicaService.validarPoliticaVigente(2L)
        );
    }

    // Prueba 12: Consultar la política pública mediante un DTO.
    @Test
    void debeConsultarPoliticaPublica() {

        PoliticaPrivacidad politica = crearPoliticaVigente();

        simularPoliticasVigentes(List.of(politica));

        PoliticaPrivacidadDTO resultado =
                politicaService.consultarPoliticaVigente();

        // Construye el DTO esperado con los datos de la entidad.
        PoliticaPrivacidadDTO esperado =
                new PoliticaPrivacidadDTO(
                    politica.getIdPolitica(),
                    politica.getVersion(),
                    politica.getTitulo(),
                    politica.getContenido(),
                    politica.getEstadoActual().name(),
                    politica.getFechaPublicacion(),
                    politica.getFechaInicioVigencia(),
                    politica.getFechaFinVigencia()
                );

        assertNotNull(resultado);
        assertEquals(esperado, resultado);
    }

    @Test
    void borradorConResponsableSinPublicacion() {
        var actor = administrador();
        when(politicaRepository.saveAndFlush(any())).thenAnswer(i -> {
            PoliticaPrivacidad guardada = i.getArgument(0);
            assertSame(actor, guardada.getUsuarioResponsable());
            return guardada;
        });
        var dto = politicaService.crearBorrador(new BorradorPoliticaDTO(" E06 ", " Título ", "Texto ficticio"));
        assertEquals("BORRADOR", dto.estadoActual());
        assertEquals("E06", dto.version());
        assertNull(dto.fechaPublicacion());
        assertNull(dto.fechaInicioVigencia());
    }

    @Test
    void versionDuplicadaNoModificaLaAnterior() {
        administrador();
        when(politicaRepository.existsByVersion("E06")).thenReturn(true);
        assertThrows(IllegalStateException.class, () -> politicaService.crearBorrador(
                new BorradorPoliticaDTO("E06", "Otro", "Contenido distinto")));
        verify(politicaRepository, never()).saveAndFlush(any());
    }

    @Test
    void publicarExigeAprobacionYFechasCoherentes() {
        administrador();
        var borrador = crearPolitica(8L, "E06", EstadoPoliticaPrivacidad.BORRADOR);
        when(politicaRepository.bloquearParaCambio(8L)).thenReturn(Optional.of(borrador));
        var inicio = LocalDateTime.of(2026, 12, 10, 12, 0);
        for (var datos : List.of(new PublicarPoliticaDTO(false, null, null),
                new PublicarPoliticaDTO(true, inicio.minusSeconds(1), null),
                new PublicarPoliticaDTO(true, inicio, inicio),
                new PublicarPoliticaDTO(true, inicio, inicio.plusNanos(1)))) {
            assertThrows(IllegalArgumentException.class, () -> politicaService.publicar(8L, datos));
            assertEquals(EstadoPoliticaPrivacidad.BORRADOR, borrador.getEstadoActual());
        }
    }

    @Test
    void intervalosSolapadosBajoBloqueo() {
        administrador();
        var borrador = crearPolitica(8L, "E06", EstadoPoliticaPrivacidad.BORRADOR);
        when(politicaRepository.bloquearParaCambio(8L)).thenReturn(Optional.of(borrador));
        when(politicaRepository.contarSolapamientos(any(), any(), isNull())).thenReturn(1L);
        assertThrows(IllegalStateException.class, () -> politicaService.publicar(8L, new PublicarPoliticaDTO(true, null, null)));
        var orden = inOrder(roles, politicaRepository);
        orden.verify(roles).bloquearPublicaciones();
        orden.verify(politicaRepository).bloquearParaCambio(8L);
        orden.verify(politicaRepository).contarSolapamientos(any(), any(), isNull());
        assertEquals(EstadoPoliticaPrivacidad.BORRADOR, borrador.getEstadoActual());
    }

    @Test
    void publicarYRetirarConservaVersionContenidoYFechaDePublicacion() {
        var actor = administrador();
        var documento = crearPolitica(8L, "E06", EstadoPoliticaPrivacidad.BORRADOR);
        when(politicaRepository.bloquearParaCambio(8L)).thenReturn(Optional.of(documento));
        var publicada = politicaService.publicar(8L, new PublicarPoliticaDTO(true, null, null));
        assertEquals("PUBLICADA", publicada.estadoActual());
        assertEquals(LocalDateTime.of(2026,12,10,12,0), publicada.fechaInicioVigencia());
        assertSame(actor, documento.getUsuarioResponsable());
        assertThrows(IllegalStateException.class, () -> politicaService.publicar(8L, new PublicarPoliticaDTO(true,null,null)));
        // El fin exclusivo no puede coincidir con el inicio ni excluir una aceptación del mismo segundo.
        assertThrows(ConflictoPrivacidadException.class, () -> politicaService.retirar(8L));
        var posterior = java.time.Clock.offset(reloj, java.time.Duration.ofSeconds(1));
        politicaService = new PoliticaPrivacidadService(politicaRepository, usuarios, roles, posterior);
        var fin = publicada.fechaPublicacion().plusSeconds(1);
        when(politicaRepository.contarAutorizacionesDesde(8L, fin)).thenReturn(1L, 0L);
        assertThrows(ConflictoPrivacidadException.class, () -> politicaService.retirar(8L));
        var retirada = politicaService.retirar(8L);
        assertEquals(fin, retirada.fechaFinVigencia());
        assertEquals("RETIRADA", retirada.estadoActual());
        assertEquals(publicada.version(), retirada.version());
        assertEquals(publicada.contenido(), retirada.contenido());
        assertEquals(publicada.fechaPublicacion(), retirada.fechaPublicacion());
        assertThrows(IllegalStateException.class, () -> politicaService.retirar(8L));
    }

    @Test
    void administradorDesactivadoNoPublica() {
        administrador().setEstaActivo(false);
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> politicaService.publicar(8L, new PublicarPoliticaDTO(true, null, null)));
        verifyNoInteractions(politicaRepository);
    }

    // El DTO resultante conserva la identidad y refleja exclusivamente el texto persistido.
    @ParameterizedTest
    @ValueSource(strings = {"titulo", "contenido", "ambos"})
    void editarConservaIdentidad(String campo) {
        administrador();
        var estado = EstadoPoliticaPrivacidad.BORRADOR;
        var original = crearPolitica(8L, "TEST-EDIT", estado);
        var titulo = campo.equals("contenido") ? original.getTitulo() : "Título editado";
        var contenido = campo.equals("titulo") ? original.getContenido() : "Contenido editado";
        var persistida = crearPolitica(8L, "TEST-EDIT", estado);
        persistida.setTitulo(titulo);
        persistida.setContenido(contenido);
        when(politicaRepository.bloquearParaCambio(8L)).thenReturn(Optional.of(original));
        when(politicaRepository.editarBorrador(8L, estado, titulo, contenido)).thenReturn(1);
        when(politicaRepository.findById(8L)).thenReturn(Optional.of(persistida));
        var dto = politicaService.editar(8L, new EditarPoliticaDTO(titulo, contenido));
        assertEquals(8L, dto.idPolitica());
        assertEquals("TEST-EDIT", dto.version());
        assertEquals(titulo, dto.titulo());
        assertEquals(contenido, dto.contenido());
    }

    @ParameterizedTest
    @EnumSource(value = EstadoPoliticaPrivacidad.class, names = {"PUBLICADA", "RETIRADA"})
    void editarRechazaVersionHistorica(EstadoPoliticaPrivacidad estado) {
        administrador();
        when(politicaRepository.bloquearParaCambio(8L)).thenReturn(Optional.of(crearPolitica(8L, "TEST", estado)));
        assertThrows(ConflictoPrivacidadException.class,
                () -> politicaService.editar(8L, new EditarPoliticaDTO("Título", "Texto")));
        verify(politicaRepository, never()).editarBorrador(any(), any(), any(), any());
    }

    @Test
    void editarRechazaInexistenteYEstadoActualDelAdministrador() {
        var actor = administrador();
        var datos = new EditarPoliticaDTO("Título", "Texto");
        assertThrows(RecursoNoEncontradoException.class, () -> politicaService.editar(8L, datos));
        actor.setEstaActivo(false);
        assertThrows(org.springframework.security.access.AccessDeniedException.class, () -> politicaService.editar(8L, datos));
        actor.setEstaActivo(true);
        actor.getRol().setNombre("VENDEDOR");
        assertThrows(org.springframework.security.access.AccessDeniedException.class, () -> politicaService.editar(8L, datos));
        verify(politicaRepository, times(1)).bloquearParaCambio(8L);
    }

    @Test
    void editarRechazaBlancosYTamanosExcesivos() {
        administrador();
        for (var datos : List.of(new EditarPoliticaDTO(" ", "Texto"), new EditarPoliticaDTO("Título", "\u00a0 "),
                new EditarPoliticaDTO("a".repeat(151), "Texto"), new EditarPoliticaDTO("Título", "ñ".repeat(524_289)))) {
            assertThrows(IllegalArgumentException.class, () -> politicaService.editar(8L, datos));
        }
        verifyNoInteractions(politicaRepository);
    }

    // Tanto el cambio inmediato como el programado usan el mismo límite exclusivo.
    @ParameterizedTest
    @ValueSource(longs = {0, 3600})
    void sustituirEmpalmaIntervalosSinRetirarAnterior(long demora) {
        administrador();
        var anterior = crearPoliticaVigente();
        var nueva = crearPolitica(8L, "TEST-NUEVA", EstadoPoliticaPrivacidad.BORRADOR);
        var inicio = LocalDateTime.of(2026, 12, 10, 12, 0).plusSeconds(demora);
        var fin = inicio.plusDays(1);
        anterior.setFechaFinVigencia(fin);
        when(politicaRepository.bloquearParaCambio(1L)).thenReturn(Optional.of(anterior));
        when(politicaRepository.bloquearParaCambio(8L)).thenReturn(Optional.of(nueva));
        var resultado = politicaService.sustituir(1L, 8L, new PublicarPoliticaDTO(true, demora == 0 ? null : inicio, null, demora == 0 ? TipoCambioPolitica.MATERIAL : TipoCambioPolitica.EDITORIAL));
        assertEquals(inicio, anterior.getFechaFinVigencia());
        assertEquals(inicio, resultado.fechaInicioVigencia());
        assertEquals(fin, resultado.fechaFinVigencia());
        assertEquals(EstadoPoliticaPrivacidad.PUBLICADA, anterior.getEstadoActual());
        assertEquals("1.0", anterior.getVersion());
        assertEquals(demora == 0 ? 8L : 1L, nueva.getIdPoliticaBaseConsentimiento());
    }

    @Test
    void sustituirRechazaSolapamientoYConsentimientoDelSegundoDeCorte() {
        administrador();
        var anterior = crearPoliticaVigente();
        var nueva = crearPolitica(8L, "TEST-NUEVA", EstadoPoliticaPrivacidad.BORRADOR);
        when(politicaRepository.bloquearParaCambio(1L)).thenReturn(Optional.of(anterior));
        when(politicaRepository.bloquearParaCambio(8L)).thenReturn(Optional.of(nueva));
        var inicio = LocalDateTime.of(2026, 12, 10, 12, 0);
        var datos = new PublicarPoliticaDTO(true, null, null, TipoCambioPolitica.MATERIAL);
        when(politicaRepository.contarAutorizacionesDesde(1L, inicio)).thenReturn(1L, 0L);
        when(politicaRepository.contarSolapamientosExcepto(EstadoPoliticaPrivacidad.PUBLICADA, inicio, null, 1L))
                .thenReturn(1L);
        assertThrows(ConflictoPrivacidadException.class, () -> politicaService.sustituir(1L, 8L, datos));
        assertThrows(ConflictoPrivacidadException.class, () -> politicaService.sustituir(1L, 8L, datos));
        assertThrows(ConflictoPrivacidadException.class,
                () -> politicaService.sustituir(1L, 8L, new PublicarPoliticaDTO(true, inicio, inicio.plusHours(1), TipoCambioPolitica.MATERIAL)));
        assertNull(anterior.getFechaFinVigencia());
        assertEquals(EstadoPoliticaPrivacidad.BORRADOR, nueva.getEstadoActual());
    }

    @Test
    void consentimientoSeEvaluaEnElInstanteQueSeGuarda() {
        var fecha = LocalDateTime.of(2026, 12, 10, 12, 0);
        when(politicaRepository.buscarPoliticasVigentes(EstadoPoliticaPrivacidad.PUBLICADA, fecha))
                .thenReturn(List.of(crearPoliticaVigente()));
        assertEquals(fecha, politicaService.instanteConsentimiento(1L));
        assertThrows(IllegalArgumentException.class, () -> politicaService.instanteConsentimiento(2L));
    }

    @Test
    void sustitucionRequiereClasificarElCambio() {
        administrador();
        assertThrows(IllegalArgumentException.class,
                () -> politicaService.sustituir(1L, 8L, new PublicarPoliticaDTO(true, null, null)));
        verifyNoInteractions(politicaRepository);
    }

    // Un borrador histórico también debe ajustarse al límite al intentar publicarlo.
    @Test
    void crearYPublicarRespetanLimiteUtf8() {
        administrador();
        String grande = "ñ".repeat(524_289);
        assertThrows(IllegalArgumentException.class, () -> politicaService.crearBorrador(
                new BorradorPoliticaDTO("TEST", "Título", grande)));
        var borrador = crearPolitica(8L, "TEST", EstadoPoliticaPrivacidad.BORRADOR);
        borrador.setContenido(grande);
        when(politicaRepository.bloquearParaCambio(8L)).thenReturn(Optional.of(borrador));
        assertThrows(IllegalArgumentException.class,
                () -> politicaService.publicar(8L, new PublicarPoliticaDTO(true, null, null)));
        assertEquals(EstadoPoliticaPrivacidad.BORRADOR, borrador.getEstadoActual());
    }

    // Prueba 13: Consultar una política específica y el historial.
    @Test
    void debeConsultarPoliticasAdministrativas() {
        administrador();

        PoliticaPrivacidad publicada = crearPoliticaVigente();

        PoliticaPrivacidad borrador = crearPolitica(
            2L,
            "2.0",
            EstadoPoliticaPrivacidad.BORRADOR
        );

        when(politicaRepository.findById(2L))
            .thenReturn(Optional.of(borrador));

        var pagina = com.panclick.usuarios.dto.PaginaConsulta.de(0, 20, "idPolitica");
        when(politicaRepository.findAll(pagina))
            .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(borrador, publicada)));

        PoliticaPrivacidadDTO resultado =
                politicaService.consultarPorId(2L);

        List<PoliticaPrivacidadDTO> historial =
                politicaService.listarPoliticas();

        assertNotNull(resultado);
        assertEquals(2, historial.size());
        assertEquals(resultado, historial.getFirst());

        verify(politicaRepository).findById(2L);

        verify(politicaRepository)
            .findAll(pagina);
    }
}
