package com.panclick.carrito.service;

import com.panclick.RestauracionMysql;
import com.panclick.carrito.dto.DatosCarrito.Cantidad;
import com.panclick.security.UsuarioAutenticado;
import com.panclick.usuarios.model.*;
import com.panclick.usuarios.repository.*;
import com.panclick.usuarios.service.ContrasenaService;
import com.panclick.usuarios.service.RecursoNoEncontradoException;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

// Usa clientes ficticios y un producto existente de solo lectura. RestauracionMysql valida la conexión antes de JPA.
@SpringBootTest(properties="spring.datasource.url=jdbc:mysql://localhost:3306/panclick_pruebas_restauracion")
@ContextConfiguration(initializers=RestauracionMysql.class)
class CarritoMysqlTest {
    @Autowired private JdbcTemplate jdbc;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private RolRepository roles;
    @Autowired private ContrasenaService claves;
    @Autowired private CarritoService servicio;
    @Autowired private PlatformTransactionManager gestor;
    private final List<Long> propios = new ArrayList<>();
    private final Cantidad una = new Cantidad(BigDecimal.ONE);
    private TransactionTemplate tx;
    private long cliente, otro, producto;
    private int saldo, movimientos;

    @BeforeEach
    void preparar() {
        assertEquals("panclick_pruebas_restauracion",jdbc.queryForObject("SELECT DATABASE()",String.class));
        tx = new TransactionTemplate(gestor);
        tx.setTimeout(25);
        producto = jdbc.queryForObject("""
                SELECT MIN(p.id_producto) FROM productos p JOIN categorias c USING(id_categoria)
                WHERE p.esta_activo AND c.activa AND p.cantidad_disponible >= 3
                """,Long.class);
        saldo = stock();
        movimientos = movimientos();
        tx.executeWithoutResult(estado -> {
            cliente = crearCliente();
            otro = crearCliente();
        });
        autenticar(cliente);
    }

    private long crearCliente() {
        var u = new Usuario();
        u.setNombre("Carrito");
        u.setApellido("Prueba");
        u.setCorreo(UUID.randomUUID() + "@example.invalid");
        u.setTelefono("3000000000");
        u.setHashContrasena(claves.generarHash(UUID.randomUUID().toString()));
        u.setRol(roles.findByNombre("CLIENTE").orElseThrow());
        u.setEstaActivo(true);
        u.setCorreoVerificado(true);
        u.setDeclaraMayoriaDeEdad(true);
        var ahora = LocalDateTime.now(ZoneId.of("America/Bogota"));
        u.setFechaVerificacionCorreo(ahora);
        u.setFechaDeclaracionMayoriaEdad(ahora);
        u.setMedioDeclaracionMayoriaEdad(MedioDeclaracionMayoriaEdad.REGISTRO_WEB);
        long id = usuarios.saveAndFlush(u).getIdUsuario();
        propios.add(id);
        return id;
    }

    private void autenticar(long id) {
        var sesion = new UsuarioAutenticado(id,"carrito@example.invalid","CLIENTE");
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(sesion,null,sesion.getAuthorities()));
    }

    private int stock() {
        return jdbc.queryForObject("SELECT cantidad_disponible FROM productos WHERE id_producto=?",Integer.class,producto);
    }

    private int movimientos() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM movimientos_inventario WHERE id_producto=?",Integer.class,producto);
    }

    // Limpieza por PK exclusiva de cada prueba, en orden de las referencias. Verifica que no se reservó inventario.
    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
        if (tx == null || propios.isEmpty()) return;
        tx.executeWithoutResult(estado -> {
            for (long id : propios) {
                jdbc.update("DELETE d FROM detalle_del_carrito d JOIN carritos c USING(id_carrito) WHERE c.id_usuario=?",id);
                jdbc.update("DELETE FROM carritos WHERE id_usuario=?",id);
                jdbc.update("DELETE FROM usuarios WHERE id_usuario=? AND correo LIKE '%@example.invalid'",id);
                assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM usuarios WHERE id_usuario=?",Integer.class,id));
            }
        });
        assertEquals(saldo,stock());
        assertEquals(movimientos,movimientos());
    }

    // La segunda sesión no puede ver, actualizar, retirar ni vaciar la línea del primer cliente.
    @Test
    void limitaLasMutacionesAlPropietarioYRevalidaLaCuenta() {
        servicio.agregar(producto,una);
        autenticar(otro);
        assertTrue(servicio.consultar().articulos().isEmpty());
        assertThrows(RecursoNoEncontradoException.class,() -> servicio.modificar(producto,una));
        assertThrows(RecursoNoEncontradoException.class,() -> servicio.eliminar(producto));
        servicio.vaciar();
        autenticar(cliente);
        assertEquals(1,servicio.consultar().articulos().getFirst().cantidad());
        jdbc.update("UPDATE usuarios SET esta_activo=false WHERE id_usuario=?",cliente);
        assertThrows(AccessDeniedException.class,() -> servicio.vaciar());
        assertThrows(AccessDeniedException.class,servicio::consultar);
    }

    // Al revertir después de insertar cabecera y detalle, no puede quedar ninguna fila parcial.
    @Test
    void revierteAltaCompletaYVaciaSinPerderLaCabecera() {
        tx.executeWithoutResult(estado -> {
            assertEquals(1,servicio.agregar(producto,una).articulos().size());
            estado.setRollbackOnly();
        });
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM carritos WHERE id_usuario=?",Integer.class,cliente));
        servicio.agregar(producto,una);
        servicio.modificar(producto,new Cantidad(BigDecimal.TWO));
        assertEquals(2,servicio.consultar().articulos().getFirst().cantidad());
        servicio.eliminar(producto);
        assertTrue(servicio.consultar().articulos().isEmpty());
        servicio.agregar(producto,una);
        servicio.vaciar();
        assertTrue(servicio.consultar().articulos().isEmpty());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM carritos WHERE usuario_con_carrito_activo=?",Integer.class,cliente));
    }

    // Dos transacciones compiten por el mismo cliente. Se observa la espera antes de permitir el commit.
    @ParameterizedTest
    @ValueSource(booleans={false,true})
    void serializaCreacionYAcumulacion(boolean yaExistia) throws Exception {
        if (yaExistia) servicio.agregar(producto,una);
        var conexion = new CompletableFuture<Long>();
        var ejecutor = Executors.newSingleThreadExecutor();
        try {
            Future<?> segunda = tx.execute(estado -> {
                servicio.agregar(producto,una);
                long titular = jdbc.queryForObject("SELECT CONNECTION_ID()",Long.class);
                var futuro = ejecutor.submit(() -> {
                    try {
                        autenticar(cliente);
                        tx.executeWithoutResult(t -> {
                            conexion.complete(jdbc.queryForObject("SELECT CONNECTION_ID()",Long.class));
                            servicio.agregar(producto,una);
                        });
                    } finally {
                        SecurityContextHolder.clearContext();
                    }
                });
                long solicitante = conexion.orTimeout(5,TimeUnit.SECONDS).join();
                long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
                do {
                    if (jdbc.queryForObject("""
                            SELECT COUNT(*) FROM performance_schema.data_lock_waits w
                            JOIN performance_schema.threads a ON a.thread_id=w.requesting_thread_id
                            JOIN performance_schema.threads b ON b.thread_id=w.blocking_thread_id
                            WHERE a.processlist_id=? AND b.processlist_id=?
                            """,Integer.class,solicitante,titular) > 0) return futuro;
                } while (System.nanoTime() < limite);
                throw new AssertionError("No se observó la espera entre las dos conexiones");
            });
            segunda.get(15,TimeUnit.SECONDS);
            var filas = servicio.consultar().articulos();
            assertEquals(1,filas.size());
            assertEquals(yaExistia ? 3 : 2,filas.getFirst().cantidad());
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM carritos WHERE id_usuario=?",Integer.class,cliente));
        } finally {
            ejecutor.shutdownNow();
            assertTrue(ejecutor.awaitTermination(25,TimeUnit.SECONDS));
        }
    }
}
