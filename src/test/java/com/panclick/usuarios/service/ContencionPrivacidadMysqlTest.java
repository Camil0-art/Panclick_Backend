package com.panclick.usuarios.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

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
import com.panclick.usuarios.repository.RolRepository;
import com.panclick.usuarios.repository.UsuarioRepository;

import static org.junit.jupiter.api.Assertions.*;

// Comprueba por conexión MySQL que cada operación espera el recurso que protege su consistencia.
@SpringBootTest(properties = "spring.datasource.url=jdbc:mysql://localhost:3306/panclick_pruebas_restauracion")
@ContextConfiguration(initializers = RestauracionMysql.class)
class ContencionPrivacidadMysqlTest {
    private static final int MAX_ESPERA_SEGUNDOS = 10;

    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager gestor;
    @Autowired private Clock reloj;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private RolRepository roles;
    @Autowired private PoliticaPrivacidadRepository documentos;
    @Autowired private ContrasenaService contrasenas;
    @Autowired private PoliticaPrivacidadService politicas;
    @Autowired private AutorizacionTratamientoService autorizaciones;
    @Autowired private ConsentimientoOperacionesService operaciones;

    private enum Carrera {
        DOS_SUSTITUCIONES("roles"),
        EDICION_Y_SUSTITUCION("politicas_privacidad"),
        ACEPTACION_Y_SUSTITUCION("politicas_privacidad"),
        REVOCACION_Y_OPERACION("usuarios");

        private final String tabla;

        Carrera(String tabla) {
            this.tabla = tabla;
        }
    }

    private record Datos(UsuarioAutenticado administrador, UsuarioAutenticado otroAdministrador,
            UsuarioAutenticado cliente, Long anterior, Long nueva, Long alternativa,
            Long autorizacion, LocalDateTime corte) {}

    @ParameterizedTest
    @EnumSource(Carrera.class)
    void operacionesEsperanElBloqueoRealYReviertenAmbasTransacciones(Carrera carrera) throws Exception {
        assertEquals("panclick_pruebas_restauracion", jdbc.queryForObject("SELECT DATABASE()", String.class));
        TransactionTemplate transacciones = new TransactionTemplate(gestor);
        transacciones.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        Datos datos = transacciones.execute(estado -> preparar(carrera));
        assertNotNull(datos);

        // Solo los fixtures de preparación se confirman para que ambas conexiones puedan leerlos.
        var primeraConexion = new CompletableFuture<Long>();
        var segundaConexion = new CompletableFuture<Long>();
        var liberarPrimera = new CountDownLatch(1);
        try (var ejecutor = Executors.newFixedThreadPool(2)) {
            var primera = ejecutor.submit(() -> transacciones.executeWithoutResult(estado -> {
                estado.setRollbackOnly();
                actuar(carrera == Carrera.REVOCACION_Y_OPERACION ? datos.cliente() : datos.administrador(), () -> {
                    if (carrera == Carrera.REVOCACION_Y_OPERACION) {
                        autorizaciones.revocarAutorizacion(datos.autorizacion(), datos.cliente().getIdUsuario(), "Prueba ficticia");
                    } else {
                        politicas.sustituir(datos.anterior(), datos.nueva(), publicacion(datos.corte()));
                    }
                    primeraConexion.complete(conexion());
                    esperar(liberarPrimera);
                });
            }));
            try {
                long bloqueante = primeraConexion.get(MAX_ESPERA_SEGUNDOS, TimeUnit.SECONDS);
                var segunda = ejecutor.submit(() -> transacciones.executeWithoutResult(estado -> {
                    estado.setRollbackOnly();
                    segundaConexion.complete(conexion());
                    ejecutarContendiente(carrera, datos);
                }));
                long solicitante = segundaConexion.get(MAX_ESPERA_SEGUNDOS, TimeUnit.SECONDS);
                observarEspera(solicitante, bloqueante, carrera.tabla);
                liberarPrimera.countDown();
                segunda.get(MAX_ESPERA_SEGUNDOS, TimeUnit.SECONDS);
                primera.get(MAX_ESPERA_SEGUNDOS, TimeUnit.SECONDS);
            } finally {
                liberarPrimera.countDown();
            }
        } finally {
            transacciones.executeWithoutResult(estado -> retirarFixtures(datos));
        }
    }

    private void ejecutarContendiente(Carrera carrera, Datos datos) {
        Long titular = datos.cliente().getIdUsuario();
        switch (carrera) {
            case DOS_SUSTITUCIONES -> actuar(datos.otroAdministrador(),
                    () -> politicas.sustituir(datos.anterior(), datos.alternativa(), publicacion(datos.corte())));
            case EDICION_Y_SUSTITUCION -> actuar(datos.otroAdministrador(), () -> politicas.editar(datos.nueva(),
                    new EditarPoliticaDTO("Edición ficticia", "Texto ficticio posterior al rollback")));
            case ACEPTACION_Y_SUSTITUCION -> actuar(datos.cliente(),
                    () -> autorizaciones.actualizarAutorizacion(titular, datos.anterior(), true));
            case REVOCACION_Y_OPERACION -> actuar(datos.cliente(),
                    () -> operaciones.exigirConsentimientoParaNuevoPedido(titular));
        }
    }

    private Datos preparar(Carrera carrera) {
        var ahora = LocalDateTime.now(reloj.withZone(ZoneId.of("America/Bogota"))).truncatedTo(ChronoUnit.SECONDS);
        var hashFicticio = contrasenas.generarHash(UUID.randomUUID().toString());
        var administrador = cuenta("ADMINISTRADOR", ahora, hashFicticio);
        var otro = cuenta("ADMINISTRADOR", ahora, hashFicticio);
        var cliente = cuenta("CLIENTE", ahora, hashFicticio);

        var anterior = new PoliticaPrivacidad();
        anterior.setVersion(version());
        anterior.setTitulo("Política ficticia de legado");
        anterior.setContenido("Evidencia ficticia de contención");
        anterior.setEstadoActual(EstadoPoliticaPrivacidad.PUBLICADA);
        anterior.setFechaPublicacion(ahora.minusMinutes(1));
        anterior.setFechaInicioVigencia(ahora.minusMinutes(1));
        anterior.setUsuarioResponsable(usuarios.findById(administrador.getIdUsuario()).orElseThrow());
        Long idAnterior = documentos.saveAndFlush(anterior).getIdPolitica();
        Long[] borradores = new Long[2];
        actuar(administrador, () -> {
            borradores[0] = borrador();
            borradores[1] = borrador();
        });
        Long evidencia = null;
        if (carrera == Carrera.REVOCACION_Y_OPERACION) {
            actuar(cliente, () -> autorizaciones.actualizarAutorizacion(cliente.getIdUsuario(), idAnterior, true));
            evidencia = jdbc.queryForObject("""
                    SELECT id_autorizacion FROM autorizaciones_tratamiento WHERE id_usuario = ? AND id_politica = ?
                    """, Long.class, cliente.getIdUsuario(), idAnterior);
        }
        return new Datos(administrador, otro, cliente, idAnterior, borradores[0], borradores[1], evidencia,
                ahora.plusMinutes(5));
    }

    private UsuarioAutenticado cuenta(String nombreRol, LocalDateTime ahora, String hashFicticio) {
        Usuario usuario = new Usuario();
        usuario.setNombre("Cuenta");
        usuario.setApellido("Prueba");
        usuario.setCorreo("dt06-" + UUID.randomUUID() + "@example.invalid");
        usuario.setTelefono("3000000000");
        usuario.setRol(roles.findByNombre(nombreRol).orElseThrow());
        usuario.setHashContrasena(hashFicticio);
        usuario.setCorreoVerificado(true);
        usuario.setFechaVerificacionCorreo(ahora);
        usuario.setDeclaraMayoriaDeEdad(true);
        usuario.setFechaDeclaracionMayoriaEdad(ahora);
        usuario.setMedioDeclaracionMayoriaEdad(MedioDeclaracionMayoriaEdad.REGISTRO_WEB);
        usuarios.saveAndFlush(usuario);
        return new UsuarioAutenticado(usuario.getIdUsuario(), usuario.getCorreo(), nombreRol);
    }

    private Long borrador() {
        return politicas.crearBorrador(new BorradorPoliticaDTO(version(), "Borrador ficticio", "Texto de contención"))
                .idPolitica();
    }

    private String version() {
        return "TEST-" + UUID.randomUUID().toString().replace("-", "").substring(0, 15);
    }

    private PublicarPoliticaDTO publicacion(LocalDateTime corte) {
        return new PublicarPoliticaDTO(true, corte, null, TipoCambioPolitica.EDITORIAL);
    }

    private void actuar(UsuarioAutenticado actor, Runnable operacion) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                actor, null, actor.getAuthorities()));
        try {
            operacion.run();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private long conexion() {
        return jdbc.queryForObject("SELECT CONNECTION_ID()", Long.class);
    }

    private void esperar(CountDownLatch senal) {
        try {
            assertTrue(senal.await(MAX_ESPERA_SEGUNDOS + 2, TimeUnit.SECONDS), "No se liberó el bloqueo de prueba");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            fail("Se interrumpió la coordinación de la prueba");
        }
    }

    private void observarEspera(long solicitante, long bloqueante, String tabla) {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(MAX_ESPERA_SEGUNDOS - 2);
        do {
            Long esperas = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM performance_schema.data_lock_waits w
                    JOIN performance_schema.threads s ON s.THREAD_ID = w.REQUESTING_THREAD_ID
                    JOIN performance_schema.threads b ON b.THREAD_ID = w.BLOCKING_THREAD_ID
                    JOIN performance_schema.data_locks l ON l.ENGINE = w.ENGINE
                        AND l.ENGINE_LOCK_ID = w.REQUESTING_ENGINE_LOCK_ID
                    WHERE s.PROCESSLIST_ID = ? AND b.PROCESSLIST_ID = ?
                      AND l.OBJECT_SCHEMA = DATABASE() AND l.OBJECT_NAME = ?
                    """, Long.class, solicitante, bloqueante, tabla);
            if (esperas > 0) {
                return;
            }
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(20));
        } while (System.nanoTime() < limite);
        fail("No se comprobó la espera real esperada sobre " + tabla);
    }

    // Elimina únicamente los IDs de preparación. Las decisiones de ambos actores se revierten.
    private void retirarFixtures(Datos datos) {
        if (datos.autorizacion() != null) {
            assertEquals(1, jdbc.update("DELETE FROM autorizaciones_tratamiento WHERE id_autorizacion = ? AND id_usuario = ?",
                    datos.autorizacion(), datos.cliente().getIdUsuario()));
        }
        assertEquals(3, jdbc.update("""
                DELETE FROM politicas_privacidad WHERE id_politica IN (?, ?, ?) AND version LIKE 'TEST-%'
                """, datos.anterior(), datos.nueva(), datos.alternativa()));
        for (var cuenta : java.util.List.of(datos.administrador(), datos.otroAdministrador(), datos.cliente())) {
            assertEquals(1, jdbc.update("DELETE FROM usuarios WHERE id_usuario = ? AND correo = ?",
                    cuenta.getIdUsuario(), cuenta.getCorreo()));
        }
    }
}
