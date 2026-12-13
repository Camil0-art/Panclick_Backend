package com.panclick.usuarios.service;

// Herramientas para controlar fechas durante las pruebas.
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

// Herramientas para gestionar colecciones y resultados.
import java.util.List;
import java.util.Optional;

// Componentes para validar los DTO.
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;

// Anotaciones de JUnit.
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

// Permite capturar entidades enviadas al repositorio.
import org.mockito.ArgumentCaptor;

// Configuración y componentes de seguridad.
import com.panclick.config.ContrasenaConfig;
import com.panclick.security.CambiosSeguridad;

// DTO utilizados en las pruebas.
import com.panclick.usuarios.dto.*;

// Entidades utilizadas en las pruebas.
import com.panclick.usuarios.model.*;

// Repositorios utilizados en las pruebas.
import com.panclick.usuarios.repository.*;

// Métodos de comprobación de JUnit.
import static org.junit.jupiter.api.Assertions.*;

// Métodos para simular dependencias con Mockito.
import static org.mockito.Mockito.*;

// Comprueba la lógica de recuperación de contraseña.
// Utiliza relojes controlados, tokens reales y repositorios simulados.
class RecuperacionContrasenaServiceTest {

    // Zona horaria oficial del proyecto.
    private static final ZoneId ZONA_HORARIA =
            ZoneId.of("America/Bogota");

    // Reloj fijo utilizado en las pruebas originales.
    private final Clock reloj = Clock.fixed(
            Instant.parse("2026-12-01T12:00:00Z"),
            ZONA_HORARIA
    );

    // Reloj con fracciones de segundo.
    // Permite comprobar la compatibilidad temporal con MySQL.
    private final Clock relojConFracciones = Clock.fixed(
            Instant.parse("2026-12-01T12:00:00.784123456Z"),
            ZONA_HORARIA
    );

    // Repositorio simulado de usuarios.
    private final UsuarioRepository usuarios =
            mock(UsuarioRepository.class);

    // Repositorio simulado de recuperación.
    private final RecuperacionContrasenaRepository tokens =
            mock(RecuperacionContrasenaRepository.class);

    // Servicio real de protección de contraseñas.
    private final ContrasenaService claves =
            new ContrasenaService(
                    new ContrasenaConfig().passwordEncoder()
            );

    // Componente simulado de revocación de credenciales.
    private final CambiosSeguridad cambios =
            mock(CambiosSeguridad.class);

    // Servicio real de generación de tokens.
    private final TokenService generador =
            new TokenService();

    // Fábrica utilizada para validar los DTO.
    private final ValidatorFactory fabrica =
            Validation.buildDefaultValidatorFactory();

    // Servicio utilizado en las pruebas originales.
    private final RecuperacionContrasenaService servicio =
            crearServicio(reloj);

    // Solicitud ficticia de recuperación.
    private final SolicitudRecuperacionDTO solicitud =
            new SolicitudRecuperacionDTO(
                    "  CLIENTE@example.invalid "
            );

    // Usuario ficticio utilizado en las pruebas.
    private final Usuario usuario = new Usuario();

    // Construye el servicio utilizando el reloj indicado.
    private RecuperacionContrasenaService crearServicio(
            Clock relojPrueba) {

        return new RecuperacionContrasenaService(
                relojPrueba,
                cambios,
                tokens,
                usuarios,
                generador,
                claves,
                fabrica.getValidator()
        );
    }

    // Prepara un usuario válido antes de cada prueba.
    @BeforeEach
    void preparar() {

        usuario.setIdUsuario(1L);
        usuario.setCorreo(solicitud.correo());
        usuario.setEstaActivo(true);
        usuario.setCorreoVerificado(true);

        when(
                usuarios.buscarPorCorreoConBloqueo(
                        solicitud.correo()
                )
        ).thenReturn(Optional.of(usuario));
    }

    // Libera los recursos de validación después de cada prueba.
    @AfterEach
    void cerrar() {

        fabrica.close();
    }

    // CP-REC-01.
    // Verifica que se almacene únicamente SHA-256,
    // se sustituyan los tokens anteriores y exista
    // una vigencia de diez minutos.
    @Test
    void emitirToken() {

        // 1. Solicitar un token de recuperación.
        var emitido =
                servicio.solicitarRecuperacion(solicitud)
                        .orElseThrow();

        // 2. Preparar la captura de la entidad persistida.
        var captura =
                ArgumentCaptor.forClass(
                        RecuperacionContrasena.class
                );

        // 3. Verificar el orden de las operaciones.
        var orden = inOrder(tokens);

        orden.verify(tokens).invalidarTokensVigentes(
                1L,
                LocalDateTime.now(reloj)
        );

        orden.verify(tokens).save(captura.capture());

        // 4. Comprobar que el token generado sea válido.
        assertTrue(
                generador.esTokenValido(emitido.token())
        );

        // 5. Comprobar que solo se almacene el hash.
        assertEquals(
                generador.generarHash(emitido.token()),
                captura.getValue().getTokenHash()
        );

        // 6. Comprobar la fecha de solicitud.
        assertEquals(
                LocalDateTime.now(reloj),
                captura.getValue().getFechaSolicitud()
        );

        // 7. Comprobar la expiración a los diez minutos.
        assertEquals(
                LocalDateTime.now(reloj).plusMinutes(10),
                captura.getValue().getFechaExpiracion()
        );

        // 8. Comprobar que el resultado no exponga el token.
        assertFalse(
                emitido.toString().contains(emitido.token())
        );
    }

    // CP-REC-02.
    // Verifica que las cuentas desactivadas o no verificadas
    // no puedan recibir tokens de recuperación.
    @Test
    void exigirCuentaHabilitada() {

        // 1. Desactivar la cuenta.
        usuario.setEstaActivo(false);

        // 2. Comprobar que no se genere un token.
        assertTrue(
                servicio.solicitarRecuperacion(solicitud)
                        .isEmpty()
        );

        // 3. Activar la cuenta sin verificar el correo.
        usuario.setEstaActivo(true);
        usuario.setCorreoVerificado(false);

        // 4. Comprobar que tampoco se genere un token.
        assertTrue(
                servicio.solicitarRecuperacion(solicitud)
                        .isEmpty()
        );

        // 5. Verificar que no se consulte ni modifique el repositorio.
        verifyNoInteractions(tokens);
    }

    // CP-REC-03.
    // Verifica que el historial persistente conserve
    // el límite de solicitudes del titular.
    @Test
    void respetarHistorial() {

        // 1. Simular tres solicitudes recientes.
        when(
                tokens.countByUsuario_IdUsuarioAndFechaSolicitudGreaterThan(
                        eq(1L),
                        any()
                )
        ).thenReturn(3L);

        // 2. Comprobar que se rechace una solicitud adicional.
        assertTrue(
                servicio.solicitarRecuperacion(solicitud)
                        .isEmpty()
        );

        // 3. Comprobar que no se registre un nuevo token.
        verify(tokens, never()).save(any());
    }

    // CP-REC-04.
    // Verifica el cambio de contraseña, el consumo único
    // y la revocación de credenciales incompatibles.
    @Test
    void restablecerSoloUnaVez() {

        // 1. Preparar los datos de restablecimiento.
        var datos = new RestablecerContrasenaDTO(
                generador.generarToken(),
                "pan artesanal ocho",
                "pan artesanal ocho"
        );

        // 2. Preparar una solicitud de recuperación ficticia.
        var registro = new RecuperacionContrasena();

        registro.setUsuario(usuario);

        String hash =
                generador.generarHash(datos.token());

        // 3. Simular la consulta del token.
        when(
                tokens.findByTokenHash(hash)
        ).thenReturn(Optional.of(registro));

        // 4. Simular el bloqueo del usuario.
        when(
                usuarios.buscarPorIdConBloqueo(1L)
        ).thenReturn(Optional.of(usuario));

        // 5. Permitir un consumo y rechazar el siguiente.
        when(
                tokens.consumirToken(
                        hash,
                        LocalDateTime.now(reloj)
                )
        ).thenReturn(1, 0);

        // 6. Restablecer la contraseña.
        assertEquals(
                1L,
                servicio.restablecerContrasena(datos)
        );

        // 7. Comprobar que el hash corresponda a la nueva contraseña.
        assertTrue(
                claves.verificarContrasena(
                        datos.nuevaContrasena(),
                        usuario.getHashContrasena()
                )
        );

        // 8. Comprobar que el token no pueda reutilizarse.
        assertThrows(
                IllegalArgumentException.class,
                () -> servicio.restablecerContrasena(datos)
        );

        // 9. Verificar la revocación de credenciales incompatibles.
        verify(cambios)
                .invalidarVerificacionesYSesiones(1L);

        // 10. Verificar que se haya actualizado el usuario.
        verify(usuarios).saveAndFlush(usuario);
    }

    // CP-REC-05.
    // Verifica que las contraseñas inválidas sean rechazadas
    // antes de consultar o consumir el token.
    @Test
    void rechazarClaveInvalida() {

        // 1. Generar un token válido.
        var token = generador.generarToken();

        // 2. Preparar una contraseña superior a 72 bytes UTF-8.
        var larga = "ñ".repeat(37);

        // 3. Preparar diferentes casos de contraseñas inválidas.
        for (var datos : List.of(

                new RestablecerContrasenaDTO(
                        token,
                        larga,
                        larga
                ),

                new RestablecerContrasenaDTO(
                        token,
                        "password",
                        "password"
                ),

                new RestablecerContrasenaDTO(
                        token,
                        "pan artesanal ocho",
                        "otra clave"
                )
        )) {

            // 4. Comprobar que cada caso sea rechazado.
            assertThrows(
                    IllegalArgumentException.class,
                    () -> servicio.restablecerContrasena(datos)
            );
        }

        // 5. Verificar que no se hayan consultado los tokens
        // ni ejecutado cambios de seguridad.
        verifyNoInteractions(tokens, cambios);
    }

    // CP-REC-06.
    // Verifica que el buzón de desarrollo entregue el token
    // únicamente al destinatario y propósito correspondientes.
    @Test
    void aislarBuzon() {

        // 1. Crear el buzón de desarrollo.
        var buzon = new BuzonDesarrollo(reloj);

        // 2. Generar un token ficticio.
        String token = generador.generarToken();

        // 3. Entregar el token para recuperación.
        buzon.entregar(
                solicitud.correo(),
                EntregaCorreo.Motivo.RECUPERACION,
                token
        );

        // 4. Comprobar que no pueda retirarse
        // utilizando un propósito diferente.
        assertNull(
                buzon.retirar(
                        solicitud.correo(),
                        EntregaCorreo.Motivo.VERIFICACION
                )
        );

        // 5. Retirar el token con el propósito correcto.
        assertEquals(
                token,
                buzon.retirar(
                        solicitud.correo(),
                        EntregaCorreo.Motivo.RECUPERACION
                )
        );

        // 6. Comprobar que no pueda retirarse nuevamente.
        assertNull(
                buzon.retirar(
                        solicitud.correo(),
                        EntregaCorreo.Motivo.RECUPERACION
                )
        );
    }

    // CP-REC-07.
    // Verifica que la emisión de tokens utilice fechas
    // normalizadas a segundos y una vigencia exacta de diez minutos.
    @Test
    void normalizarFechasDeEmision() {

        // 1. Crear el servicio con un reloj que contiene nanosegundos.
        var servicioTemporal =
                crearServicio(relojConFracciones);

        // 2. Calcular la fecha esperada con precisión de segundos.
        LocalDateTime fechaEsperada =
                LocalDateTime.now(relojConFracciones)
                        .truncatedTo(ChronoUnit.SECONDS);

        // 3. Solicitar un token.
        assertTrue(
                servicioTemporal
                        .solicitarRecuperacion(solicitud)
                        .isPresent()
        );

        // 4. Capturar la entidad enviada al repositorio.
        var captura =
                ArgumentCaptor.forClass(
                        RecuperacionContrasena.class
                );

        verify(tokens).save(captura.capture());

        var registro = captura.getValue();

        // 5. Comprobar que la solicitud no tenga nanosegundos.
        assertEquals(
                0,
                registro.getFechaSolicitud().getNano()
        );

        // 6. Comprobar que la expiración no tenga nanosegundos.
        assertEquals(
                0,
                registro.getFechaExpiracion().getNano()
        );

        // 7. Comprobar la fecha exacta de solicitud.
        assertEquals(
                fechaEsperada,
                registro.getFechaSolicitud()
        );

        // 8. Comprobar la fecha exacta de expiración.
        assertEquals(
                fechaEsperada.plusMinutes(10),
                registro.getFechaExpiracion()
        );

        // 9. Comprobar el periodo de los últimos 15 minutos.
        verify(tokens)
                .countByUsuario_IdUsuarioAndFechaSolicitudGreaterThan(
                        1L,
                        fechaEsperada.minusMinutes(15)
                );

        // 10. Comprobar la fecha utilizada para invalidar tokens.
        verify(tokens).invalidarTokensVigentes(
                1L,
                fechaEsperada
        );
    }

    // CP-REC-08.
    // Verifica que el consumo del token utilice
    // una fecha compatible con DATETIME de MySQL.
    @Test
    void normalizarFechaDeConsumo() {

        // 1. Crear el servicio con un reloj que contiene nanosegundos.
        var servicioTemporal =
                crearServicio(relojConFracciones);

        // 2. Calcular la fecha normalizada esperada.
        LocalDateTime fechaEsperada =
                LocalDateTime.now(relojConFracciones)
                        .truncatedTo(ChronoUnit.SECONDS);

        // 3. Preparar los datos de restablecimiento.
        var datos = new RestablecerContrasenaDTO(
                generador.generarToken(),
                "pan artesanal ocho",
                "pan artesanal ocho"
        );

        // 4. Preparar la entidad ficticia.
        var registro = new RecuperacionContrasena();

        registro.setUsuario(usuario);

        String hash =
                generador.generarHash(datos.token());

        // 5. Simular la consulta del token.
        when(
                tokens.findByTokenHash(hash)
        ).thenReturn(Optional.of(registro));

        // 6. Simular el bloqueo del usuario.
        when(
                usuarios.buscarPorIdConBloqueo(1L)
        ).thenReturn(Optional.of(usuario));

        // 7. Simular un consumo exitoso.
        when(
                tokens.consumirToken(hash, fechaEsperada)
        ).thenReturn(1);

        // 8. Ejecutar el restablecimiento.
        assertEquals(
                1L,
                servicioTemporal.restablecerContrasena(datos)
        );

        // 9. Verificar la fecha exacta enviada al repositorio.
        verify(tokens).consumirToken(
                hash,
                fechaEsperada
        );

        // 10. Verificar la invalidación de los demás tokens.
        verify(tokens).invalidarTokensVigentes(
                1L,
                fechaEsperada
        );

        // 11. Verificar la revocación de credenciales.
        verify(cambios)
                .invalidarVerificacionesYSesiones(1L);
    }

    // CP-REC-09.
    // Verifica que la invalidación explícita de tokens
    // también utilice fechas normalizadas a segundos.
    @Test
    void normalizarFechaDeInvalidacion() {

        // 1. Crear el servicio con un reloj que contiene nanosegundos.
        var servicioTemporal =
                crearServicio(relojConFracciones);

        // 2. Calcular la fecha esperada.
        LocalDateTime fechaEsperada =
                LocalDateTime.now(relojConFracciones)
                        .truncatedTo(ChronoUnit.SECONDS);

        // 3. Simular el bloqueo del usuario.
        when(
                usuarios.buscarPorIdConBloqueo(1L)
        ).thenReturn(Optional.of(usuario));

        // 4. Ejecutar la invalidación.
        servicioTemporal.invalidarRecuperaciones(1L);

        // 5. Verificar que primero se bloquee al usuario.
        var orden = inOrder(usuarios, tokens);

        orden.verify(usuarios)
                .buscarPorIdConBloqueo(1L);

        // 6. Verificar que se utilice la fecha normalizada.
        orden.verify(tokens)
                .invalidarTokensVigentes(
                        1L,
                        fechaEsperada
                );
    }
}