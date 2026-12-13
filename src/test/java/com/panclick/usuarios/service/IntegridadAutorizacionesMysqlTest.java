package com.panclick.usuarios.service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.transaction.BeforeTransaction;
import org.springframework.test.context.transaction.AfterTransaction;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import com.panclick.RestauracionMysql;
import com.panclick.security.UsuarioAutenticado;

import com.panclick.usuarios.model.AutorizacionTratamiento;
import com.panclick.usuarios.model.Usuario;
import com.panclick.usuarios.model.PoliticaPrivacidad;
import com.panclick.usuarios.model.MedioAutorizacion;
import com.panclick.usuarios.model.MedioDeclaracionMayoriaEdad;

import com.panclick.usuarios.repository.UsuarioRepository;
import com.panclick.usuarios.repository.RolRepository;

import static org.junit.jupiter.api.Assertions.*;

// Comprueba la integridad de las autorizaciones y revocaciones
// mediante operaciones reales de persistencia en MySQL.
//
// Verifica que las evidencias históricas no puedan sobrescribirse
// mediante actualizaciones ordinarias de JPA.
@SpringBootTest(
        properties =
                "spring.datasource.url=jdbc:mysql://localhost:3306/panclick_pruebas_restauracion"
)

// Impide ejecutar las pruebas sobre la base de datos principal.
@ContextConfiguration(
        initializers = RestauracionMysql.class
)

// Revierte automáticamente las operaciones de cada prueba.
@Transactional
class IntegridadAutorizacionesMysqlTest {

    // CONSTANTES

    // Zona horaria oficial utilizada por Panclick.
    private static final ZoneId ZONA_HORARIA =
            ZoneId.of("America/Bogota");

    // Nombre de la base de datos autorizada para las pruebas.
    private static final String BASE_PRUEBAS =
            "panclick_pruebas_restauracion";

    // Texto ficticio utilizado como evidencia original.
    private static final String TEXTO_ORIGINAL =
            "Autorización ficticia para pruebas de integridad.";

    // Motivo utilizado para registrar una revocación válida.
    private static final String MOTIVO_ORIGINAL =
            "Solicitud ficticia de revocación";

    // DEPENDENCIAS

    // Permite ejecutar consultas SQL directamente en MySQL.
    @Autowired
    private JdbcTemplate jdbc;

    // Administra las entidades y las operaciones de persistencia.
    @Autowired
    private EntityManager entityManager;

    // Permite registrar usuarios ficticios.
    @Autowired
    private UsuarioRepository usuarios;

    // Permite consultar los roles existentes.
    @Autowired
    private RolRepository roles;

    // Genera contraseñas cifradas para las cuentas ficticias.
    @Autowired
    private ContrasenaService contrasenas;

    // Ejecuta las operaciones reales de revocación.
    @Autowired
    private AutorizacionTratamientoService autorizaciones;

    // Conserva los conteos anteriores a cada prueba.
    private Map<String, Object> estadoInicial;

    // CONTROL DE RESTAURACIÓN

    // Consulta las cantidades de registros sin exponer
    // contraseñas, correos personales ni tokens.
    private Map<String, Object> consultarConteos() {

        return jdbc.queryForMap("""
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

                    (SELECT COUNT(*) FROM usuarios
                        WHERE correo LIKE '%@example.invalid')
                        AS usuarios_prueba,

                    (SELECT COUNT(*) FROM politicas_privacidad
                        WHERE version LIKE 'TEST-%'
                           OR version LIKE 'E06-%')
                        AS politicas_prueba
                """);
    }

    // Registra el estado de la base antes de iniciar
    // la transacción de cada prueba.
    @BeforeTransaction
    void registrarEstadoInicial() {

        verificarBaseDeDatos();

        estadoInicial = consultarConteos();

        System.out.println(
                "C-03 INTEGRIDAD: estado inicial "
                        + estadoInicial
        );
    }

    // Comprueba que el rollback haya eliminado
    // los registros ficticios creados durante la prueba.
    @AfterTransaction
    void verificarRestauracion() {

        // Elimina cualquier autenticación ficticia.
        SecurityContextHolder.clearContext();

        verificarBaseDeDatos();

        Map<String, Object> estadoFinal =
                consultarConteos();

        assertEquals(
                estadoInicial,
                estadoFinal,
                "La base debe recuperar sus cantidades iniciales"
        );

        System.out.println(
                "C-03 INTEGRIDAD: restauración verificada "
                        + estadoFinal
        );
    }

    // Comprueba que se esté utilizando exclusivamente
    // la base de datos destinada a pruebas.
    private void verificarBaseDeDatos() {

        assertEquals(
                BASE_PRUEBAS,
                jdbc.queryForObject(
                        "SELECT DATABASE()",
                        String.class
                )
        );
    }

    // MANEJO DE FECHAS

    // Obtiene la fecha y hora actual de Colombia
    // con precisión de segundos.
    private LocalDateTime obtenerFechaActual() {

        return LocalDateTime.now(ZONA_HORARIA)
                .truncatedTo(ChronoUnit.SECONDS);
    }

    // PREPARACIÓN DE USUARIOS

    // Crea una cuenta ficticia con un rol existente.
    //
    // La cuenta únicamente existe durante la transacción
    // de la prueba y se elimina mediante rollback.
    private Usuario crearUsuarioFicticio(String nombreRol) {

        Usuario usuario = new Usuario();

        usuario.setNombre("Cuenta");
        usuario.setApellido("Prueba");

        // Utiliza un correo ficticio y único.
        usuario.setCorreo(
                "c03-" + UUID.randomUUID()
                        + "@example.invalid"
        );

        usuario.setTelefono("3000000000");

        // Asocia el rol solicitado.
        usuario.setRol(
                roles.findByNombre(nombreRol)
                        .orElseThrow()
        );

        // Genera una contraseña cifrada.
        usuario.setHashContrasena(
                contrasenas.generarHash(
                        UUID.randomUUID().toString()
                )
        );

        // Prepara una cuenta activa y verificada.
        usuario.setEstaActivo(true);
        usuario.setCorreoVerificado(true);

        usuario.setFechaVerificacionCorreo(
                obtenerFechaActual()
        );

        // Registra la declaración de mayoría de edad.
        usuario.setDeclaraMayoriaDeEdad(true);

        usuario.setFechaDeclaracionMayoriaEdad(
                obtenerFechaActual()
        );

        usuario.setMedioDeclaracionMayoriaEdad(
                MedioDeclaracionMayoriaEdad.REGISTRO_WEB
        );

        // Persiste inmediatamente el usuario en MySQL.
        return usuarios.saveAndFlush(usuario);
    }

    // PREPARACIÓN DE POLÍTICAS

    // Crea una política ficticia en estado BORRADOR.
    //
    // No publica documentos oficiales ni modifica
    // las políticas vigentes del negocio.
    private PoliticaPrivacidad crearPoliticaFicticia(
            Usuario administrador) {

        // Genera una versión única de máximo 20 caracteres.
        String version = "TEST-" + UUID.randomUUID()
                .toString()
                .replace("-", "")
                .substring(0, 15);

        // Inserta un documento ficticio para comprobar
        // exclusivamente la persistencia de las relaciones.
        int filasInsertadas = jdbc.update("""
                INSERT INTO politicas_privacidad (
                    version,
                    titulo,
                    contenido,
                    estado_actual,
                    id_usuario_responsable
                )
                VALUES (?, ?, ?, 'BORRADOR', ?)
                """,
                version,
                "Política ficticia de integridad",
                "Documento exclusivo para pruebas automatizadas.",
                administrador.getIdUsuario()
        );

        assertEquals(1, filasInsertadas);

        // Recupera el identificador generado por MySQL.
        Long idPolitica = jdbc.queryForObject("""
                SELECT id_politica
                FROM politicas_privacidad
                WHERE version = ?
                """,
                Long.class,
                version
        );

        assertNotNull(idPolitica);

        // Recupera la política como entidad administrada por JPA.
        return entityManager.find(
                PoliticaPrivacidad.class,
                idPolitica
        );
    }

    // PREPARACIÓN DE AUTORIZACIONES

    // Crea una evidencia ficticia directamente mediante JPA.
    //
    // Se utiliza una política de prueba para aislar
    // las comprobaciones de persistencia.
    // No representa un consentimiento válido de producción.
    private AutorizacionTratamiento crearAutorizacionFicticia(
            Usuario titular,
            PoliticaPrivacidad politica) {

        AutorizacionTratamiento autorizacion =
                new AutorizacionTratamiento();

        autorizacion.setUsuario(titular);
        autorizacion.setPolitica(politica);

        // Registra una fecha anterior a cualquier revocación.
        autorizacion.setFechaAutorizacion(
                obtenerFechaActual().minusMinutes(1)
        );

        autorizacion.setMedioAutorizacion(
                MedioAutorizacion.REGISTRO_WEB
        );

        autorizacion.setTextoAutorizacion(
                TEXTO_ORIGINAL
        );

        // Guarda la evidencia en MySQL.
        entityManager.persist(autorizacion);

        // Fuerza la ejecución de la inserción.
        entityManager.flush();

        assertNotNull(
                autorizacion.getIdAutorizacion()
        );

        return autorizacion;
    }

    // AUTENTICACIÓN FICTICIA

    // Simula la sesión autenticada de un usuario
    // previamente registrado en la base de pruebas.
    private void autenticar(
            Long idUsuario,
            String rol) {

        UsuarioAutenticado principal =
                new UsuarioAutenticado(
                        idUsuario,
                        "sesion@example.invalid",
                        rol
                );

        SecurityContextHolder.getContext()
                .setAuthentication(
                        UsernamePasswordAuthenticationToken
                                .authenticated(
                                        principal,
                                        null,
                                        principal.getAuthorities()
                                )
                );
    }

    // CONSULTA DE EVIDENCIAS

    // Recupera nuevamente una autorización desde MySQL.
    //
    // Limpia el contexto de persistencia para evitar
    // comprobar únicamente los valores almacenados en memoria.
    private AutorizacionTratamiento recargarAutorizacion(
            Long idAutorizacion) {

        entityManager.flush();
        entityManager.clear();

        AutorizacionTratamiento resultado =
                entityManager.find(
                        AutorizacionTratamiento.class,
                        idAutorizacion
                );

        assertNotNull(resultado);

        return resultado;
    }

    // PRUEBA 1: BASE DE DATOS

    // Comprueba que las pruebas utilicen exclusivamente
    // la base de datos de restauración.
    @Test
    void debeUtilizarBaseDeDatosDeRestauracion() {

        verificarBaseDeDatos();
    }

    // PRUEBA 2: MAPEO JPA

    // Comprueba que Hibernate reconozca correctamente
    // la entidad y sus atributos principales.
    @Test
    void debeReconocerEntidadDeAutorizaciones() {

        var entidad = entityManager
                .getMetamodel()
                .entity(AutorizacionTratamiento.class);

        assertNotNull(entidad);

        assertNotNull(
                entidad.getAttribute("fechaAutorizacion")
        );

        assertNotNull(
                entidad.getAttribute("fechaRevocacion")
        );
    }

    // PRUEBA 3: EVIDENCIA ORIGINAL

    // Comprueba que los campos originales estén
    // configurados como no actualizables mediante JPA.
    @Test
    void debeProtegerColumnasDeEvidenciaOriginal()
            throws NoSuchFieldException {

        comprobarColumnaInmutable("idAutorizacion");

        comprobarColumnaInmutable("fechaAutorizacion");

        comprobarColumnaInmutable("medioAutorizacion");

        comprobarColumnaInmutable("textoAutorizacion");

        comprobarRelacionInmutable("usuario");

        comprobarRelacionInmutable("politica");
    }

    // PRUEBA 4: EVIDENCIA DE REVOCACIÓN

    // Comprueba que las evidencias de revocación
    // no puedan actualizarse mediante JPA ordinario.
    @Test
    void debeProtegerColumnasDeRevocacion()
            throws NoSuchFieldException {

        comprobarColumnaInmutable("fechaRevocacion");

        comprobarColumnaInmutable("motivoRevocacion");

        comprobarRelacionInmutable(
                "usuarioQueRegistraRevocacion"
        );
    }

    // PRUEBA 5: INMUTABILIDAD REAL DE LA AUTORIZACIÓN

    // Intenta modificar una autorización ya almacenada.
    //
    // Verifica directamente que MySQL conserve
    // la evidencia original después de ejecutar flush().
    @Test
    void debeConservarEvidenciaOriginalEnMysql() {

        // Prepara los usuarios ficticios.
        Usuario administrador =
                crearUsuarioFicticio("ADMINISTRADOR");

        Usuario titular =
                crearUsuarioFicticio("CLIENTE");

        Usuario otroTitular =
                crearUsuarioFicticio("CLIENTE");

        // Prepara dos políticas diferentes.
        PoliticaPrivacidad politicaOriginal =
                crearPoliticaFicticia(administrador);

        PoliticaPrivacidad otraPolitica =
                crearPoliticaFicticia(administrador);

        // Registra la autorización original.
        AutorizacionTratamiento autorizacion =
                crearAutorizacionFicticia(
                        titular,
                        politicaOriginal
                );

        // Conserva los valores que no deben modificarse.
        Long idAutorizacion =
                autorizacion.getIdAutorizacion();

        Long idTitularOriginal =
                titular.getIdUsuario();

        Long idPoliticaOriginal =
                politicaOriginal.getIdPolitica();

        LocalDateTime fechaOriginal =
                autorizacion.getFechaAutorizacion();

        // Intenta sustituir al titular.
        autorizacion.setUsuario(otroTitular);

        // Intenta sustituir la política aceptada.
        autorizacion.setPolitica(otraPolitica);

        // Intenta modificar la fecha original.
        autorizacion.setFechaAutorizacion(
                fechaOriginal.minusDays(1)
        );

        // Intenta modificar el medio de autorización.
        autorizacion.setMedioAutorizacion(
                MedioAutorizacion.ACTUALIZACION_WEB
        );

        // Intenta sobrescribir el consentimiento.
        autorizacion.setTextoAutorizacion(
                "Texto modificado indebidamente"
        );

        // Comprueba que los cambios existan en memoria
        // antes de verificar la protección de persistencia.
        assertEquals(
                "Texto modificado indebidamente",
                autorizacion.getTextoAutorizacion()
        );

        // Fuerza la persistencia y recupera la evidencia real.
        AutorizacionTratamiento resultado =
                recargarAutorizacion(idAutorizacion);

        // Comprueba que se conserve el titular original.
        assertEquals(
                idTitularOriginal,
                resultado.getUsuario().getIdUsuario()
        );

        // Comprueba que se conserve la política original.
        assertEquals(
                idPoliticaOriginal,
                resultado.getPolitica().getIdPolitica()
        );

        // Comprueba que se conserve la fecha original.
        assertEquals(
                fechaOriginal,
                resultado.getFechaAutorizacion()
        );

        // Comprueba que se conserve el medio original.
        assertEquals(
                MedioAutorizacion.REGISTRO_WEB,
                resultado.getMedioAutorizacion()
        );

        // Comprueba que se conserve el texto original.
        assertEquals(
                TEXTO_ORIGINAL,
                resultado.getTextoAutorizacion()
        );

        System.out.println(
                "C-03 INTEGRIDAD: evidencia original conservada"
        );
    }

    // PRUEBA 6: REVOCACIÓN MEDIANTE JPA ORDINARIO

    // Intenta revocar una autorización utilizando
    // únicamente los setters de la entidad.
    //
    // La operación no debe persistirse porque la revocación
    // requiere utilizar el procedimiento autorizado.
    @Test
    void debeImpedirRevocacionOrdinariaEnMysql() {

        Usuario administrador =
                crearUsuarioFicticio("ADMINISTRADOR");

        Usuario titular =
                crearUsuarioFicticio("CLIENTE");

        PoliticaPrivacidad politica =
                crearPoliticaFicticia(administrador);

        AutorizacionTratamiento autorizacion =
                crearAutorizacionFicticia(
                        titular,
                        politica
                );

        Long idAutorizacion =
                autorizacion.getIdAutorizacion();

        // Intenta registrar una revocación sin utilizar
        // el servicio encargado de validar la operación.
        autorizacion.setFechaRevocacion(
                obtenerFechaActual()
        );

        autorizacion.setMotivoRevocacion(
                "Revocación ordinaria no autorizada"
        );

        autorizacion.setUsuarioQueRegistraRevocacion(
                administrador
        );

        // Comprueba que la modificación se realizó en memoria.
        assertNotNull(
                autorizacion.getFechaRevocacion()
        );

        // Recupera la información realmente persistida.
        AutorizacionTratamiento resultado =
                recargarAutorizacion(idAutorizacion);

        // Ninguno de los campos debe haberse actualizado.
        assertNull(
                resultado.getFechaRevocacion()
        );

        assertNull(
                resultado.getMotivoRevocacion()
        );

        assertNull(
                resultado.getUsuarioQueRegistraRevocacion()
        );

        // El consentimiento original debe permanecer intacto.
        assertEquals(
                TEXTO_ORIGINAL,
                resultado.getTextoAutorizacion()
        );

        System.out.println(
                "C-03 INTEGRIDAD: revocación ordinaria impedida"
        );
    }

    // PRUEBA 7: INMUTABILIDAD REAL DE LA REVOCACIÓN

    // Registra una revocación mediante el servicio autorizado.
    //
    // Posteriormente intenta sobrescribir sus evidencias
    // utilizando una actualización ordinaria de JPA.
    @Test
    void debeConservarRevocacionOriginalEnMysql() {

        Usuario administrador =
                crearUsuarioFicticio("ADMINISTRADOR");

        Usuario titular =
                crearUsuarioFicticio("CLIENTE");

        PoliticaPrivacidad politica =
                crearPoliticaFicticia(administrador);

        AutorizacionTratamiento autorizacion =
                crearAutorizacionFicticia(
                        titular,
                        politica
                );

        Long idAutorizacion =
                autorizacion.getIdAutorizacion();

        Long idTitular =
                titular.getIdUsuario();

        Long idAdministrador =
                administrador.getIdUsuario();

        LocalDateTime fechaAutorizacionOriginal =
                autorizacion.getFechaAutorizacion();

        // Autentica al titular de la autorización.
        autenticar(idTitular, "CLIENTE");

        // Registra la revocación mediante el servicio real.
        autorizaciones.revocarAutorizacion(
                idAutorizacion,
                idTitular,
                MOTIVO_ORIGINAL
        );

        // Recupera la revocación persistida.
        AutorizacionTratamiento revocada =
                recargarAutorizacion(idAutorizacion);

        // Comprueba que la revocación autorizada se registró.
        assertNotNull(
                revocada.getFechaRevocacion()
        );

        assertEquals(
                MOTIVO_ORIGINAL,
                revocada.getMotivoRevocacion()
        );

        assertEquals(
                idTitular,
                revocada.getUsuarioQueRegistraRevocacion()
                        .getIdUsuario()
        );

        // Conserva la fecha real de revocación.
        LocalDateTime fechaRevocacionOriginal =
                revocada.getFechaRevocacion();

        assertFalse(
                fechaRevocacionOriginal.isBefore(
                        fechaAutorizacionOriginal
                )
        );

        // Intenta modificar la fecha registrada.
        revocada.setFechaRevocacion(
                fechaRevocacionOriginal.plusDays(1)
        );

        // Intenta sustituir el motivo original.
        revocada.setMotivoRevocacion(
                "Motivo modificado indebidamente"
        );

        // Intenta sustituir al responsable original.
        revocada.setUsuarioQueRegistraRevocacion(
                entityManager.getReference(
                        Usuario.class,
                        idAdministrador
                )
        );

        // Comprueba que el intento modificó la entidad en memoria.
        assertEquals(
                "Motivo modificado indebidamente",
                revocada.getMotivoRevocacion()
        );

        // Recupera nuevamente la evidencia desde MySQL.
        AutorizacionTratamiento resultado =
                recargarAutorizacion(idAutorizacion);

        // Comprueba que la fecha original permanezca intacta.
        assertEquals(
                fechaRevocacionOriginal,
                resultado.getFechaRevocacion()
        );

        // Comprueba que el motivo original permanezca intacto.
        assertEquals(
                MOTIVO_ORIGINAL,
                resultado.getMotivoRevocacion()
        );

        // Comprueba que se conserve el responsable original.
        assertEquals(
                idTitular,
                resultado.getUsuarioQueRegistraRevocacion()
                        .getIdUsuario()
        );

        // Comprueba que la revocación tampoco haya
        // modificado la evidencia inicial del consentimiento.
        assertEquals(
                fechaAutorizacionOriginal,
                resultado.getFechaAutorizacion()
        );

        assertEquals(
                TEXTO_ORIGINAL,
                resultado.getTextoAutorizacion()
        );

        System.out.println(
                "C-03 INTEGRIDAD: revocación original conservada"
        );
    }

    // VALIDACIÓN DE COLUMNAS

    // Comprueba que un atributo de la entidad tenga
    // la anotación Column con updatable = false.
    private void comprobarColumnaInmutable(String campo)
            throws NoSuchFieldException {

        Column columna = AutorizacionTratamiento.class
                .getDeclaredField(campo)
                .getAnnotation(Column.class);

        assertNotNull(
                columna,
                "No existe el mapeo de " + campo
        );

        assertFalse(
                columna.updatable(),
                "La columna permite actualizaciones: " + campo
        );
    }

    // VALIDACIÓN DE RELACIONES

    // Comprueba que una relación de la entidad tenga
    // la anotación JoinColumn con updatable = false.
    private void comprobarRelacionInmutable(String campo)
            throws NoSuchFieldException {

        JoinColumn columna = AutorizacionTratamiento.class
                .getDeclaredField(campo)
                .getAnnotation(JoinColumn.class);

        assertNotNull(
                columna,
                "No existe el mapeo de " + campo
        );

        assertFalse(
                columna.updatable(),
                "La relación permite actualizaciones: " + campo
        );
    }
}