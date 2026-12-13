package com.panclick.security;

import com.panclick.usuarios.model.Rol;
import com.panclick.usuarios.model.Usuario;
import com.panclick.usuarios.repository.RecuperacionContrasenaRepository;
import com.panclick.usuarios.repository.UsuarioRepository;
import com.panclick.usuarios.repository.VerificacionCorreoRepository;
import com.panclick.usuarios.service.AutorizacionTratamientoService;
import com.panclick.usuarios.service.ContrasenaService;
import com.panclick.usuarios.service.PoliticaPrivacidadService;
import com.panclick.usuarios.service.RolService;
import com.panclick.usuarios.service.UsuarioService;
import com.panclick.usuarios.service.VerificacionCorreoService;
import jakarta.persistence.EntityManager;
import jakarta.validation.Validator;
import java.time.Clock;
import java.util.Optional;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.sql.Connection;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// Prueba las notificaciones reales de commit y rollback sobre una conexión JDBC simulada.
class RegistroSesionesTest {
    private final RegistroSesiones registro = new RegistroSesiones();
    private TransactionTemplate transacciones;

    // Crea un gestor independiente por caso para evitar sincronizaciones compartidas.
    @BeforeEach void preparar() throws Exception {
        DataSource fuente = mock(DataSource.class);
        when(fuente.getConnection()).thenReturn(mock(Connection.class));
        transacciones = new TransactionTemplate(new DataSourceTransactionManager(fuente));
    }

    // CP-REV-01. El commit revoca todas las sesiones anteriores y conserva otros titulares.
    @Test void revocarAlConfirmar() {
        var primera = sesion(1L);
        var segunda = sesion(1L);
        var ajena = sesion(2L);
        transacciones.executeWithoutResult(tx -> {
            registro.revocarAlConfirmar(1L);
            assertFalse(primera.isInvalid());
        });
        assertTrue(primera.isInvalid());
        assertTrue(segunda.isInvalid());
        assertFalse(ajena.isInvalid());
    }

    // CP-REV-02. Un rollback de la operación administrativa conserva la autenticación.
    @Test void conservarAlRevertir() {
        var anterior = sesion(1L);
        transacciones.executeWithoutResult(tx -> {
            registro.revocarAlConfirmar(1L);
            tx.setRollbackOnly();
        });
        assertFalse(anterior.isInvalid());
    }

    // CP-REV-03. Un login que no logra confirmar la transacción pierde su sesión.
    @Test void invalidarLoginRevertido() {
        var candidata = new MockHttpSession();
        transacciones.executeWithoutResult(tx -> {
            registro.registrar(1L, candidata);
            tx.setRollbackOnly();
        });
        assertTrue(candidata.isInvalid());
    }

    // CP-REV-04. Un cierre concurrente y una sesión posterior a la captura son independientes.
    @Test void respetarCierreYRegistroPosterior() {
        var anterior = sesion(1L);
        var nueva = new MockHttpSession();
        transacciones.executeWithoutResult(tx -> {
            registro.revocarAlConfirmar(1L);
            anterior.invalidate();
            registro.registrar(1L, nueva);
        });
        assertFalse(nueva.isInvalid());
    }

    // CP-REV-05. Una degradación real del servicio retira las sesiones con permisos antiguos.
    @Test void degradarAdministradorRevocaSuSesion() {
        var usuarios = mock(UsuarioRepository.class);
        var roles = mock(RolService.class);
        var verificaciones = mock(VerificacionCorreoRepository.class);
        var recuperaciones = mock(RecuperacionContrasenaRepository.class);
        var cambios = new CambiosSeguridad(registro, verificaciones, recuperaciones, Clock.systemUTC());
        var servicio = new UsuarioService(cambios, usuarios, roles,
                mock(ContrasenaService.class),
                mock(PoliticaPrivacidadService.class),
                mock(AutorizacionTratamientoService.class),
                mock(VerificacionCorreoService.class),
                mock(EntityManager.class), mock(Validator.class));
        var administrador = new Rol();
        administrador.setIdRol(1L);
        administrador.setNombre("ADMINISTRADOR");
        var cliente = new Rol();
        cliente.setIdRol(3L);
        cliente.setNombre("CLIENTE");
        var actor = titular(1L, administrador);
        var afectado = titular(2L, administrador);
        when(usuarios.buscarPorIdConBloqueo(1L)).thenReturn(Optional.of(actor));
        when(usuarios.buscarPorIdConBloqueo(2L)).thenReturn(Optional.of(afectado));
        when(roles.buscarPorId(3L)).thenReturn(cliente);
        var anterior = sesion(2L);
        var principal = new UsuarioAutenticado(1L, "actor@example.invalid", "ADMINISTRADOR");
        var contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(UsernamePasswordAuthenticationToken
                .authenticated(principal, null, principal.getAuthorities()));
        SecurityContextHolder.setContext(contexto);
        try {
            transacciones.executeWithoutResult(tx -> {
                servicio.asignarRol(2L, 3L, 1L);
                assertFalse(anterior.isInvalid());
            });
            assertTrue(anterior.isInvalid());
            assertEquals("CLIENTE", afectado.getRol().getNombre());
            verify(recuperaciones).invalidarTokensVigentes(eq(2L), any());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    // Construye una cuenta operativa para comprobar ambos lados de la autorización.
    private Usuario titular(long id, Rol rol) {
        var usuario = new Usuario();
        usuario.setIdUsuario(id);
        usuario.setEstaActivo(true);
        usuario.setCorreoVerificado(true);
        usuario.setRol(rol);
        return usuario;
    }

    // Vincula una sesión aislada al usuario ficticio indicado.
    private MockHttpSession sesion(long id) {
        var sesion = new MockHttpSession();
        registro.registrar(id, sesion);
        return sesion;
    }
}
