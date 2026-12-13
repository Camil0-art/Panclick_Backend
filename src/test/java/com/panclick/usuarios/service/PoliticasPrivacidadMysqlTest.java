package com.panclick.usuarios.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.RestauracionMysql;
import com.panclick.security.UsuarioAutenticado;
import com.panclick.usuarios.dto.BorradorPoliticaDTO;
import com.panclick.usuarios.dto.EditarPoliticaDTO;
import com.panclick.usuarios.dto.PublicarPoliticaDTO;
import com.panclick.usuarios.model.EstadoPoliticaPrivacidad;
import com.panclick.usuarios.model.MedioDeclaracionMayoriaEdad;
import com.panclick.usuarios.model.PoliticaPrivacidad;
import com.panclick.usuarios.model.TipoCambioPolitica;
import com.panclick.usuarios.model.Usuario;
import com.panclick.usuarios.repository.PoliticaPrivacidadRepository;
import com.panclick.usuarios.repository.AutorizacionTratamientoRepository;
import com.panclick.usuarios.repository.RolRepository;
import com.panclick.usuarios.repository.UsuarioRepository;

import static org.junit.jupiter.api.Assertions.*;

// Valida las escrituras y el intervalo semiabierto en InnoDB con datos ficticios reversibles.
@SpringBootTest(properties = "spring.datasource.url=jdbc:mysql://localhost:3306/panclick_pruebas_restauracion")
@ContextConfiguration(initializers = RestauracionMysql.class)
@Transactional
class PoliticasPrivacidadMysqlTest {

    @Autowired private PoliticaPrivacidadService politicas;
    @Autowired private PoliticaPrivacidadRepository documentos;
    @Autowired private AutorizacionTratamientoService autorizaciones;
    @Autowired private AutorizacionTratamientoRepository evidencias;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private RolRepository roles;
    @Autowired private ContrasenaService contrasenas;
    @Autowired private EntityManager entidades;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private Clock reloj;

    private Usuario administrador;
    private LocalDateTime ahora;

    // Las filas oficiales y las cuentas iniciales quedan fuera de las operaciones.
    @BeforeEach
    void preparar() {
        assertEquals("panclick_pruebas_restauracion", jdbc.queryForObject("SELECT DATABASE()", String.class));
        ahora = LocalDateTime.now(reloj.withZone(ZoneId.of("America/Bogota"))).truncatedTo(ChronoUnit.SECONDS);
        administrador = cuenta("ADMINISTRADOR");
        autenticar(administrador);
    }

    @AfterEach
    void limpiarSesion() {
        SecurityContextHolder.clearContext();
    }

    private Usuario cuenta(String rol) {
        Usuario usuario = new Usuario();
        usuario.setNombre("Cuenta");
        usuario.setApellido("Prueba");
        usuario.setCorreo("c04-" + UUID.randomUUID() + "@example.invalid");
        usuario.setTelefono("3000000000");
        usuario.setRol(roles.findByNombre(rol).orElseThrow());
        usuario.setHashContrasena(contrasenas.generarHash(UUID.randomUUID().toString()));
        usuario.setCorreoVerificado(true);
        usuario.setFechaVerificacionCorreo(ahora);
        usuario.setDeclaraMayoriaDeEdad(true);
        usuario.setFechaDeclaracionMayoriaEdad(ahora);
        usuario.setMedioDeclaracionMayoriaEdad(MedioDeclaracionMayoriaEdad.REGISTRO_WEB);
        return usuarios.saveAndFlush(usuario);
    }

    private void autenticar(Usuario usuario) {
        var principal = new UsuarioAutenticado(usuario.getIdUsuario(), usuario.getCorreo(), usuario.getRol().getNombre());
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities()));
    }

    private Long borrador() {
        var version = "TEST-" + UUID.randomUUID().toString().replace("-", "").substring(0, 15);
        return politicas.crearBorrador(new BorradorPoliticaDTO(version, "Título de prueba", "Texto ficticio")).idPolitica();
    }

    // Persiste una vigencia ya iniciada para probar el empalme sin esperar un cambio de segundo.
    private Long politicaAnterior() {
        Long id = borrador();
        var anterior = documentos.findById(id).orElseThrow();
        anterior.clasificarConsentimiento(null);
        anterior.setEstadoActual(EstadoPoliticaPrivacidad.PUBLICADA);
        anterior.setFechaPublicacion(ahora.minusDays(1));
        anterior.setFechaInicioVigencia(ahora.minusDays(1));
        entidades.flush();
        return id;
    }

    private List<Long> vigentes(LocalDateTime instante) {
        return documentos.buscarPoliticasVigentes(EstadoPoliticaPrivacidad.PUBLICADA, instante)
                .stream().map(PoliticaPrivacidad::getIdPolitica).toList();
    }

    @Test
    void editaYPersisteSinCambiarIdentidadYRevierteLaFila() {
        Long id = borrador();
        String version = documentos.findById(id).orElseThrow().getVersion();
        politicas.editar(id, new EditarPoliticaDTO("Título nuevo", "Contenido nuevo"));
        entidades.clear();
        var persistida = documentos.findById(id).orElseThrow();
        assertEquals(version, persistida.getVersion());
        assertEquals("Título nuevo", persistida.getTitulo());
        assertEquals("Contenido nuevo", persistida.getContenido());

        TestTransaction.flagForRollback();
        TestTransaction.end();
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM politicas_privacidad WHERE id_politica = ?", Integer.class, id));
    }

    @Test
    void sustitucionProgramadaConservaEvidenciaYUnaVigenciaEnElCorte() {
        Long anterior = politicaAnterior();
        Long nueva = borrador();
        var cliente = cuenta("CLIENTE");
        autenticar(cliente);
        autorizaciones.actualizarAutorizacion(cliente.getIdUsuario(), anterior, true);
        entidades.flush();
        autenticar(administrador);
        LocalDateTime corte = ahora.plusHours(1);
        var sucesora = politicas.sustituir(anterior, nueva, new PublicarPoliticaDTO(true, corte, null, TipoCambioPolitica.EDITORIAL));
        entidades.flush();
        entidades.clear();
        assertEquals(corte, sucesora.fechaInicioVigencia());
        assertEquals(anterior, documentos.findById(nueva).orElseThrow().getIdPoliticaBaseConsentimiento());
        assertEquals(corte, documentos.findById(anterior).orElseThrow().getFechaFinVigencia());
        assertEquals(List.of(anterior), vigentes(corte.minusSeconds(1)));
        assertEquals(List.of(nueva), vigentes(corte));
        assertEquals(List.of(nueva), vigentes(corte.plusSeconds(1)));
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM autorizaciones_tratamiento
                WHERE id_usuario = ? AND id_politica = ? AND fecha_revocacion IS NULL
                """, Integer.class, cliente.getIdUsuario(), anterior));
    }

    @Test
    void falloPosteriorAlFlushRevierteLasDosEscrituras() {
        Long anterior = politicaAnterior();
        Long nueva = borrador();
        try {
            politicas.sustituir(anterior, nueva, new PublicarPoliticaDTO(true, ahora.plusHours(1), null, TipoCambioPolitica.MATERIAL));
            entidades.flush();
            throw new IllegalStateException("Fallo ficticio después de emitir ambas escrituras");
        } catch (IllegalStateException fallo) {
            assertEquals("Fallo ficticio después de emitir ambas escrituras", fallo.getMessage());
            TestTransaction.flagForRollback();
            TestTransaction.end();
        }
        assertEquals(0, jdbc.queryForObject("""
                SELECT COUNT(*) FROM politicas_privacidad WHERE id_politica IN (?, ?)
                """, Integer.class, anterior, nueva));
    }

    // Una nueva evidencia del mismo segundo se distingue por ID; el histórico conserva su versión.
    @ParameterizedTest
    @EnumSource(TipoCambioPolitica.class)
    void equivalenciaMaterialOEditorialYRevocacionSinReactivarEvidencia(TipoCambioPolitica tipo) {
        Long anterior = politicaAnterior();
        Long nueva = borrador();
        var cliente = cuenta("CLIENTE");
        Long titular = cliente.getIdUsuario();
        autenticar(cliente);
        autorizaciones.actualizarAutorizacion(titular, anterior, true);
        var original = evidencias.ultimaDecision(titular, anterior, true).orElseThrow();
        Long idOriginal = original.getIdAutorizacion();
        String textoOriginal = original.getTextoAutorizacion();

        autenticar(administrador);
        politicas.sustituir(anterior, nueva, new PublicarPoliticaDTO(true, ahora.plusHours(1), null, tipo));
        entidades.flush();
        var sucesora = documentos.findById(nueva).orElseThrow();
        assertEquals(tipo == TipoCambioPolitica.EDITORIAL, evidencias.tieneConsentimientoEfectivo(titular, sucesora));

        autenticar(cliente);
        autorizaciones.revocarAutorizacion(idOriginal, titular, "Retiro ficticio del ámbito");
        assertFalse(evidencias.tieneConsentimientoEfectivo(titular, sucesora));
        assertFalse(autorizaciones.tieneAutorizacionVigente(titular));
        autorizaciones.actualizarAutorizacion(titular, anterior, true);
        assertTrue(autorizaciones.tieneAutorizacionVigente(titular));
        assertEquals(tipo == TipoCambioPolitica.EDITORIAL, evidencias.tieneConsentimientoEfectivo(titular, sucesora));
        var historica = evidencias.findById(idOriginal).orElseThrow();
        assertEquals(anterior, historica.getPolitica().getIdPolitica());
        assertEquals(textoOriginal, historica.getTextoAutorizacion());
        assertEquals("Retiro ficticio del ámbito", historica.getMotivoRevocacion());
        assertNotNull(historica.getFechaRevocacion());
    }

    // La base queda protegida también frente a un UPDATE directo.
    @Test
    void mysqlRechazaReclasificarUnaVersionPublicada() {
        Long id = politicaAnterior();
        assertThrows(org.springframework.dao.DataAccessException.class, () -> jdbc.update("""
                UPDATE politicas_privacidad SET id_politica_base_consentimiento = NULL WHERE id_politica = ?
                """, id));
        assertEquals(id, jdbc.queryForObject("""
                SELECT id_politica_base_consentimiento FROM politicas_privacidad WHERE id_politica = ?
                """, Long.class, id));
    }
}
