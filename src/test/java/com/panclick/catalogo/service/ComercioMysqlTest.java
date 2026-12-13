package com.panclick.catalogo.service;

import com.panclick.RestauracionMysql;
import com.panclick.catalogo.dto.DatosCatalogo.*;
import com.panclick.catalogo.dto.DatosInventario.*;
import com.panclick.catalogo.dto.DatosPromocion.Configuracion;
import com.panclick.catalogo.model.MovimientoInventario;
import com.panclick.catalogo.repository.MovimientoInventarioRepository;
import com.panclick.security.UsuarioAutenticado;
import com.panclick.usuarios.model.*;
import com.panclick.usuarios.repository.*;
import com.panclick.usuarios.service.ContrasenaService;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.ArgumentMatchers.any;

// Comprueba las operaciones comerciales utilizando MySQL real.
// Verifica persistencia, integridad, reversión y concurrencia.
@SpringBootTest(properties =
        "spring.datasource.url=jdbc:mysql://localhost:3306/panclick_pruebas_restauracion")
@ContextConfiguration(initializers = RestauracionMysql.class)
class ComercioMysqlTest {

    // DEPENDENCIAS

    @Autowired
    AdministracionCatalogoService catalogo;

    @Autowired
    ProductoService publico;

    @Autowired
    PromocionesService promociones;

    @Autowired
    InventarioService inventario;

    @Autowired
    MotorPromociones motor;

    @Autowired
    UsuarioRepository usuarios;

    @Autowired
    RolRepository roles;

    @Autowired
    ContrasenaService claves;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager gestor;

    @Autowired
    EntityManager entidades;

    // Permite provocar un fallo controlado durante
    // la persistencia de un movimiento de inventario.
    @MockitoSpyBean
    MovimientoInventarioRepository movimientos;

    // DATOS DE PRUEBA

    private final String marca =
            "E0709-" + UUID.randomUUID();

    private TransactionTemplate transaccion;

    private Long categoria;
    private Long fiscal;
    private Long producto;
    private Long administrador;
    private Long segundo;

    private final List<Long> actores =
            new ArrayList<>();

    // PREPARACIÓN DEL ESCENARIO

    // Crea registros ficticios independientes para cada prueba.
    // Los confirma para permitir su consulta desde otras conexiones.
    @BeforeEach
    void preparar() {

        // Impedir cualquier ejecución sobre la base principal.
        assertEquals(
                "panclick_pruebas_restauracion",
                jdbc.queryForObject(
                        "SELECT DATABASE()",
                        String.class));

        transaccion = new TransactionTemplate(gestor);
        transaccion.setTimeout(25);

        // Utilizar el mismo aislamiento de las escrituras comerciales.
        transaccion.setIsolationLevel(
                TransactionDefinition.ISOLATION_READ_COMMITTED);

        transaccion.executeWithoutResult(tx -> {

            administrador = crearActor();
            segundo = crearActor();

            autenticar(administrador);

            fiscal = jdbc.queryForObject(
                    """
                    SELECT MIN(id_configuracion_tributaria)
                    FROM productos
                    """,
                    Long.class);

            categoria = catalogo.guardarCategoria(
                    null,
                    new CategoriaDatos(
                            marca,
                            null,
                            true))
                    .idCategoria();

            producto = catalogo.crear(
                    new AltaProducto(
                            datos("Árbol!%_"),
                            BigDecimal.valueOf(4)))
                    .idProducto();
        });
    }

    // DATOS COMERCIALES

    // Construye los datos comunes de los productos ficticios.
    private ProductoDatos datos(String nombre) {

        return new ProductoDatos(
                nombre,
                null,
                BigDecimal.valueOf(500),
                null,
                categoria,
                fiscal,
                BigDecimal.ONE,
                true);
    }

    // CREACIÓN DE ADMINISTRADORES FICTICIOS

    private Long crearActor() {

        Usuario usuario = new Usuario();

        usuario.setNombre("Cuenta");
        usuario.setApellido("Ficticia");

        usuario.setCorreo(
                UUID.randomUUID() + "@example.invalid");

        usuario.setTelefono("3000000000");

        usuario.setHashContrasena(
                claves.generarHash(
                        UUID.randomUUID().toString()));

        usuario.setRol(
                roles.findByNombre("ADMINISTRADOR")
                        .orElseThrow());

        usuario.setEstaActivo(true);
        usuario.setCorreoVerificado(true);
        usuario.setDeclaraMayoriaDeEdad(true);

        LocalDateTime ahora = LocalDateTime.now(
                ZoneId.of("America/Bogota"));

        usuario.setFechaVerificacionCorreo(ahora);
        usuario.setFechaDeclaracionMayoriaEdad(ahora);

        usuario.setMedioDeclaracionMayoriaEdad(
                MedioDeclaracionMayoriaEdad.REGISTRO_WEB);

        Long id = usuarios.saveAndFlush(usuario)
                .getIdUsuario();

        actores.add(id);

        return id;
    }

    // AUTENTICACIÓN DE PRUEBA

    // Establece una sesión independiente en el hilo actual.
    private void autenticar(Long id) {

        var principal = new UsuarioAutenticado(
                id,
                "sesion@example.invalid",
                "ADMINISTRADOR");

        SecurityContextHolder.getContext()
                .setAuthentication(
                        new UsernamePasswordAuthenticationToken(
                                principal,
                                null,
                                principal.getAuthorities()));
    }

    // LIMPIEZA DE REGISTROS FICTICIOS

    // Elimina únicamente los registros creados por la prueba,
    // respetando el orden de las claves foráneas.
    @AfterEach
    void limpiar() {

        SecurityContextHolder.clearContext();

        if (transaccion == null) {
            return;
        }

        assertEquals(
                "panclick_pruebas_restauracion",
                jdbc.queryForObject(
                        "SELECT DATABASE()",
                        String.class));

        transaccion.executeWithoutResult(tx -> {

            if (producto != null) {

                jdbc.update(
                        """
                        DELETE FROM movimientos_inventario
                        WHERE id_producto = ?
                        """,
                        producto);

                jdbc.update(
                        """
                        DELETE FROM productos
                        WHERE id_producto = ?
                        AND id_categoria = ?
                        """,
                        producto,
                        categoria);
            }

            if (categoria != null) {

                jdbc.update(
                        """
                        DELETE FROM categorias
                        WHERE id_categoria = ?
                        AND nombre = ?
                        """,
                        categoria,
                        marca);
            }

            for (Long id : actores) {

                jdbc.update(
                        """
                        DELETE FROM usuarios
                        WHERE id_usuario = ?
                        AND correo LIKE '%@example.invalid'
                        """,
                        id);
            }
        });
    }

    // BÚSQUEDA Y VISIBILIDAD DEL CATÁLOGO

    // Comprueba la búsqueda sin distinguir mayúsculas ni tildes,
    // los comodines literales y la visibilidad de los productos.
    @Test
    void aplicaColacionComodinesYVisibilidad() {

        transaccion.executeWithoutResult(tx -> {

            catalogo.crear(
                    new AltaProducto(
                            datos("ArbolXab"),
                            BigDecimal.ZERO));

            assertEquals(
                    2,
                    publico.consultarProductos(
                            categoria,
                            " arBOL ",
                            "nombre")
                            .size());

            assertEquals(
                    producto,
                    publico.consultarProductos(
                            categoria,
                            "!%_",
                            "menor-precio")
                            .getFirst()
                            .idProducto());

            assertEquals(
                    1,
                    publico.consultarProductos(
                            categoria,
                            "!%_",
                            "mayor-precio")
                            .size());

            assertFalse(
                    publico.consultarProductos(
                            categoria,
                            "Xab",
                            null)
                            .getFirst()
                            .disponible());

            catalogo.guardarCategoria(
                    categoria,
                    new CategoriaDatos(
                            marca,
                            null,
                            false));

            assertTrue(
                    publico.consultarProductos(
                            categoria,
                            "",
                            null)
                            .isEmpty());

            tx.setRollbackOnly();
        });
    }

    // RF-08. Comprueba los registros de la categoría ficticia antes de revertir el escenario.
    @Test
    void altaInactivaRechazadaNoDejaProductoNiMovimiento() {
        transaccion.executeWithoutResult(tx -> {
            catalogo.guardarCategoria(categoria, new CategoriaDatos(marca, null, false));
            var solicitud = new ProductoDatos("Alta rechazada", null, BigDecimal.TEN, null,
                    categoria, fiscal, BigDecimal.ZERO, false);
            assertThrows(IllegalArgumentException.class, () -> catalogo.crear(new AltaProducto(solicitud, BigDecimal.ONE)));
            entidades.flush();
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM productos WHERE id_categoria = ?", Integer.class, categoria));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM movimientos_inventario WHERE id_usuario_responsable = ?",
                    Integer.class, administrador));
            tx.setRollbackOnly();
        });
    }

    // RF-10. La edición conserva el vínculo histórico. La activación posterior falla en otra transacción.
    @Test
    void conservaEdicionInactivaYRechazaActivacion() {
        var inactivo = new ProductoDatos("Edición permitida", null, BigDecimal.valueOf(500), null,
                categoria, fiscal, BigDecimal.ONE, false);
        catalogo.editar(producto, inactivo);
        catalogo.guardarCategoria(categoria, new CategoriaDatos(marca, null, false));
        var edicion = new ProductoDatos("Nombre corregido", null, inactivo.precioDeVenta(), null,
                categoria, fiscal, BigDecimal.ONE, false);
        catalogo.editar(producto, edicion);
        assertThrows(IllegalArgumentException.class, () -> catalogo.editar(producto, datos("Activación rechazada")));
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM productos WHERE id_producto = ? AND id_categoria = ?
                AND esta_activo = 0 AND nombre = ? AND cantidad_disponible = 4
                """, Integer.class, producto, categoria, edicion.nombre()));
    }

    // RF-14. Cambiar el estado solicitado a inactivo tampoco permite asignar un nuevo destino inactivo.
    @Test
    void conservaCategoriaOriginalAnteReasignacionRechazada() {
        transaccion.executeWithoutResult(tx -> {
            Long destino = catalogo.guardarCategoria(null, new CategoriaDatos(marca + "-destino", null, false)).idCategoria();
            var cambio = new ProductoDatos("Reasignación rechazada", null, BigDecimal.valueOf(500), null,
                    destino, fiscal, BigDecimal.ONE, false);
            assertThrows(IllegalArgumentException.class, () -> catalogo.editar(producto, cambio));
            entidades.flush();
            assertEquals(categoria, jdbc.queryForObject("SELECT id_categoria FROM productos WHERE id_producto = ?",
                    Long.class, producto));
            tx.setRollbackOnly();
        });
    }

    // UNICIDAD DE PRODUCTOS

    // MySQL debe impedir nombres equivalentes dentro
    // de la misma categoría, según su colación.
    @Test
    void aplicaUnicidadPorCategoriaConLaColacionDeMysql() {

        assertThrows(
                DataIntegrityViolationException.class,
                () -> catalogo.crear(
                        new AltaProducto(
                                datos("ARBOL!%_"),
                                BigDecimal.ZERO)));
    }

    // REVERSIÓN DE MOVIMIENTOS

    // Verifica que una transacción revertida conserve
    // las existencias y el historial originales.
    @Test
    void conservaSaldoEHistorialAlRevertir() {

        transaccion.executeWithoutResult(tx -> {

            var movimiento = inventario.registrar(
                    new Solicitud(
                            producto,
                            TipoManual.AJUSTE_SALIDA,
                            BigDecimal.valueOf(3),
                            marca));

            assertEquals(
                    1,
                    movimiento.resultante());

            assertTrue(
                    inventario.bajo()
                            .stream()
                            .anyMatch(e ->
                                    e.idProducto().equals(producto)));

            assertEquals(
                    2,
                    inventario.historial(
                            producto, 0, 10)
                            .size());

            tx.setRollbackOnly();
        });

        var original = inventario.historial(
                producto, 0, 10);

        assertEquals(1, original.size());

        assertEquals(
                4,
                original.getFirst().resultante());

        assertEquals(
                4,
                consultarExistencias());
    }

    // INTEGRIDAD TRANSACCIONAL DEL INVENTARIO

    // Provoca un INSERT inválido después de enviar
    // la actualización válida del producto a MySQL.
    @Test
    void falloAlInsertarMovimientoRevierteLaActualizacionYaEnviada() {

        doAnswer(llamada -> {

            entidades.flush();

            assertEquals(
                    5,
                    consultarExistencias());

            MovimientoInventario movimiento =
                    llamada.getArgument(0);

            // Incumplir deliberadamente una restricción CHECK.
            movimiento.setMotivo("");

            entidades.persist(movimiento);
            entidades.flush();

            return movimiento;

        }).when(movimientos)
                .saveAndFlush(any(MovimientoInventario.class));

        var fallo = assertThrows(
                RuntimeException.class,
                () -> inventario.registrar(
                        new Solicitud(
                                producto,
                                TipoManual.ENTRADA,
                                BigDecimal.ONE,
                                marca)));

        SQLException causa = buscarCausaSql(fallo);

        assertNotNull(causa);

        // Código MySQL correspondiente a una restricción CHECK.
        assertEquals(
                3819,
                causa.getErrorCode());

        assertEquals(
                4,
                consultarExistencias());

        assertEquals(
                1,
                inventario.historial(
                        producto, 0, 10)
                        .size());
    }

    // PERSISTENCIA DE PROMOCIONES

    // Comprueba la aplicación de una promoción registrada
    // y su posterior desactivación lógica.
    @Test
    void aplicaLaConfiguracionPersistidaYPermiteSuRetiroLogico() {

        transaccion.executeWithoutResult(tx -> {

            var inicio = LocalDateTime.now(
                    ZoneId.of("America/Bogota"))
                    .minusMinutes(1)
                    .withNano(0);

            var oferta = new Configuracion(
                    marca,
                    null,
                    BigDecimal.valueOf(3),
                    BigDecimal.valueOf(1000),
                    BigDecimal.ONE,
                    inicio,
                    null,
                    true,
                    List.of(producto));

            var registrada = promociones.guardar(
                    null,
                    oferta);

            assertEquals(
                    1500,
                    motor.calcular(
                            Map.of(producto, 4))
                            .total()
                            .intValueExact());

            promociones.guardar(
                    registrada.idPromocion(),
                    new Configuracion(
                            marca,
                            null,
                            oferta.cantidadRequerida(),
                            oferta.precioPromocional(),
                            BigDecimal.ONE,
                            inicio,
                            null,
                            false,
                            List.of(producto)));

            assertEquals(
                    2000,
                    motor.calcular(
                            Map.of(producto, 4))
                            .total()
                            .intValueExact());

            tx.setRollbackOnly();
        });
    }

    // CONCURRENCIA DE OPERACIONES COMERCIALES

    // Comprueba tres escenarios mediante dos conexiones reales.
    // La segunda operación debe esperar mientras existe el bloqueo.
    @ParameterizedTest(name = "Contención comercial: {0}")
    @ValueSource(strings = {
            "EDICION",
            "SALIDA",
            "UNICIDAD"
    })
    void verificaContencionEntreDosOperaciones(
            String escenario) throws Exception {

        boolean edicion = escenario.equals("EDICION");
        boolean unicidad = escenario.equals("UNICIDAD");

        String duplicado =
                "Duplicada-" + UUID.randomUUID();

        var conexionSecundaria =
                new CompletableFuture<Long>();

        var resultado =
                new CompletableFuture<Future<?>>();

        ExecutorService ejecutor =
                Executors.newSingleThreadExecutor();

        try {

            // Mantener abierta la primera transacción
            // mientras se ejecuta la segunda operación.
            transaccion.executeWithoutResult(tx -> {

                if (unicidad) {

                    catalogo.guardarCategoria(
                            null,
                            new CategoriaDatos(
                                    duplicado,
                                    null,
                                    true));

                } else {

                    inventario.registrar(
                            new Solicitud(
                                    producto,
                                    edicion
                                            ? TipoManual.ENTRADA
                                            : TipoManual.AJUSTE_SALIDA,
                                    edicion
                                            ? BigDecimal.ONE
                                            : BigDecimal.valueOf(3),
                                    marca));
                }

                // Enviar las escrituras pendientes a MySQL.
                entidades.flush();

                if (unicidad) {

                    assertEquals(
                            1,
                            jdbc.queryForObject(
                                    """
                                    SELECT COUNT(*)
                                    FROM categorias
                                    WHERE nombre = ?
                                    """,
                                    Integer.class,
                                    duplicado));
                }

                Long titular = consultarConexion();

                System.out.println(
                        "E0709 " + escenario
                                + ": primera conexión = "
                                + titular);

                Future<?> tarea = ejecutor.submit(() -> {

                    try {

                        autenticar(segundo);

                        transaccion.executeWithoutResult(otra -> {

                            Long conexion =
                                    consultarConexion();

                            conexionSecundaria.complete(
                                    conexion);

                            assertNotEquals(
                                    titular,
                                    conexion,
                                    "Las operaciones deben usar conexiones distintas");

                            if (edicion) {

                                assertEquals(
                                        5,
                                        catalogo.editar(
                                                producto,
                                                datos("Nombre modificado"))
                                                .cantidadDisponible());

                            } else if (unicidad) {

                                catalogo.guardarCategoria(
                                        null,
                                        new CategoriaDatos(
                                                duplicado,
                                                null,
                                                true));

                            } else {

                                inventario.registrar(
                                        new Solicitud(
                                                producto,
                                                TipoManual.AJUSTE_SALIDA,
                                                BigDecimal.TWO,
                                                marca));
                            }
                        });

                    } finally {

                        SecurityContextHolder.clearContext();
                    }
                });

                resultado.complete(tarea);

                Long secundaria = conexionSecundaria
                        .orTimeout(5, TimeUnit.SECONDS)
                        .join();

                System.out.println(
                        "E0709 " + escenario
                                + ": segunda conexión = "
                                + secundaria);

                // No confirmar la primera transacción
                // hasta observar una espera real en MySQL.
                esperarContencion(
                        escenario,
                        titular,
                        secundaria,
                        tarea);
            });

            // Verificar el resultado de la segunda operación
            // después de liberar el bloqueo original.
            if (edicion) {

                resultado.join()
                        .get(15, TimeUnit.SECONDS);

            } else {

                ExecutionException fallo = assertThrows(
                        ExecutionException.class,
                        () -> resultado.join()
                                .get(15, TimeUnit.SECONDS));

                if (unicidad) {

                    assertInstanceOf(
                            DataIntegrityViolationException.class,
                            fallo.getCause());

                    SQLException causa =
                            buscarCausaSql(fallo);

                    assertNotNull(causa);

                    // MySQL debe rechazar la clave duplicada.
                    assertEquals(
                            1062,
                            causa.getErrorCode());

                } else {

                    assertInstanceOf(
                            IllegalArgumentException.class,
                            fallo.getCause());
                }
            }

            // Solo una categoría con el nombre solicitado
            // puede permanecer registrada.
            if (unicidad) {

                assertEquals(
                        1,
                        jdbc.queryForObject(
                                """
                                SELECT COUNT(*)
                                FROM categorias
                                WHERE nombre = ?
                                """,
                                Integer.class,
                                duplicado));
            }

            // Verificar el historial final de inventario.
            assertEquals(
                    unicidad ? 1 : 2,
                    inventario.historial(
                            producto, 0, 10)
                            .size());

            int esperado = unicidad
                    ? 4
                    : (edicion ? 5 : 1);

            assertEquals(
                    esperado,
                    consultarExistencias());

            System.out.println(
                    "E0709 " + escenario
                            + ": resultado final correcto");

        } finally {

            // Finalizar el hilo antes de eliminar los datos.
            ejecutor.shutdownNow();

            assertTrue(
                    ejecutor.awaitTermination(
                            25,
                            TimeUnit.SECONDS),
                    "El hilo secundario no terminó");

            if (unicidad) {

                jdbc.update(
                        """
                        DELETE FROM categorias
                        WHERE nombre = ?
                        """,
                        duplicado);
            }
        }
    }

    // DETECCIÓN DE CONTENCIÓN REAL

    // Consulta Performance Schema para identificar las esperas
    // generadas por las operaciones concurrentes.
    private void esperarContencion(
            String escenario,
            Long titular,
            Long secundaria,
            Future<?> tarea) {

        long limite = System.nanoTime()
                + TimeUnit.SECONDS.toNanos(8);

        do {

            // Detectar una excepción anticipada del segundo hilo.
            comprobarTareaPendiente(
                    escenario,
                    tarea);

            // Buscar la relación directa entre la conexión
            // que solicita el bloqueo y la que lo mantiene.
            Integer bloqueos = jdbc.queryForObject(
                    """
                    SELECT COUNT(*)
                    FROM performance_schema.data_lock_waits w
                    JOIN performance_schema.threads a
                        ON a.thread_id = w.requesting_thread_id
                    JOIN performance_schema.threads b
                        ON b.thread_id = w.blocking_thread_id
                    WHERE a.processlist_id = ?
                    AND b.processlist_id = ?
                    """,
                    Integer.class,
                    secundaria,
                    titular);

            if (bloqueos != null && bloqueos > 0) {

                comprobarTareaPendiente(
                        escenario,
                        tarea);

                System.out.println(
                        "E0709 " + escenario
                                + ": contención real detectada");

                return;
            }

            // Las inserciones concurrentes pueden presentar
            // bloqueos sobre el índice único de categorías
            // sin que la consulta anterior identifique al titular.
            if ("UNICIDAD".equals(escenario)
                    && (bloqueos == null || bloqueos == 0)) {

                Integer esperaUnicidad = jdbc.queryForObject(
                        """
                        SELECT COUNT(*)
                        FROM performance_schema.data_locks l
                        JOIN performance_schema.threads t
                            ON t.thread_id = l.thread_id
                        WHERE t.processlist_id = ?
                          AND l.object_schema = DATABASE()
                          AND l.object_name = 'categorias'
                          AND l.index_name = 'uq_categoria_nombre'
                          AND l.lock_type = 'RECORD'
                          AND l.lock_status = 'WAITING'
                        """,
                        Integer.class,
                        secundaria);

                // Confirmar que la segunda operación permanece
                // pendiente sobre el índice único esperado.
                if (esperaUnicidad != null
                        && esperaUnicidad > 0) {

                    comprobarTareaPendiente(
                            escenario,
                            tarea);

                    System.out.println(
                            "E0709 UNICIDAD: espera real detectada "
                                    + "sobre el indice unico de categorias");

                    return;
                }
            }

            // Evitar consultas continuas sin intervalos.
            try {

                Thread.sleep(50);

            } catch (InterruptedException ex) {

                Thread.currentThread().interrupt();

                throw new AssertionError(
                        "La comprobación de contención fue interrumpida",
                        ex);
            }

        } while (System.nanoTime() < limite);

        comprobarTareaPendiente(
                escenario,
                tarea);

        // Mostrar los bloqueos disponibles cuando no se
        // consigue identificar la espera esperada.
        var bloqueosActuales = jdbc.queryForList(
                """
                SELECT
                    t.processlist_id AS conexion,
                    l.object_schema AS esquema,
                    l.object_name AS tabla,
                    l.index_name AS indice,
                    l.lock_type AS tipo,
                    l.lock_mode AS modo,
                    l.lock_status AS estado
                FROM performance_schema.data_locks l
                JOIN performance_schema.threads t
                    ON t.thread_id = l.thread_id
                WHERE t.processlist_id IN (?, ?)
                """,
                titular,
                secundaria);

        System.out.println(
                "E0709 " + escenario
                        + ": bloqueos observados = "
                        + bloqueosActuales);

        fail(
                "No se observó la contención entre las dos conexiones"
                        + ". Escenario: " + escenario
                        + ". Titular: " + titular
                        + ". Secundaria: " + secundaria);
    }

    // DIAGNÓSTICO DEL HILO SECUNDARIO

    // Comprueba que la segunda operación no finalice
    // anticipadamente mientras se mantiene el bloqueo.
    private void comprobarTareaPendiente(
            String escenario,
            Future<?> tarea) {

        if (!tarea.isDone()) {
            return;
        }

        try {

            tarea.get();

        } catch (ExecutionException ex) {

            throw new AssertionError(
                    "La segunda operación terminó anticipadamente"
                            + ". Escenario: " + escenario,
                    ex.getCause());

        } catch (InterruptedException ex) {

            Thread.currentThread().interrupt();

            throw new AssertionError(
                    "Se interrumpió la comprobación del hilo",
                    ex);

        } catch (CancellationException ex) {

            throw new AssertionError(
                    "La segunda operación fue cancelada",
                    ex);
        }

        fail(
                "La segunda operación terminó sin esperar"
                        + ". Escenario: " + escenario);
    }

    // CONSULTAS AUXILIARES

    // Identifica la conexión física utilizada por MySQL.
    private Long consultarConexion() {

        return jdbc.queryForObject(
                "SELECT CONNECTION_ID()",
                Long.class);
    }

    // Consulta las existencias reales del producto ficticio.
    private Integer consultarExistencias() {

        return jdbc.queryForObject(
                """
                SELECT cantidad_disponible
                FROM productos
                WHERE id_producto = ?
                """,
                Integer.class,
                producto);
    }

    // Recupera la excepción SQL original para verificar
    // el código específico de la restricción incumplida.
    private SQLException buscarCausaSql(Throwable fallo) {

        Throwable causa = fallo;

        while (causa != null) {

            if (causa instanceof SQLException sql) {
                return sql;
            }

            causa = causa.getCause();
        }

        return null;
    }
}
