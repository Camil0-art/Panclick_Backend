package com.panclick.usuarios.service;

// Herramientas para manejar fechas.
import java.time.LocalDateTime;
import java.time.ZoneId;

// Herramientas para manejar identificadores y resultados.
import java.util.UUID;
import java.util.Map;

// Herramientas para controlar la concurrencia.
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

// Anotaciones de JUnit.
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

// Componentes de Spring.
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.jdbc.core.JdbcTemplate;

// Componentes para controlar transacciones.
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

// Componentes de seguridad.
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

// Infraestructura de pruebas de Panclick.
import com.panclick.RestauracionMysql;

// Componentes de seguridad de Panclick.
import com.panclick.security.UsuarioAutenticado;

// Entidades del módulo de usuarios.
import com.panclick.usuarios.model.Usuario;
import com.panclick.usuarios.model.MedioDeclaracionMayoriaEdad;

// Repositorios del módulo de usuarios.
import com.panclick.usuarios.repository.UsuarioRepository;
import com.panclick.usuarios.repository.RolRepository;

// Herramientas de JUnit.
import static org.junit.jupiter.api.Assertions.*;

// Comprueba la contención real de bloqueos administrativos.
//
// Utiliza performance_schema para identificar una espera
// efectiva entre dos conexiones específicas de MySQL.
//
// Las operaciones administrativas utilizan el servicio real.
//
// No modifica la estructura de la base de datos.
@SpringBootTest(
        properties = "spring.datasource.url=jdbc:mysql://localhost:3306/panclick_pruebas_restauracion"
)
@ContextConfiguration(
        initializers = RestauracionMysql.class
)
class ContencionAdministrativaMysqlTest {

    // =========================================================
    // DEPENDENCIAS
    // =========================================================

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private RolRepository rolRepository;

    @Autowired
    private UsuarioService usuarioService;

    @Autowired
    private ContrasenaService contrasenaService;

    @Autowired
    private PlatformTransactionManager gestorTransacciones;

    // Permite ejecutar transacciones independientes.
    private TransactionTemplate transacciones;

    // Identifica exclusivamente los usuarios de cada prueba.
    private String marcaPrueba;

    // Hash utilizado por las cuentas ficticias.
    private String hashPrueba;

    // Conserva los conteos anteriores a la prueba.
    private Map<String, Object> estadoInicial;

    // Zona horaria oficial del proyecto.
    private static final ZoneId ZONA_HORARIA =
            ZoneId.of("America/Bogota");

    // Identifica la modificación administrativa realizada.
    private enum Modificacion {

        CAMBIO_ROL,

        DESACTIVACION
    }

    // =========================================================
    // PREPARACIÓN
    // =========================================================

    @BeforeEach
    void preparar() {

        SecurityContextHolder.clearContext();

        // Comprueba que se utilice la restauración.
        verificarEsquema();

        // Comprueba que performance_schema esté habilitado.
        Integer monitoreo = jdbc.queryForObject(
                "SELECT @@performance_schema",
                Integer.class
        );

        assertEquals(
                Integer.valueOf(1),
                monitoreo,
                "performance_schema debe estar habilitado"
        );

        // Comprueba que la conexión de Spring tenga
        // permisos para consultar las esperas.
        assertNotNull(
                jdbc.queryForObject(
                        """
                        SELECT COUNT(*)
                        FROM performance_schema.data_lock_waits
                        """,
                        Long.class
                )
        );

        // Comprueba el acceso a las conexiones monitoreadas.
        assertNotNull(
                jdbc.queryForObject(
                        """
                        SELECT COUNT(*)
                        FROM performance_schema.threads
                        """,
                        Long.class
                )
        );

        // Conserva las cantidades originales.
        estadoInicial = consultarConteos();

        // Genera una marca exclusiva para cada prueba.
        marcaPrueba = "c02-contencion-" + UUID.randomUUID();

        // Genera una contraseña ficticia protegida.
        hashPrueba = contrasenaService.generarHash(
                UUID.randomUUID().toString()
        );

        // Configura las transacciones independientes.
        transacciones = new TransactionTemplate(
                gestorTransacciones
        );

        transacciones.setPropagationBehavior(
                TransactionDefinition.PROPAGATION_REQUIRES_NEW
        );

        transacciones.setIsolationLevel(
                TransactionDefinition.ISOLATION_READ_COMMITTED
        );

        // Limita el tiempo de las transacciones.
        transacciones.setTimeout(30);
    }

    // =========================================================
    // LIMPIEZA
    // =========================================================

    @AfterEach
    void limpiar() {

        SecurityContextHolder.clearContext();

        verificarEsquema();

        if (marcaPrueba != null && transacciones != null) {

            transacciones.executeWithoutResult(estado -> {

                // Elimina las referencias entre usuarios
                // ficticios generadas al asignar roles.
                jdbc.update(
                        """
                        UPDATE usuarios
                        SET id_usuario_que_asigna_rol = NULL
                        WHERE correo LIKE ?
                        """,
                        marcaPrueba + "-%@example.invalid"
                );

                // Elimina exclusivamente las cuentas
                // creadas durante esta prueba.
                jdbc.update(
                        """
                        DELETE FROM usuarios
                        WHERE correo LIKE ?
                        """,
                        marcaPrueba + "-%@example.invalid"
                );
            });
        }

        // Comprueba que las cantidades originales
        // se hayan conservado.
        if (estadoInicial != null) {

            assertEquals(
                    estadoInicial,
                    consultarConteos(),
                    "La restauración debe conservar sus conteos originales"
            );

            System.out.println(
                    "C-02 CONTENCION: integridad comprobada"
            );
        }
    }

    // Comprueba el esquema conectado.
    private void verificarEsquema() {

        assertEquals(
                "panclick_pruebas_restauracion",
                jdbc.queryForObject(
                        "SELECT DATABASE()",
                        String.class
                )
        );
    }

    // Consulta los conteos de las tablas relacionadas.
    private Map<String, Object> consultarConteos() {

        return jdbc.queryForMap(
                """
                SELECT
                    (SELECT COUNT(*) FROM usuarios)
                        AS usuarios,

                    (SELECT COUNT(*) FROM roles)
                        AS roles,

                    (SELECT COUNT(*) FROM politicas_privacidad)
                        AS politicas,

                    (SELECT COUNT(*) FROM autorizaciones_tratamiento)
                        AS autorizaciones,

                    (SELECT COUNT(*) FROM verificaciones_correo)
                        AS verificaciones,

                    (SELECT COUNT(*) FROM recuperacion_contrasena)
                        AS recuperaciones,

                    (SELECT COUNT(*)
                     FROM usuarios
                     WHERE correo LIKE '%@example.invalid')
                        AS usuarios_prueba
                """
        );
    }

    // =========================================================
    // CREACIÓN DE ADMINISTRADORES FICTICIOS
    // =========================================================

    // Crea y confirma un administrador ficticio.
    private Long crearAdministrador() {

        Long identificador = transacciones.execute(estado -> {

            Usuario usuario = new Usuario();

            usuario.setNombre("Administrador");

            usuario.setApellido("Prueba");

            usuario.setCorreo(
                    marcaPrueba
                            + "-"
                            + UUID.randomUUID()
                            + "@example.invalid"
            );

            usuario.setTelefono("3000000000");

            usuario.setHashContrasena(hashPrueba);

            usuario.setRol(
                    rolRepository.findByNombre(
                            "ADMINISTRADOR"
                    ).orElseThrow()
            );

            usuario.setEstaActivo(true);

            usuario.setCorreoVerificado(true);

            LocalDateTime ahora =
                    LocalDateTime.now(ZONA_HORARIA);

            usuario.setFechaVerificacionCorreo(ahora);

            usuario.setDeclaraMayoriaDeEdad(true);

            usuario.setFechaDeclaracionMayoriaEdad(ahora);

            usuario.setMedioDeclaracionMayoriaEdad(
                    MedioDeclaracionMayoriaEdad.REGISTRO_WEB
            );

            return usuarioRepository
                    .saveAndFlush(usuario)
                    .getIdUsuario();
        });

        assertNotNull(identificador);

        return identificador;
    }

    // =========================================================
    // AUTENTICACIÓN
    // =========================================================

    // Establece una autenticación administrativa
    // independiente para cada hilo.
    private void autenticar(Long identificador) {

        UsuarioAutenticado principal =
                new UsuarioAutenticado(
                        identificador,
                        "sesion@example.invalid",
                        "ADMINISTRADOR"
                );

        var autenticacion =
                UsernamePasswordAuthenticationToken.authenticated(
                        principal,
                        null,
                        principal.getAuthorities()
                );

        SecurityContextHolder.getContext()
                .setAuthentication(autenticacion);
    }

    // =========================================================
    // MONITOREO DE CONEXIONES Y BLOQUEOS
    // =========================================================

    // Obtiene el identificador de la conexión MySQL
    // asociada a la transacción actual.
    private Long obtenerConexionMysql() {

        Long conexion = jdbc.queryForObject(
                "SELECT CONNECTION_ID()",
                Long.class
        );

        assertNotNull(conexion);

        return conexion;
    }

    // Comprueba si una conexión específica está esperando
    // por un bloqueo mantenido por otra conexión específica.
    private boolean existeEsperaReal(
            Long conexionSolicitante,
            Long conexionBloqueante) {

        Long cantidad = jdbc.queryForObject(
                """
                SELECT COUNT(*)
                FROM performance_schema.data_lock_waits w

                INNER JOIN performance_schema.threads solicitante
                    ON solicitante.THREAD_ID =
                       w.REQUESTING_THREAD_ID

                INNER JOIN performance_schema.threads bloqueante
                    ON bloqueante.THREAD_ID =
                       w.BLOCKING_THREAD_ID

                INNER JOIN performance_schema.data_locks bloqueo
                    ON bloqueo.ENGINE = w.ENGINE
                    AND bloqueo.ENGINE_LOCK_ID =
                        w.REQUESTING_ENGINE_LOCK_ID

                WHERE solicitante.PROCESSLIST_ID = ?
                  AND bloqueante.PROCESSLIST_ID = ?
                  AND bloqueo.OBJECT_SCHEMA =
                      'panclick_pruebas_restauracion'
                  AND bloqueo.OBJECT_NAME = 'usuarios'
                """,
                Long.class,
                conexionSolicitante,
                conexionBloqueante
        );

        return cantidad != null && cantidad > 0;
    }

    // Espera hasta observar una contención real.
    //
    // La pausa únicamente limita la frecuencia de consulta.
    // La prueba no se aprueba por el tiempo transcurrido,
    // sino por la evidencia obtenida de performance_schema.
    private void esperarContencionReal(
            Long conexionSolicitante,
            Long conexionBloqueante,
            Future<Boolean> operacion) throws InterruptedException {

        long limite = System.nanoTime()
                + TimeUnit.SECONDS.toNanos(10);

        while (System.nanoTime() < limite) {

            if (existeEsperaReal(
                    conexionSolicitante,
                    conexionBloqueante)) {

                System.out.println(
                        "C-02 CONTENCION: espera real detectada"
                );

                return;
            }

            // La operación no debe finalizar mientras
            // la primera transacción mantiene el bloqueo.
            assertFalse(
                    operacion.isDone(),
                    "La operación terminó antes de detectar el bloqueo"
            );

            Thread.sleep(50);
        }

        fail(
                "No se detectó la espera real de bloqueo "
                        + "dentro del tiempo permitido"
        );
    }

    // =========================================================
    // VERIFICACIÓN DEL ESTADO FINAL
    // =========================================================

    // Comprueba que el administrador responsable
    // de la primera operación conserve sus permisos.
    private void verificarAdministradorOperativo(
            Long identificador) {

        Long cantidad = jdbc.queryForObject(
                """
                SELECT COUNT(*)
                FROM usuarios u
                INNER JOIN roles r
                    ON u.id_rol = r.id_rol
                WHERE u.id_usuario = ?
                  AND u.esta_activo = TRUE
                  AND u.correo_verificado = TRUE
                  AND r.nombre = 'ADMINISTRADOR'
                """,
                Long.class,
                identificador
        );

        assertEquals(
                Long.valueOf(1),
                cantidad,
                "El administrador debe permanecer operativo"
        );
    }

    // Comprueba el cambio confirmado por la primera transacción.
    private void verificarModificacion(
            Long identificador,
            Modificacion modificacion) {

        if (modificacion == Modificacion.CAMBIO_ROL) {

            String rol = jdbc.queryForObject(
                    """
                    SELECT r.nombre
                    FROM usuarios u
                    INNER JOIN roles r
                        ON u.id_rol = r.id_rol
                    WHERE u.id_usuario = ?
                    """,
                    String.class,
                    identificador
            );

            assertEquals("VENDEDOR", rol);

        } else {

            Boolean activo = jdbc.queryForObject(
                    """
                    SELECT esta_activo
                    FROM usuarios
                    WHERE id_usuario = ?
                    """,
                    Boolean.class,
                    identificador
            );

            assertEquals(Boolean.FALSE, activo);
        }
    }

    // =========================================================
    // CONTENCIÓN ADMINISTRATIVA CONTROLADA
    // =========================================================

    // Ejecuta dos transacciones independientes y comprueba
    // que exista una espera real antes de liberar el bloqueo.
    private void comprobarContencion(
            Modificacion modificacion) throws Exception {

        // Crea dos administradores operativos.
        Long primero = crearAdministrador();

        Long segundo = crearAdministrador();

        // Conserva el orden ascendente de identificadores.
        Long administradorA = Math.min(primero, segundo);

        Long administradorB = Math.max(primero, segundo);

        Long rolVendedor = rolRepository
                .findByNombre("VENDEDOR")
                .orElseThrow()
                .getIdRol();

        verificarAdministradorOperativo(administradorA);

        verificarAdministradorOperativo(administradorB);

        // Conserva los identificadores de las conexiones.
        AtomicReference<Long> conexionA =
                new AtomicReference<>();

        AtomicReference<Long> conexionB =
                new AtomicReference<>();

        // Coordina las dos transacciones.
        CountDownLatch primeraPreparada =
                new CountDownLatch(1);

        CountDownLatch segundaPreparada =
                new CountDownLatch(1);

        CountDownLatch permitirConfirmacion =
                new CountDownLatch(1);

        ExecutorService ejecutor =
                Executors.newFixedThreadPool(2);

        try {

            // -------------------------------------------------
            // PRIMERA TRANSACCIÓN
            // -------------------------------------------------

            Future<?> primeraOperacion =
                    ejecutor.submit(() -> {

                        autenticar(administradorA);

                        try {

                            transacciones.executeWithoutResult(
                                    estado -> {

                                        conexionA.set(
                                                obtenerConexionMysql()
                                        );

                                        // Ejecuta la modificación
                                        // mediante el servicio real.
                                        if (modificacion
                                                == Modificacion.CAMBIO_ROL) {

                                            usuarioService.asignarRol(
                                                    administradorB,
                                                    rolVendedor,
                                                    administradorA
                                            );

                                        } else {

                                            usuarioService
                                                    .cambiarEstadoUsuario(
                                                            administradorB,
                                                            false,
                                                            administradorA
                                                    );
                                        }

                                        // Los cambios todavía no se
                                        // han confirmado en MySQL.
                                        primeraPreparada.countDown();

                                        // Mantiene los bloqueos hasta
                                        // recibir autorización.
                                        try {

                                            if (!permitirConfirmacion.await(
                                                    20,
                                                    TimeUnit.SECONDS)) {

                                                throw new IllegalStateException(
                                                        "Tiempo de espera agotado"
                                                );
                                            }

                                        } catch (InterruptedException e) {

                                            Thread.currentThread()
                                                    .interrupt();

                                            throw new IllegalStateException(
                                                    "Transacción interrumpida",
                                                    e
                                            );
                                        }
                                    }
                            );

                        } finally {

                            SecurityContextHolder.clearContext();
                        }
                    });

            // Espera hasta que la primera transacción
            // haya realizado la modificación sin confirmarla.
            assertTrue(
                    primeraPreparada.await(
                            10,
                            TimeUnit.SECONDS
                    ),
                    "La primera transacción no quedó preparada"
            );

            // -------------------------------------------------
            // SEGUNDA TRANSACCIÓN
            // -------------------------------------------------

            Future<Boolean> segundaOperacion =
                    ejecutor.submit(() -> {

                        // Simula una sesión que todavía
                        // conserva el rol ADMINISTRADOR.
                        autenticar(administradorB);

                        try {

                            transacciones.executeWithoutResult(
                                    estado -> {

                                        conexionB.set(
                                                obtenerConexionMysql()
                                        );

                                        segundaPreparada.countDown();

                                        // Intenta desactivar al
                                        // administrador responsable.
                                        //
                                        // Debe esperar por los bloqueos
                                        // de la primera transacción.
                                        usuarioService
                                                .cambiarEstadoUsuario(
                                                        administradorA,
                                                        false,
                                                        administradorB
                                                );
                                    }
                            );

                            // Si llega aquí, la operación
                            // se completó indebidamente.
                            return false;

                        } catch (AccessDeniedException e) {

                            // La operación debe rechazarse
                            // al comprobar los permisos actuales.
                            return true;

                        } finally {

                            SecurityContextHolder.clearContext();
                        }
                    });

            assertTrue(
                    segundaPreparada.await(
                            10,
                            TimeUnit.SECONDS
                    ),
                    "La segunda transacción no quedó preparada"
            );

            assertNotNull(conexionA.get());

            assertNotNull(conexionB.get());

            // Comprueba que realmente sean
            // conexiones independientes.
            assertNotEquals(
                    conexionA.get(),
                    conexionB.get()
            );

            // -------------------------------------------------
            // COMPROBACIÓN DE LA ESPERA REAL
            // -------------------------------------------------

            esperarContencionReal(
                    conexionB.get(),
                    conexionA.get(),
                    segundaOperacion
            );

            // La segunda operación sigue esperando.
            assertFalse(segundaOperacion.isDone());

            // Permite confirmar la primera transacción.
            permitirConfirmacion.countDown();

            // Comprueba que la primera operación termine.
            primeraOperacion.get(
                    30,
                    TimeUnit.SECONDS
            );

            // Comprueba que la segunda sea rechazada
            // después de adquirir los bloqueos.
            assertTrue(
                    segundaOperacion.get(
                            30,
                            TimeUnit.SECONDS
                    ),
                    "La operación con permisos desactualizados "
                            + "debió ser rechazada"
            );

            // -------------------------------------------------
            // VERIFICACIÓN FINAL
            // -------------------------------------------------

            verificarAdministradorOperativo(
                    administradorA
            );

            verificarModificacion(
                    administradorB,
                    modificacion
            );

            System.out.println(
                    "C-02 CONTENCION: "
                            + modificacion
                            + " - OPERACION RECHAZADA CORRECTAMENTE"
            );

        } finally {

            // Libera la primera transacción incluso
            // cuando se produce un error en la prueba.
            permitirConfirmacion.countDown();

            // Solicita la finalización de los hilos.
            ejecutor.shutdownNow();

            // Espera antes de eliminar los usuarios ficticios.
            assertTrue(
                    ejecutor.awaitTermination(
                            60,
                            TimeUnit.SECONDS
                    ),
                    "Los hilos de prueba no finalizaron"
            );
        }
    }

    // =========================================================
    // PRUEBAS DEFINITIVAS DEL C-02
    // =========================================================

    // CC-05:
    // Un administrador pierde su rol mientras su
    // operación espera por un bloqueo real.
    @Test
    void debeRechazarAdministradorQuePierdeRolDuranteEspera()
            throws Exception {

        comprobarContencion(
                Modificacion.CAMBIO_ROL
        );
    }

    // CC-06:
    // Un administrador es desactivado mientras su
    // operación espera por un bloqueo real.
    @Test
    void debeRechazarAdministradorDesactivadoDuranteEspera()
            throws Exception {

        comprobarContencion(
                Modificacion.DESACTIVACION
        );
    }
}