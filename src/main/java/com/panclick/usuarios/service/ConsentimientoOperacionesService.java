package com.panclick.usuarios.service;

// Componentes de Spring Security.
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

// Componentes para gestionar servicios y transacciones.
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

// Identidad del usuario autenticado.
import com.panclick.security.UsuarioAutenticado;

// Entidades del módulo de usuarios.
import com.panclick.usuarios.model.Usuario;
import com.panclick.usuarios.model.PoliticaPrivacidad;

// Repositorios del módulo de usuarios.
import com.panclick.usuarios.repository.UsuarioRepository;
import com.panclick.usuarios.repository.AutorizacionTratamientoRepository;

// Servicio encargado de comprobar el consentimiento
// requerido para iniciar nuevas operaciones comerciales.
//
// No elimina cuentas, pedidos ni comprobantes.
// No restringe la consulta de información histórica.
//
// Debe utilizarse dentro de la transacción que
// confirma un nuevo pedido del cliente.
@Service
public class ConsentimientoOperacionesService {


    // DEPENDENCIAS

    private final UsuarioRepository usuarioRepository;

    private final AutorizacionTratamientoRepository
            autorizacionRepository;

    private final PoliticaPrivacidadService politicaService;


    // CONSTRUCTOR

    public ConsentimientoOperacionesService(
            UsuarioRepository usuarioRepository,
            AutorizacionTratamientoRepository autorizacionRepository,
            PoliticaPrivacidadService politicaService) {

        this.usuarioRepository = usuarioRepository;

        this.autorizacionRepository = autorizacionRepository;

        this.politicaService = politicaService;
    }

    // VALIDACIÓN PARA NUEVOS PEDIDOS

    // Comprueba que el cliente pueda confirmar un nuevo pedido.
    //
    // MANDATORY exige que exista una transacción superior.
    //
    // El servicio de pedidos deberá iniciar una transacción
    // de escritura con aislamiento READ_COMMITTED.
    //
    // Los bloqueos permanecerán activos hasta finalizar
    // la transacción que confirma el pedido.
    @PreAuthorize("hasRole('CLIENTE')")
    @Transactional(propagation = Propagation.MANDATORY)
    public void exigirConsentimientoParaNuevoPedido(
            Long idUsuario) {

        // Comprueba la identidad real del cliente.
        validarIdentidad(idUsuario);

        // Comprueba las condiciones de la transacción.
        validarTransaccion();

        // Bloquea al usuario para coordinar la confirmación
        // del pedido con las posibles revocaciones.
        Usuario usuario = usuarioRepository
                .buscarPorIdConBloqueo(idUsuario)
                .orElseThrow(() ->
                        new AccessDeniedException(
                                "La cuenta no está disponible"
                        )
                );

        // Comprueba que la cuenta continúe activa.
        if (!Boolean.TRUE.equals(usuario.getEstaActivo())) {

            throw new AccessDeniedException(
                    "La cuenta se encuentra desactivada"
            );
        }

        // Comprueba que el correo esté verificado.
        if (!Boolean.TRUE.equals(
                usuario.getCorreoVerificado())) {

            throw new AccessDeniedException(
                    "Debes verificar tu correo electrónico"
            );
        }

        // Comprueba el rol actual almacenado en MySQL.
        if (usuario.getRol() == null
                || !"CLIENTE".equals(
                        usuario.getRol().getNombre())) {

            throw new AccessDeniedException(
                    "La cuenta no tiene permisos de cliente"
            );
        }

        // Obtiene la política actualmente vigente.
        PoliticaPrivacidad politica =
                politicaService.obtenerPoliticaVigente();

        Long idPolitica = politica.getIdPolitica();

        // Adquiere un bloqueo compartido sobre la política.
        politicaService.bloquearParaConsentimiento(idPolitica);

        // Comprueba nuevamente su vigencia después
        // de adquirir los bloqueos correspondientes.
        politicaService.instanteConsentimiento(idPolitica);

        // La última decisión del ámbito se lee bajo el bloqueo del titular.
        if (!autorizacionRepository.tieneConsentimientoEfectivo(idUsuario, politica)) {

            throw new AccessDeniedException(
                    "Debes autorizar el tratamiento de datos "
                    + "personales antes de confirmar un nuevo pedido"
            );
        }
    }


    // VALIDACIÓN DE IDENTIDAD

    // Comprueba que el cliente autenticado corresponda
    // al titular del nuevo pedido.
    private void validarIdentidad(Long idUsuario) {

        if (idUsuario == null || idUsuario <= 0) {

            throw new IllegalArgumentException(
                    "El identificador del usuario no es válido"
            );
        }

        Authentication autenticacion =
                SecurityContextHolder.getContext()
                        .getAuthentication();

        if (autenticacion == null
                || !autenticacion.isAuthenticated()
                || !(autenticacion.getPrincipal()
                        instanceof UsuarioAutenticado principal)) {

            throw new AccessDeniedException(
                    "Debes iniciar sesión"
            );
        }

        if (!idUsuario.equals(principal.getIdUsuario())
                || !"CLIENTE".equals(principal.getRol())) {

            throw new AccessDeniedException(
                    "No tienes permisos para realizar esta operación"
            );
        }
    }

    // VALIDACIÓN TRANSACCIONAL

    // Impide utilizar la validación fuera de una transacción
    // adecuada para confirmar un nuevo pedido.
    private void validarTransaccion() {

        if (!TransactionSynchronizationManager
                .isActualTransactionActive()) {

            throw new IllegalStateException(
                    "La operación requiere una transacción activa"
            );
        }

        if (TransactionSynchronizationManager
                .isCurrentTransactionReadOnly()) {

            throw new IllegalStateException(
                    "La operación requiere una transacción de escritura"
            );
        }

        Integer aislamiento =
                TransactionSynchronizationManager
                        .getCurrentTransactionIsolationLevel();

        // Evita consultar el consentimiento utilizando
        // una instantánea anterior de REPEATABLE_READ.
        if (!Integer.valueOf(
                java.sql.Connection.TRANSACTION_READ_COMMITTED
        ).equals(aislamiento)) {

            throw new IllegalStateException(
                    "La operación requiere aislamiento READ_COMMITTED"
            );
        }
    }
}
