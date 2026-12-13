package com.panclick.usuarios.service;

// Herramientas para manejar fechas.
import java.time.LocalDateTime;
import java.time.ZoneId;

// Herramientas para manejar colecciones e identificadores.
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.ArrayList;

// Herramientas para ejecutar operaciones concurrentes.
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

// Anotaciones de JUnit.
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

// Componentes de Spring.
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.jdbc.core.JdbcTemplate;

// Componentes para controlar transacciones independientes.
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

// Comprueba la administración concurrente de usuarios.
//
// Utiliza exclusivamente la base de datos de restauración.
//
// Cada operación administrativa se ejecuta mediante
// el servicio real de Panclick y una transacción independiente.
//
// No utiliza una transacción general para toda la prueba,
// porque los hilos necesitan observar cambios confirmados.
@SpringBootTest(
        properties = "spring.datasource.url=jdbc:mysql://localhost:3306/panclick_pruebas_restauracion"
)
@ContextConfiguration(
        initializers = RestauracionMysql.class
)
class AdministracionUsuariosMysqlTest {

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

    // Conserva los identificadores de las cuentas ficticias.
    private final List<Long> usuariosCreados =
            new ArrayList<>();

    // Conserva las cantidades originales de la restauración.
    private Map<String, Object> estadoInicial;

    // Identificador exclusivo para cada ejecución de prueba.
    private String marcaPrueba;

    // Hash utilizado únicamente por las cuentas ficticias.
    private String hashPrueba;

    // Zona horaria oficial de Panclick.
    private static final ZoneId ZONA_HORARIA =
            ZoneId.of("America/Bogota");

    // Representa las operaciones administrativas disponibles.
    private enum Operacion {

        DESACTIVAR,

        CAMBIAR_ROL
    }

    // Representa el resultado de una operación concurrente.
    private enum Resultado {

        COMPLETADA,

        RECHAZADA
    }

    // =========================================================
    // PREPARACIÓN Y LIMPIEZA
    // =========================================================

    // Prepara el entorno antes de cada prueba.
    @BeforeEach
    void preparar() {

        SecurityContextHolder.clearContext();

        usuariosCreados.clear();

        // Comprueba que se utilice exclusivamente
        // la base de datos de restauración.
        verificarEsquema();

        // Conserva las cantidades originales.
        estadoInicial = consultarConteos();

        // Genera una marca exclusiva para identificar
        // las cuentas creadas durante esta prueba.
        marcaPrueba = "c02-" + UUID.randomUUID();

        // Genera una contraseña ficticia y almacena su hash.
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

        // Establece un tiempo máximo para las transacciones.
        transacciones.setTimeout(15);
    }

    // Elimina exclusivamente los registros ficticios
    // creados durante la ejecución de la prueba.
    @AfterEach
    void limpiar() {

        SecurityContextHolder.clearContext();

        verificarEsquema();

        if (marcaPrueba != null && transacciones != null) {

            transacciones.executeWithoutResult(estado -> {

                // Elimina posibles referencias entre las cuentas
                // ficticias generadas por las asignaciones de rol.
                jdbc.update(
                        """
                        UPDATE usuarios
                        SET id_usuario_que_asigna_rol = NULL
                        WHERE correo LIKE ?
                        """,
                        marcaPrueba + "-%@example.invalid"
                );

                // Elimina únicamente las cuentas identificadas
                // mediante la marca exclusiva de esta prueba.
                jdbc.update(
                        """
                        DELETE FROM usuarios
                        WHERE correo LIKE ?
                        """,
                        marcaPrueba + "-%@example.invalid"
                );
            });
        }

        // Comprueba que la restauración conserve
        // las cantidades originales de sus registros.
        if (estadoInicial != null) {

            assertEquals(
                    estadoInicial,
                    consultarConteos(),
                    "La restauración debe conservar sus cantidades iniciales"
            );

            System.out.println(
                    "C-02: integridad de la restauración comprobada"
            );
        }
    }

    // Comprueba el nombre del esquema conectado.
    private void verificarEsquema() {

        assertEquals(
                "panclick_pruebas_restauracion",
                jdbc.queryForObject(
                        "SELECT DATABASE()",
                        String.class
                ),
                "La prueba solo puede ejecutarse sobre la restauración"
        );
    }

    // Consulta las cantidades de los registros relacionados.
    // No recupera contraseñas, contactos ni valores de tokens.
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
    // CREACIÓN DE USUARIOS FICTICIOS
    // =========================================================

    // Crea un administrador ficticio dentro de una
    // transacción independiente que se confirma al finalizar.
    private Long crearAdministradorFicticio() {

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

            // Guarda el administrador ficticio.
            return usuarioRepository
                    .saveAndFlush(usuario)
                    .getIdUsuario();
        });

        assertNotNull(identificador);

        usuariosCreados.add(identificador);

        return identificador;
    }

    // Obtiene el identificador del rol VENDEDOR.
    private Long consultarRolVendedor() {

        return rolRepository
                .findByNombre("VENDEDOR")
                .orElseThrow()
                .getIdRol();
    }

    // =========================================================
    // AUTENTICACIÓN DE LOS HILOS
    // =========================================================

    // Cada hilo necesita su propia autenticación,
    // porque Spring Security mantiene un contexto por hilo.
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
    // OPERACIONES ADMINISTRATIVAS CONCURRENTES
    // =========================================================

    // Ejecuta una operación utilizando el servicio real.
    private Resultado ejecutarOperacion(
            Long responsable,
            Long objetivo,
            Long rolVendedor,
            Operacion operacion) {

        autenticar(responsable);

        try {

            // Cada método del servicio inicia su propia
            // transacción administrativa.
            switch (operacion) {

                case DESACTIVAR ->
                        usuarioService.cambiarEstadoUsuario(
                                objetivo,
                                false,
                                responsable
                        );

                case CAMBIAR_ROL ->
                        usuarioService.asignarRol(
                                objetivo,
                                rolVendedor,
                                responsable
                        );
            }

            return Resultado.COMPLETADA;

        } catch (AccessDeniedException excepcion) {

            // La operación debe rechazarse si el responsable
            // perdió sus permisos administrativos.
            return Resultado.RECHAZADA;

        } finally {

            SecurityContextHolder.clearContext();
        }
    }

    // Prepara una operación y espera la señal de inicio.
    private Resultado ejecutarDesdeHilo(
            CountDownLatch preparados,
            CountDownLatch inicio,
            Long responsable,
            Long objetivo,
            Long rolVendedor,
            Operacion operacion) throws InterruptedException {

        // Informa que el hilo está preparado.
        preparados.countDown();

        // Espera hasta que ambos hilos puedan comenzar.
        if (!inicio.await(10, TimeUnit.SECONDS)) {

            throw new IllegalStateException(
                    "No se recibió la señal de inicio"
            );
        }

        return ejecutarOperacion(
                responsable,
                objetivo,
                rolVendedor,
                operacion
        );
    }

    // Ejecuta dos operaciones administrativas enfrentadas.
    private void comprobarOperacionesConcurrentes(
            Operacion primeraOperacion,
            Operacion segundaOperacion) throws Exception {

        // Crea dos administradores ficticios confirmados.
        Long administradorA =
                crearAdministradorFicticio();

        Long administradorB =
                crearAdministradorFicticio();

        Long rolVendedor = consultarRolVendedor();

        // Comprueba que ambos administradores estén operativos.
        assertEquals(
                2L,
                contarAdministradoresOperativos(
                        administradorA,
                        administradorB
                )
        );

        // Permite coordinar el inicio de ambos hilos.
        CountDownLatch preparados =
                new CountDownLatch(2);

        CountDownLatch inicio =
                new CountDownLatch(1);

        // Crea dos hilos independientes.
        ExecutorService ejecutor =
                Executors.newFixedThreadPool(2);

        try {

            // El administrador A modifica al administrador B.
            Future<Resultado> primera =
                    ejecutor.submit(() ->
                            ejecutarDesdeHilo(
                                    preparados,
                                    inicio,
                                    administradorA,
                                    administradorB,
                                    rolVendedor,
                                    primeraOperacion
                            )
                    );

            // El administrador B modifica al administrador A.
            Future<Resultado> segunda =
                    ejecutor.submit(() ->
                            ejecutarDesdeHilo(
                                    preparados,
                                    inicio,
                                    administradorB,
                                    administradorA,
                                    rolVendedor,
                                    segundaOperacion
                            )
                    );

            // Comprueba que ambos hilos estén preparados.
            assertTrue(
                    preparados.await(
                            10,
                            TimeUnit.SECONDS
                    ),
                    "Los hilos no estuvieron preparados a tiempo"
            );

            // Autoriza el inicio de ambas operaciones.
            inicio.countDown();

            // Espera los resultados con un límite de tiempo.
            Resultado resultadoA =
                    primera.get(
                            30,
                            TimeUnit.SECONDS
                    );

            Resultado resultadoB =
                    segunda.get(
                            30,
                            TimeUnit.SECONDS
                    );

            List<Resultado> resultados =
                    List.of(resultadoA, resultadoB);

            // Exactamente una operación debe completarse.
            assertEquals(
                    1L,
                    resultados.stream()
                            .filter(resultado ->
                                    resultado == Resultado.COMPLETADA)
                            .count()
            );

            // Exactamente una operación debe rechazarse.
            assertEquals(
                    1L,
                    resultados.stream()
                            .filter(resultado ->
                                    resultado == Resultado.RECHAZADA)
                            .count()
            );

            // Comprueba directamente en MySQL que
            // uno de los dos administradores siga operativo.
            assertEquals(
                    1L,
                    contarAdministradoresOperativos(
                            administradorA,
                            administradorB
                    ),
                    "Debe conservarse un administrador operativo"
            );

            System.out.println(
                    "C-02: "
                            + primeraOperacion
                            + " contra "
                            + segundaOperacion
                            + " — "
                            + resultadoA
                            + " / "
                            + resultadoB
            );

        } finally {

            // Libera cualquier hilo que siga esperando.
            inicio.countDown();

            // Solicita la finalización del ejecutor.
            ejecutor.shutdownNow();

            // Comprueba que los hilos hayan terminado
            // antes de limpiar los usuarios ficticios.
            assertTrue(
                    ejecutor.awaitTermination(
                            30,
                            TimeUnit.SECONDS
                    ),
                    "Los hilos de prueba no finalizaron"
            );
        }
    }

    // Consulta cuántos administradores ficticios
    // continúan activos y con correo verificado.
    private long contarAdministradoresOperativos(
            Long administradorA,
            Long administradorB) {

        Long cantidad = jdbc.queryForObject(
                """
                SELECT COUNT(*)
                FROM usuarios u
                INNER JOIN roles r
                    ON u.id_rol = r.id_rol
                WHERE u.id_usuario IN (?, ?)
                  AND r.nombre = 'ADMINISTRADOR'
                  AND u.esta_activo = TRUE
                  AND u.correo_verificado = TRUE
                """,
                Long.class,
                administradorA,
                administradorB
        );

        assertNotNull(cantidad);

        return cantidad;
    }

    // =========================================================
    // PRUEBAS DE CONCURRENCIA REAL
    // =========================================================

    // CC-01:
    // Dos administradores intentan desactivarse mutuamente.
    @Test
    void debeConservarAdministradorAnteDesactivacionesConcurrentes()
            throws Exception {

        comprobarOperacionesConcurrentes(
                Operacion.DESACTIVAR,
                Operacion.DESACTIVAR
        );
    }

    // CC-02:
    // Dos administradores intentan quitarse mutuamente
    // el rol administrativo.
    @Test
    void debeConservarAdministradorAnteCambiosDeRolConcurrentes()
            throws Exception {

        comprobarOperacionesConcurrentes(
                Operacion.CAMBIAR_ROL,
                Operacion.CAMBIAR_ROL
        );
    }

    // CC-03:
    // Un administrador intenta desactivar al otro,
    // mientras el segundo intenta modificar su rol.
    @Test
    void debeConservarAdministradorAnteOperacionesMixtas()
            throws Exception {

        comprobarOperacionesConcurrentes(
                Operacion.DESACTIVAR,
                Operacion.CAMBIAR_ROL
        );
    }

    // CC-04:
    // Comprueba que una sesión administrativa desactualizada
    // no pueda realizar operaciones después de que otra
    // transacción haya modificado sus permisos.
    @Test
    void debeRechazarSesionAdministrativaDesactualizada() {

        Long administradorA =
                crearAdministradorFicticio();

        Long administradorB =
                crearAdministradorFicticio();

        Long rolVendedor = consultarRolVendedor();

        // El administrador A cambia el rol del administrador B.
        Resultado primero = ejecutarOperacion(
                administradorA,
                administradorB,
                rolVendedor,
                Operacion.CAMBIAR_ROL
        );

        assertEquals(
                Resultado.COMPLETADA,
                primero
        );

        // Simula que B conserva una sesión con su rol anterior.
        Resultado segundo = ejecutarOperacion(
                administradorB,
                administradorA,
                rolVendedor,
                Operacion.DESACTIVAR
        );

        // El servicio debe consultar los permisos actuales
        // y rechazar la operación.
        assertEquals(
                Resultado.RECHAZADA,
                segundo
        );

        assertEquals(
                1L,
                contarAdministradoresOperativos(
                        administradorA,
                        administradorB
                )
        );

        // Comprueba específicamente que A siga activo.
        Boolean activo = jdbc.queryForObject(
                """
                SELECT esta_activo
                FROM usuarios
                WHERE id_usuario = ?
                """,
                Boolean.class,
                administradorA
        );

        assertEquals(Boolean.TRUE, activo);
    }
}