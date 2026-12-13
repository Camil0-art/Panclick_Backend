package com.panclick.usuarios.service;

import java.sql.Connection;
import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.panclick.security.UsuarioAutenticado;
import com.panclick.usuarios.model.PoliticaPrivacidad;
import com.panclick.usuarios.model.Rol;
import com.panclick.usuarios.model.Usuario;
import com.panclick.usuarios.repository.AutorizacionTratamientoRepository;
import com.panclick.usuarios.repository.UsuarioRepository;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// Comprueba las validaciones de consentimiento necesarias
// para permitir o rechazar la confirmación de nuevos pedidos.
class ConsentimientoOperacionesServiceTest {

    // DEPENDENCIAS

    // Permite simular las consultas y bloqueos de usuarios.
    private UsuarioRepository usuarios;

    // Permite simular las consultas de autorizaciones.
    private AutorizacionTratamientoRepository autorizaciones;

    // Permite simular las consultas de políticas de privacidad.
    private PoliticaPrivacidadService politicas;

    // Servicio que se desea comprobar mediante las pruebas.
    private ConsentimientoOperacionesService servicio;

    // IDENTIFICADORES

    // Identificador del cliente ficticio.
    private static final Long ID_CLIENTE = 1L;

    // Identificador de la política de privacidad ficticia.
    private static final Long ID_POLITICA = 1L;

    // PREPARACIÓN

    // Configura las dependencias y condiciones necesarias
    // antes de ejecutar cada prueba.
    @BeforeEach
    void preparar() {

        // Elimina cualquier autenticación anterior.
        SecurityContextHolder.clearContext();

        // Crea simulaciones de las dependencias mediante Mockito.
        usuarios = mock(UsuarioRepository.class);

        autorizaciones =
                mock(AutorizacionTratamientoRepository.class);

        politicas = mock(PoliticaPrivacidadService.class);

        // Construye el servicio con las dependencias simuladas.
        servicio = new ConsentimientoOperacionesService(
                usuarios,
                autorizaciones,
                politicas
        );

        // Simula la existencia de una transacción activa.
        TransactionSynchronizationManager
                .setActualTransactionActive(true);

        // Simula una transacción que permite escrituras.
        TransactionSynchronizationManager
                .setCurrentTransactionReadOnly(false);

        // Establece el aislamiento requerido para nuevos pedidos.
        TransactionSynchronizationManager
                .setCurrentTransactionIsolationLevel(
                        Connection.TRANSACTION_READ_COMMITTED
                );

        // Simula el inicio de sesión del cliente.
        autenticar(ID_CLIENTE, "CLIENTE");
    }

    // LIMPIEZA

    // Elimina la autenticación y la configuración transaccional
    // para evitar que una prueba afecte a las siguientes.
    @AfterEach
    void limpiar() {

        SecurityContextHolder.clearContext();

        TransactionSynchronizationManager.clear();
    }

    // AUTENTICACIÓN

    // Simula una sesión autenticada con el identificador
    // y el rol recibidos como parámetros.
    private void autenticar(Long id, String rol) {

        // Crea la identidad del usuario autenticado.
        UsuarioAutenticado principal =
                new UsuarioAutenticado(
                        id,
                        "cliente@example.invalid",
                        rol
                );

        // Registra la autenticación en Spring Security.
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

    // USUARIO FICTICIO

    // Crea un usuario de prueba con diferentes condiciones
    // de estado, verificación de correo y rol.
    private Usuario crearUsuario(
            boolean activo,
            boolean verificado,
            String nombreRol) {

        // Crea el rol asociado al usuario.
        Rol rol = new Rol();

        rol.setIdRol(3L);
        rol.setNombre(nombreRol);

        // Crea el usuario con los datos necesarios.
        Usuario usuario = new Usuario();

        usuario.setIdUsuario(ID_CLIENTE);
        usuario.setEstaActivo(activo);
        usuario.setCorreoVerificado(verificado);
        usuario.setRol(rol);

        return usuario;
    }

    // CONSENTIMIENTO FICTICIO

    // Configura un cliente activo y una política vigente.
    // Permite simular la existencia o ausencia de consentimiento.
    private void prepararConsentimiento(boolean autorizado) {

        // Crea un cliente activo con correo verificado.
        Usuario cliente = crearUsuario(
                true,
                true,
                "CLIENTE"
        );

        // Crea una política de privacidad ficticia.
        PoliticaPrivacidad politica =
                new PoliticaPrivacidad();

        politica.setIdPolitica(ID_POLITICA);
        politica.setVersion("PRUEBA-1");

        // Simula la consulta del cliente con bloqueo.
        when(usuarios.buscarPorIdConBloqueo(ID_CLIENTE))
                .thenReturn(Optional.of(cliente));

        // Simula la consulta de la política vigente.
        when(politicas.obtenerPoliticaVigente())
                .thenReturn(politica);

        // Simula el bloqueo de la política de privacidad.
        when(politicas.bloquearParaConsentimiento(ID_POLITICA))
                .thenReturn(politica);

        // Simula el instante en que se comprueba la vigencia.
        when(politicas.instanteConsentimiento(ID_POLITICA))
                .thenReturn(
                        LocalDateTime.of(
                                2026, 12, 10, 10, 30
                        )
                );

        // Simula si el cliente tiene una autorización
        // sin revocar para la política vigente.
        when(autorizaciones
                .tieneConsentimientoEfectivo(eq(ID_CLIENTE), any(PoliticaPrivacidad.class)))
                .thenReturn(autorizado);
    }

    // PRUEBA 1: CONSENTIMIENTO VÁLIDO

    // Comprueba que un cliente autorizado pueda continuar
    // con la confirmación de un nuevo pedido.
    @Test
    void debePermitirNuevoPedidoConConsentimiento() {

        prepararConsentimiento(true);

        // Verifica que el servicio no genere excepciones.
        assertDoesNotThrow(
                () -> servicio
                        .exigirConsentimientoParaNuevoPedido(
                                ID_CLIENTE
                        )
        );
    }

    // PRUEBA 2: AUSENCIA DE CONSENTIMIENTO

    // Comprueba que un cliente sin autorización vigente
    // no pueda continuar con un nuevo pedido.
    @Test
    void debeRechazarNuevoPedidoSinConsentimiento() {

        prepararConsentimiento(false);

        // Verifica que el servicio deniegue la operación.
        assertThrows(
                AccessDeniedException.class,
                () -> servicio
                        .exigirConsentimientoParaNuevoPedido(
                                ID_CLIENTE
                        )
        );
    }

    // PRUEBA 3: NUEVA AUTORIZACIÓN

    // Comprueba que el cliente pueda realizar nuevas operaciones
    // después de otorgar nuevamente su consentimiento.
    @Test
    void debePermitirOperacionDespuesDeAutorizarNuevamente() {

        prepararConsentimiento(false);

        // Simula una primera consulta sin autorización
        // y una segunda consulta con autorización.
        when(autorizaciones
                .tieneConsentimientoEfectivo(eq(ID_CLIENTE), any(PoliticaPrivacidad.class)))
                .thenReturn(false, true);

        // Comprueba que inicialmente se rechace la operación.
        assertThrows(
                AccessDeniedException.class,
                () -> servicio
                        .exigirConsentimientoParaNuevoPedido(
                                ID_CLIENTE
                        )
        );

        // Comprueba que posteriormente se permita la operación.
        assertDoesNotThrow(
                () -> servicio
                        .exigirConsentimientoParaNuevoPedido(
                                ID_CLIENTE
                        )
        );
    }

    // PRUEBA 4: IDENTIDAD AJENA

    // Comprueba que un usuario no pueda confirmar pedidos
    // utilizando el identificador de otro cliente.
    @Test
    void debeRechazarIdentidadSuplantada() {

        // Autentica un usuario diferente al titular.
        autenticar(2L, "CLIENTE");

        assertThrows(
                AccessDeniedException.class,
                () -> servicio
                        .exigirConsentimientoParaNuevoPedido(
                                ID_CLIENTE
                        )
        );

        // Comprueba que no se consulten datos innecesarios
        // después de detectar la suplantación.
        verifyNoInteractions(
                usuarios,
                autorizaciones,
                politicas
        );
    }

    // PRUEBA 5: SESIÓN INEXISTENTE

    // Comprueba que no se permitan operaciones
    // cuando el usuario no ha iniciado sesión.
    @Test
    void debeRechazarOperacionSinAutenticacion() {

        SecurityContextHolder.clearContext();

        assertThrows(
                AccessDeniedException.class,
                () -> servicio
                        .exigirConsentimientoParaNuevoPedido(
                                ID_CLIENTE
                        )
        );

        // Verifica que no se consulte el repositorio.
        verifyNoInteractions(usuarios);
    }

    // PRUEBA 6: ROL NO PERMITIDO

    // Comprueba que una sesión de vendedor no pueda utilizar
    // la operación destinada a pedidos propios del cliente.
    @Test
    void debeRechazarSesionDeVendedor() {

        autenticar(ID_CLIENTE, "VENDEDOR");

        assertThrows(
                AccessDeniedException.class,
                () -> servicio
                        .exigirConsentimientoParaNuevoPedido(
                                ID_CLIENTE
                        )
        );

        verifyNoInteractions(usuarios);
    }

    // PRUEBA 7: CUENTA DESACTIVADA

    // Comprueba que una cuenta desactivada no pueda
    // continuar con la confirmación de nuevos pedidos.
    @Test
    void debeRechazarCuentaDesactivada() {

        // Simula un cliente cuya cuenta está desactivada.
        when(usuarios.buscarPorIdConBloqueo(ID_CLIENTE))
                .thenReturn(
                        Optional.of(
                                crearUsuario(
                                        false,
                                        true,
                                        "CLIENTE"
                                )
                        )
                );

        assertThrows(
                AccessDeniedException.class,
                () -> servicio
                        .exigirConsentimientoParaNuevoPedido(
                                ID_CLIENTE
                        )
        );

        // Comprueba que no se consulten autorizaciones
        // ni políticas después de rechazar la cuenta.
        verifyNoInteractions(autorizaciones, politicas);
    }

    // PRUEBA 8: CORREO NO VERIFICADO

    // Comprueba que un cliente con correo sin verificar
    // no pueda continuar con un nuevo pedido.
    @Test
    void debeRechazarCorreoNoVerificado() {

        // Simula un cliente activo sin correo verificado.
        when(usuarios.buscarPorIdConBloqueo(ID_CLIENTE))
                .thenReturn(
                        Optional.of(
                                crearUsuario(
                                        true,
                                        false,
                                        "CLIENTE"
                                )
                        )
                );

        assertThrows(
                AccessDeniedException.class,
                () -> servicio
                        .exigirConsentimientoParaNuevoPedido(
                                ID_CLIENTE
                        )
        );

        verifyNoInteractions(autorizaciones, politicas);
    }

    // PRUEBA 9: ROL MODIFICADO

    // Comprueba que se rechace una sesión de cliente
    // cuando su rol actual en la base de datos es diferente.
    @Test
    void debeRechazarClienteConRolModificado() {

        // Simula que el usuario ahora tiene el rol vendedor.
        when(usuarios.buscarPorIdConBloqueo(ID_CLIENTE))
                .thenReturn(
                        Optional.of(
                                crearUsuario(
                                        true,
                                        true,
                                        "VENDEDOR"
                                )
                        )
                );

        assertThrows(
                AccessDeniedException.class,
                () -> servicio
                        .exigirConsentimientoParaNuevoPedido(
                                ID_CLIENTE
                        )
        );

        verifyNoInteractions(autorizaciones, politicas);
    }

    // PRUEBA 10: USUARIO INEXISTENTE

    // Comprueba que se rechace la operación cuando
    // el usuario autenticado no existe en la base de datos.
    @Test
    void debeRechazarUsuarioInexistente() {

        // Simula una consulta sin resultados.
        when(usuarios.buscarPorIdConBloqueo(ID_CLIENTE))
                .thenReturn(Optional.empty());

        assertThrows(
                AccessDeniedException.class,
                () -> servicio
                        .exigirConsentimientoParaNuevoPedido(
                                ID_CLIENTE
                        )
        );

        verifyNoInteractions(autorizaciones, politicas);
    }

    // PRUEBA 11: TRANSACCIÓN INEXISTENTE

    // Comprueba que la validación no pueda realizarse
    // fuera de una transacción activa.
    @Test
    void debeRechazarOperacionSinTransaccion() {

        // Simula la ausencia de una transacción.
        TransactionSynchronizationManager
                .setActualTransactionActive(false);

        assertThrows(
                IllegalStateException.class,
                () -> servicio
                        .exigirConsentimientoParaNuevoPedido(
                                ID_CLIENTE
                        )
        );

        verifyNoInteractions(usuarios);
    }

    // PRUEBA 12: TRANSACCIÓN DE SOLO LECTURA

    // Comprueba que se rechacen transacciones que
    // únicamente permiten consultar información.
    @Test
    void debeRechazarTransaccionDeSoloLectura() {

        // Configura la transacción simulada como solo lectura.
        TransactionSynchronizationManager
                .setCurrentTransactionReadOnly(true);

        assertThrows(
                IllegalStateException.class,
                () -> servicio
                        .exigirConsentimientoParaNuevoPedido(
                                ID_CLIENTE
                        )
        );

        verifyNoInteractions(usuarios);
    }

    // PRUEBA 13: AISLAMIENTO INCORRECTO

    // Comprueba que la operación exija READ_COMMITTED
    // para evitar consultar una instantánea anterior
    // del consentimiento.
    @Test
    void debeRechazarAislamientoRepeatableRead() {

        // Simula una transacción con aislamiento incorrecto.
        TransactionSynchronizationManager
                .setCurrentTransactionIsolationLevel(
                        Connection.TRANSACTION_REPEATABLE_READ
                );

        assertThrows(
                IllegalStateException.class,
                () -> servicio
                        .exigirConsentimientoParaNuevoPedido(
                                ID_CLIENTE
                        )
        );

        verifyNoInteractions(usuarios);
    }

    // PRUEBA 14: ORDEN DE VALIDACIÓN

    // Comprueba que el usuario se bloquee antes de consultar
    // su consentimiento y que se respete el orden establecido.
    @Test
    void debeBloquearUsuarioAntesDeConsultarConsentimiento() {

        prepararConsentimiento(true);

        servicio.exigirConsentimientoParaNuevoPedido(
                ID_CLIENTE
        );

        // Permite verificar el orden de las llamadas.
        var orden = inOrder(
                usuarios,
                politicas,
                autorizaciones
        );

        // Primero se bloquea al usuario.
        orden.verify(usuarios)
                .buscarPorIdConBloqueo(ID_CLIENTE);

        // Después se consulta la política vigente.
        orden.verify(politicas)
                .obtenerPoliticaVigente();

        // Se bloquea la política seleccionada.
        orden.verify(politicas)
                .bloquearParaConsentimiento(ID_POLITICA);

        // Se comprueba nuevamente su vigencia.
        orden.verify(politicas)
                .instanteConsentimiento(ID_POLITICA);

        // Finalmente se consulta el consentimiento del cliente.
        orden.verify(autorizaciones)
                .tieneConsentimientoEfectivo(eq(ID_CLIENTE), any(PoliticaPrivacidad.class));
    }

    // PRUEBA 15: IDENTIFICADORES INVÁLIDOS

    // Comprueba que se rechacen identificadores nulos,
    // iguales a cero o negativos.
    @Test
    void debeRechazarIdentificadoresInvalidos() {

        // Identificadores que no deben ser aceptados.
        Long[] identificadores = {
                null,
                0L,
                -1L
        };

        // Comprueba individualmente cada identificador.
        for (Long id : identificadores) {

            assertThrows(
                    IllegalArgumentException.class,
                    () -> servicio
                            .exigirConsentimientoParaNuevoPedido(id)
            );
        }

        // Verifica que no se consulte la base de datos
        // utilizando identificadores inválidos.
        verifyNoInteractions(usuarios);
    }
}