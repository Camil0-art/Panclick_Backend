package com.panclick.usuarios.service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;
import java.util.Map;
import javax.sql.DataSource;
import jakarta.persistence.EntityManager;
import org.springframework.test.context.transaction.BeforeTransaction;
import org.springframework.test.context.transaction.AfterTransaction;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import com.panclick.security.UsuarioAutenticado;
import com.panclick.usuarios.model.Usuario;
import com.panclick.usuarios.model.MedioDeclaracionMayoriaEdad;
import com.panclick.usuarios.repository.UsuarioRepository;
import com.panclick.usuarios.repository.RolRepository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.usuarios.dto.*;
import com.panclick.usuarios.repository.RecuperacionContrasenaRepository;

import static org.junit.jupiter.api.Assertions.*;

// Prueba de integración del proceso de recuperación de contraseña.
// Utiliza exclusivamente la base de datos de restauración.
// Los cambios realizados dentro de la transacción se revierten al finalizar.
@SpringBootTest(properties = "spring.datasource.url=jdbc:mysql://localhost:3306/panclick_pruebas_restauracion")
@org.springframework.test.context.ContextConfiguration(initializers = com.panclick.RestauracionMysql.class)
@Transactional
class RecuperacionMysqlTest {

    // Permite ejecutar consultas SQL directamente sobre MySQL.
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired private DataSource conexiones;
    @Autowired private EntityManager entidades;
    @Autowired private AutorizacionTratamientoService autorizaciones;
    @Autowired private UsuarioRepository cuentas;
    @Autowired private RolRepository roles;
    @Autowired private ContrasenaService contrasenas;
    private Map<String, Object> estadoInicial;

    // Compara agregados y marcas sin leer contactos ni valores de tokens.
    private Map<String, Object> conteos() {
        return jdbc.queryForMap("""
                SELECT (SELECT COUNT(*) FROM usuarios) AS usuarios, (SELECT COUNT(*) FROM roles) AS roles,
                  (SELECT COUNT(*) FROM politicas_privacidad) AS politicas,
                  (SELECT COUNT(*) FROM autorizaciones_tratamiento) AS autorizaciones,
                  (SELECT COUNT(*) FROM verificaciones_correo) AS verificaciones,
                  (SELECT COUNT(*) FROM recuperacion_contrasena) AS recuperaciones,
                  (SELECT COUNT(*) FROM usuarios WHERE correo LIKE '%@example.invalid') AS usuarios_prueba,
                  (SELECT COUNT(*) FROM politicas_privacidad WHERE version LIKE 'TEST-%' OR version LIKE 'E06-%') AS politicas_prueba
                """);
    }

    @BeforeTransaction
    void registrarEstadoInicial() {
        assertEquals("panclick_pruebas_restauracion", jdbc.queryForObject("SELECT DATABASE()", String.class));
        estadoInicial = conteos();
        System.out.println("Restauración antes de la prueba " + estadoInicial);
    }

    @AfterTransaction
    void verificarRollback() {
        SecurityContextHolder.clearContext();
        assertEquals("panclick_pruebas_restauracion", jdbc.queryForObject("SELECT DATABASE()", String.class));
        assertEquals(estadoInicial, conteos(), "La restauración debe recuperar sus cantidades iniciales");
    }

    private void autenticar(Long id, String rol) {
        var principal = new UsuarioAutenticado(id, "sesion@example.invalid", rol);
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities()));
    }

    // El administrador de prueba existe únicamente dentro de la transacción que se revierte.
    private Usuario crearAdministradorFicticio() {
        var usuario = new Usuario();
        usuario.setNombre("Cuenta");
        usuario.setApellido("Prueba");
        usuario.setCorreo("e06-" + UUID.randomUUID() + "@example.invalid");
        usuario.setTelefono("3000000000");
        usuario.setRol(roles.findByNombre("ADMINISTRADOR").orElseThrow());
        usuario.setHashContrasena(contrasenas.generarHash(UUID.randomUUID().toString()));
        usuario.setCorreoVerificado(true);
        usuario.setFechaVerificacionCorreo(LocalDateTime.now(ZoneId.of("America/Bogota")));
        usuario.setDeclaraMayoriaDeEdad(true);
        usuario.setFechaDeclaracionMayoriaEdad(usuario.getFechaVerificacionCorreo());
        usuario.setMedioDeclaracionMayoriaEdad(MedioDeclaracionMayoriaEdad.REGISTRO_WEB);
        return cuentas.saveAndFlush(usuario);
    }

    // Servicio encargado de consultar las políticas de privacidad.
    @Autowired
    private PoliticaPrivacidadService politicas;

    // Servicio encargado del registro y gestión de usuarios.
    @Autowired
    private UsuarioService usuarios;

    // Servicio encargado de verificar los correos electrónicos.
    @Autowired
    private VerificacionCorreoService verificaciones;

    // Servicio encargado de la recuperación de contraseñas.
    @Autowired
    private RecuperacionContrasenaService recuperacion;

    // Repositorio encargado de consultar y consumir los tokens.
    @Autowired
    private RecuperacionContrasenaRepository tokens;

    // Servicio encargado de generar y calcular el hash de los tokens.
    @Autowired
    private TokenService generador;

    // Servicio encargado de autenticar a los usuarios.
    @Autowired
    private AutenticacionService autenticacion;

    // Prepara una política de privacidad válida para la prueba.
    // Si existe una política vigente, utiliza la existente.
    // Si no existe, crea una política ficticia dentro de la transacción.
    private Long prepararPoliticaPrivacidad() {

        // Utilizar la zona horaria oficial del proyecto.
        LocalDateTime ahora = LocalDateTime.now(
                ZoneId.of("America/Bogota"));

        // Consultar la cantidad de políticas publicadas y vigentes.
        Long cantidad = jdbc.queryForObject(
                """
                SELECT COUNT(*)
                FROM politicas_privacidad
                WHERE estado_actual = 'PUBLICADA'
                  AND fecha_publicacion <= ?
                  AND fecha_inicio_vigencia <= ?
                  AND (
                      fecha_fin_vigencia IS NULL
                      OR fecha_fin_vigencia > ?
                  )
                """,
                Long.class,
                ahora,
                ahora,
                ahora
        );

        // Comprobar que la consulta haya devuelto un resultado.
        assertNotNull(cantidad);

        // El sistema no debe tener varias políticas vigentes simultáneamente.
        assertTrue(
                cantidad <= 1,
                "Existe más de una política de privacidad vigente"
        );

        // Si existe una política vigente, utilizar su identificador.
        if (cantidad == 1) {
            return politicas.consultarPoliticaVigente().idPolitica();
        }

        // Obtener el identificador de un administrador existente.
        // Se utiliza únicamente como responsable del registro ficticio.
        Long idAdministrador = jdbc.queryForObject(
                """
                SELECT u.id_usuario
                FROM usuarios u
                INNER JOIN roles r
                    ON u.id_rol = r.id_rol
                WHERE r.nombre = 'ADMINISTRADOR'
                ORDER BY u.id_usuario
                LIMIT 1
                """,
                Long.class
        );

        // Comprobar que exista un administrador de referencia.
        assertNotNull(
                idAdministrador,
                "No existe un administrador para preparar la política de prueba"
        );

        // Generar una versión ficticia única de máximo 20 caracteres.
        String version = "TEST-" + UUID.randomUUID()
                .toString()
                .replace("-", "")
                .substring(0, 15);

        // Establecer una fecha anterior al momento actual
        // para garantizar que la política esté vigente.
        LocalDateTime inicioVigencia = ahora.minusMinutes(1);

        // Insertar una política exclusivamente para la prueba automatizada.
        // Este documento no corresponde a la política oficial de Panclick.
        int filasInsertadas = jdbc.update(
                """
                INSERT INTO politicas_privacidad (
                    version,
                    titulo,
                    contenido,
                    fecha_publicacion,
                    fecha_inicio_vigencia,
                    fecha_fin_vigencia,
                    estado_actual,
                    id_usuario_responsable
                )
                VALUES (?, ?, ?, ?, ?, NULL, 'PUBLICADA', ?)
                """,
                version,
                "Política ficticia de pruebas",
                "Documento exclusivo para pruebas automatizadas de Panclick.",
                inicioVigencia,
                inicioVigencia,
                idAdministrador
        );

        // Comprobar que se haya registrado exactamente una política.
        assertEquals(1, filasInsertadas);

        // Consultar la política mediante el servicio real de la aplicación.
        var politica = politicas.consultarPoliticaVigente();

        // Verificar que el servicio reconozca la política creada.
        assertNotNull(politica);
        assertEquals(version, politica.version());
        assertNotNull(politica.idPolitica());

        // Retornar el identificador requerido para registrar al usuario.
        return politica.idPolitica();
    }

    @Test
    void conservarHistorialAlRevocarYVolverAAutorizar() {
        Long politica = prepararPoliticaPrivacidad();
        String clave = UUID.randomUUID().toString();
        Long titular = null;
        for (int i = 0; i < 2; i++) {
            var cuenta = usuarios.registrarUsuario(new RegistroUsuarioDTO("Cuenta", "Prueba",
                    "e06-" + UUID.randomUUID() + "@example.invalid", "3000000000", clave, clave, true, true, politica));
            verificaciones.verificarCorreo(cuenta.tokenVerificacion());
            titular = cuenta.usuario().idUsuario();
        }
        // Ambos registros comparten celular. Sólo se trabaja con el historial del segundo titular.
        autenticar(titular, "CLIENTE");
        var inicial = autorizaciones.historial(titular, 0, 20).getFirst();
        assertEquals("REGISTRO_WEB", inicial.medioAutorizacion().name());
        autorizaciones.revocarAutorizacion(inicial.idAutorizacion(), titular, "Solicitud ficticia");
        entidades.clear();
        autorizaciones.actualizarAutorizacion(titular, politica, true);
        entidades.flush();
        entidades.clear();
        var historial = autorizaciones.historial(titular, 0, 20);
        assertEquals(2, historial.size());
        assertEquals("ACTUALIZACION_WEB", historial.getFirst().medioAutorizacion().name());
        assertNull(historial.getFirst().fechaRevocacion());
        var anterior = historial.getLast();
        assertEquals(inicial.idAutorizacion(), anterior.idAutorizacion());
        assertEquals(inicial.textoAutorizacion(), anterior.textoAutorizacion());
        assertEquals(inicial.fechaAutorizacion(), anterior.fechaAutorizacion());
        assertFalse(anterior.fechaRevocacion().isBefore(anterior.fechaAutorizacion()));
        assertEquals("Solicitud ficticia", anterior.motivoRevocacion());
        assertEquals(titular, anterior.idResponsableRevocacion());
        Long actor = titular;
        assertThrows(ConflictoPrivacidadException.class, () ->
                autorizaciones.revocarAutorizacion(anterior.idAutorizacion(), actor, "Segundo intento"));
        assertEquals("Solicitud ficticia", jdbc.queryForObject(
                "SELECT motivo_revocacion FROM autorizaciones_tratamiento WHERE id_autorizacion=?", String.class,
                anterior.idAutorizacion()));
    }

    @Test
    void gestionarVersionFicticiaConRollback() {
        autenticar(crearAdministradorFicticio().getIdUsuario(), "ADMINISTRADOR");
        var borrador = politicas.crearBorrador(new BorradorPoliticaDTO(
                "E06-" + UUID.randomUUID().toString().substring(0, 12), "Ensayo local", "Texto ficticio de prueba"));
        var inicio = LocalDateTime.now(ZoneId.of("America/Bogota")).plusDays(1).withNano(0);
        var fin = inicio.plusDays(1);
        var publicacion = new PublicarPoliticaDTO(true, inicio, fin);
        Long cruces = jdbc.queryForObject("""
                SELECT COUNT(*) FROM politicas_privacidad WHERE estado_actual='PUBLICADA'
                  AND fecha_inicio_vigencia < ? AND (fecha_fin_vigencia IS NULL OR fecha_fin_vigencia > ?)
                """, Long.class, fin, inicio);
        if (cruces > 0) {
            assertThrows(IllegalStateException.class, () -> politicas.publicar(borrador.idPolitica(), publicacion));
        } else {
            politicas.publicar(borrador.idPolitica(), publicacion);
            entidades.flush();
            entidades.clear();
            assertEquals("PUBLICADA", politicas.consultarPorId(borrador.idPolitica()).estadoActual());
            politicas.retirar(borrador.idPolitica());
            entidades.flush();
            entidades.clear();
            var historica = politicas.consultarPorId(borrador.idPolitica());
            assertEquals("RETIRADA", historica.estadoActual());
            assertEquals(borrador.contenido(), historica.contenido());
        }
    }

    @Test
    void dosConexionesNoPuedenTomarElBloqueoDePublicacion() throws Exception {
        roles.bloquearPublicaciones().orElseThrow();
        // NOWAIT comprueba el bloqueo real sin sleeps ni dependencia de la velocidad del equipo.
        try (var segunda = conexiones.getConnection(); var consulta = segunda.createStatement()) {
            segunda.setAutoCommit(false);
            try {
                try (var esquema = consulta.executeQuery("SELECT DATABASE()")) {
                    assertTrue(esquema.next());
                    assertEquals("panclick_pruebas_restauracion", esquema.getString(1));
                }
                var conflicto = assertThrows(java.sql.SQLException.class, () -> consulta.executeQuery(
                        "SELECT id_rol FROM roles WHERE nombre='ADMINISTRADOR' FOR UPDATE NOWAIT"));
                assertEquals(3572, conflicto.getErrorCode());
            } finally {
                segunda.rollback();
            }
        }
    }

    // CP-BD-02.
    // Verifica el registro, la recuperación de contraseña,
    // la sustitución de tokens, la expiración y el uso único.
    @Test
    void recuperarCuentaFicticia() {

        // 1. Verificar que la prueba se ejecute exclusivamente
        // sobre la base de datos de restauración.
        assertEquals(
                "panclick_pruebas_restauracion",
                jdbc.queryForObject(
                        "SELECT DATABASE()",
                        String.class
                )
        );

        // 2. Preparar una política de privacidad vigente.
        Long idPolitica = prepararPoliticaPrivacidad();

        // 3. Generar datos ficticios y únicos para el usuario.
        String correo = UUID.randomUUID() + "@example.invalid";
        String anterior = UUID.randomUUID().toString();
        String nueva = UUID.randomUUID().toString();

        // 4. Registrar un usuario ficticio mediante el servicio real.
        var registro = usuarios.registrarUsuario(
                new RegistroUsuarioDTO(
                        "Cuenta",
                        "Prueba",
                        correo,
                        "3000000000",
                        anterior,
                        anterior,
                        true,
                        true,
                        idPolitica
                )
        );

        // 5. Verificar el correo electrónico del usuario.
        verificaciones.verificarCorreo(
                registro.tokenVerificacion()
        );

        // 6. Preparar la solicitud de recuperación de contraseña.
        var datos = new SolicitudRecuperacionDTO(correo);

        // 7. Solicitar el primer token de recuperación.
        var primero = recuperacion
                .solicitarRecuperacion(datos)
                .orElseThrow();

        // 8. Solicitar un segundo token de recuperación.
        // La nueva solicitud debe invalidar el token anterior.
        var segundo = recuperacion
                .solicitarRecuperacion(datos)
                .orElseThrow();

        // 9. Consultar el primer token mediante su hash.
        var viejo = tokens.findByTokenHash(
                generador.generarHash(primero.token())
        ).orElseThrow();

        // Las actualizaciones JPQL masivas no refrescan
        // automáticamente las entidades que están en memoria.

        // 10. Comprobar que el primer token no pueda utilizarse,
        // incluso antes de su fecha de expiración.
        assertEquals(
                0,
                tokens.consumirToken(
                        viejo.getTokenHash(),
                        viejo.getFechaExpiracion().minusSeconds(1)
                )
        );

        // 11. Consultar el segundo token mediante su hash.
        var vigente = tokens.findByTokenHash(
                generador.generarHash(segundo.token())
        ).orElseThrow();

        // 12. Comprobar que el token no pueda utilizarse
        // exactamente en su fecha y hora de expiración.
        assertEquals(
                0,
                tokens.consumirToken(
                        vigente.getTokenHash(),
                        vigente.getFechaExpiracion()
                )
        );

        // 13. Preparar el restablecimiento de contraseña
        // utilizando el segundo token.
        var cambio = new RestablecerContrasenaDTO(
                segundo.token(),
                nueva,
                nueva
        );

        // 14. Restablecer la contraseña y verificar que corresponda
        // al usuario registrado inicialmente.
        assertEquals(
                registro.usuario().idUsuario(),
                recuperacion.restablecerContrasena(cambio)
        );

        // 15. Comprobar que el usuario pueda autenticarse
        // utilizando su nueva contraseña.
        assertEquals(
                correo,
                autenticacion.autenticar(
                        new InicioSesionDTO(correo, nueva)
                ).correo()
        );

        // 16. Comprobar que el token utilizado no pueda reutilizarse.
        assertThrows(
                IllegalArgumentException.class,
                () -> recuperacion.restablecerContrasena(cambio)
        );
    }
}
