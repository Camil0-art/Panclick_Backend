package com.panclick.usuarios.service;

// Herramientas para manejar fechas y horas.
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

// Herramientas para manejar colecciones.
import java.util.List;

// Componentes de Spring Security.
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

// Componentes para gestionar servicios y transacciones.
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

// Identidad del usuario autenticado.
import com.panclick.security.UsuarioAutenticado;

// DTO del módulo de usuarios.
import com.panclick.usuarios.dto.HistorialAutorizacionDTO;
import com.panclick.usuarios.dto.PaginaConsulta;

// Entidades y enumeraciones del módulo de usuarios.
import com.panclick.usuarios.model.AutorizacionTratamiento;
import com.panclick.usuarios.model.MedioAutorizacion;
import com.panclick.usuarios.model.PoliticaPrivacidad;
import com.panclick.usuarios.model.Usuario;

// Repositorios del módulo de usuarios.
import com.panclick.usuarios.repository.AutorizacionTratamientoRepository;
import com.panclick.usuarios.repository.UsuarioRepository;

// Servicio encargado de gestionar las autorizaciones
// del tratamiento de datos personales.
//
// Conserva las evidencias históricas del consentimiento,
// controla los permisos y registra las revocaciones.
//
// Las operaciones son de solo lectura por defecto.
// Las escrituras utilizan transacciones independientes
// cuando no existe una transacción superior.
@Service
@Transactional(readOnly = true)
public class AutorizacionTratamientoService {


    // CONFIGURACIÓN

    // Zona horaria oficial utilizada por Panclick.
    private static final ZoneId ZONA_HORARIA =
            ZoneId.of("America/Bogota");


    // DEPENDENCIAS

    // Repositorio encargado de gestionar las autorizaciones.
    private final AutorizacionTratamientoRepository
            autorizacionRepository;

    // Repositorio encargado de consultar y bloquear usuarios.
    private final UsuarioRepository usuarioRepository;

    // Servicio encargado de validar las políticas de privacidad.
    private final PoliticaPrivacidadService
            politicaPrivacidadService;

    // Reloj utilizado para registrar fechas y horas.
    //
    // Permite mantener coherencia temporal con el servicio
    // de políticas y facilita las pruebas automatizadas.
    private final Clock reloj;


    // CONSTRUCTOR

    // Recibe las dependencias administradas por Spring.
    public AutorizacionTratamientoService(
            AutorizacionTratamientoRepository autorizacionRepository,
            UsuarioRepository usuarioRepository,
            PoliticaPrivacidadService politicaPrivacidadService,
            Clock reloj) {

        this.autorizacionRepository = autorizacionRepository;

        this.usuarioRepository = usuarioRepository;

        this.politicaPrivacidadService =
                politicaPrivacidadService;

        // Garantiza que el reloj utilice la zona de Colombia.
        this.reloj = reloj.withZone(ZONA_HORARIA);
    }


    // REGISTRO INICIAL DE AUTORIZACIONES

    // Registra el consentimiento durante la creación
    // de una nueva cuenta de usuario.
    //
    // No exige autenticación porque el usuario todavía
    // no ha completado el proceso de registro.
    //
    // Este método es exclusivamente de uso interno.
    // No debe exponerse directamente en un controlador.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void registrarAutorizacionInicial(
            Long idUsuario,
            Long idPolitica,
            boolean autorizaTratamientoDatos) {

        registrarAutorizacion(
                idUsuario,
                idPolitica,
                autorizaTratamientoDatos,
                MedioAutorizacion.REGISTRO_WEB
        );
    }

    // ACTUALIZACIÓN DEL CONSENTIMIENTO

    // Registra una nueva autorización mediante la aplicación web.
    //
    // No modifica ni reutiliza autorizaciones anteriores.
    //
    // El usuario debe aceptar expresamente el tratamiento
    // de sus datos personales.
    @PreAuthorize("isAuthenticated()")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void actualizarAutorizacion(
            Long idUsuario,
            Long idPolitica,
            boolean autorizaTratamientoDatos) {

        // Comprueba que el usuario esté realizando
        // la operación exclusivamente sobre su cuenta.
        validarIdentidad(idUsuario);

        registrarAutorizacion(
                idUsuario,
                idPolitica,
                autorizaTratamientoDatos,
                MedioAutorizacion.ACTUALIZACION_WEB
        );
    }


    // REGISTRO INTERNO DE AUTORIZACIONES

    // Valida y almacena una nueva evidencia de consentimiento.
    private void registrarAutorizacion(
            Long idUsuario,
            Long idPolitica,
            boolean autorizaTratamientoDatos,
            MedioAutorizacion medio) {

        // Comprueba que los identificadores sean válidos.
        validarIdentificador(idUsuario, "usuario");

        validarIdentificador(idPolitica, "política");

        // Exige una aceptación expresa del tratamiento.
        if (!autorizaTratamientoDatos) {

            throw new IllegalArgumentException(
                    "Debes autorizar el tratamiento de datos personales"
            );
        }

        // Bloquea al usuario para serializar las operaciones
        // relacionadas con sus autorizaciones.
        Usuario usuario =
                buscarUsuarioConBloqueo(idUsuario);

        // Comprueba que la cuenta continúe activa.
        validarUsuarioActivo(usuario);

        // Bloquea la política seleccionada para impedir
        // modificaciones incompatibles durante el registro.
        PoliticaPrivacidad politica =
                politicaPrivacidadService
                        .bloquearParaConsentimiento(idPolitica);

        // Una aceptación vigente del mismo ámbito hace innecesaria otra evidencia.
        if (autorizacionRepository.tieneConsentimientoEfectivo(idUsuario, politica)) {

            throw new ConflictoPrivacidadException(
                    "Ya existe una autorización activa para este ámbito"
            );
        }

        // Obtiene exactamente el instante utilizado para
        // comprobar que la política continúa vigente.
        //
        // La fecha se obtiene después de adquirir los bloqueos.
        LocalDateTime fechaAutorizacion =
                politicaPrivacidadService
                        .instanteConsentimiento(idPolitica);

        // Crea una nueva evidencia de consentimiento.
        AutorizacionTratamiento autorizacion =
                new AutorizacionTratamiento();

        // Establece el usuario titular.
        autorizacion.setUsuario(usuario);

        // Establece la política de privacidad aceptada.
        autorizacion.setPolitica(politica);

        // Establece el medio utilizado para autorizar.
        autorizacion.setMedioAutorizacion(medio);

        // Conserva la fecha original de autorización.
        autorizacion.setFechaAutorizacion(fechaAutorizacion);

        // Conserva el texto original del consentimiento.
        autorizacion.setTextoAutorizacion(
                generarTextoAutorizacion(politica)
        );

        // Guarda una nueva autorización sin modificar
        // las evidencias históricas existentes.
        autorizacionRepository.save(autorizacion);
    }


    // CONSULTA DE AUTORIZACIÓN VIGENTE

    // Comprueba si el usuario tiene una autorización
    // sin revocar para la política actualmente vigente.
    //
    // Permite la consulta al titular o al administrador.
    @PreAuthorize("isAuthenticated()")
    public boolean tieneAutorizacionVigente(
            Long idUsuario) {

        // Comprueba los permisos antes de consultar.
        validarTitularOAdministrador(idUsuario);

        // Obtiene la política actualmente vigente.
        PoliticaPrivacidad politica =
                politicaPrivacidadService
                        .obtenerPoliticaVigente();

        // Comprueba la existencia de una autorización
        // que todavía no haya sido revocada.
        return autorizacionRepository.tieneConsentimientoEfectivo(idUsuario, politica);
    }


    // CONSULTA DEL HISTORIAL

    // Consulta el historial completo de autorizaciones.
    //
    // Incluye las autorizaciones activas y revocadas.
    //
    // Se conserva por compatibilidad con los componentes
    // internos existentes.
    @PreAuthorize("isAuthenticated()")
    public List<AutorizacionTratamiento> consultarHistorial(
            Long idUsuario) {

        // Impide consultar historiales sin autorización.
        validarTitularOAdministrador(idUsuario);

        return autorizacionRepository
                .findByUsuario_IdUsuarioOrderByFechaAutorizacionDesc(
                        idUsuario
                );
    }

    // Consulta el historial mediante una proyección paginada.
    //
    // Evita entregar entidades completas al frontend.
    @PreAuthorize("isAuthenticated()")
    public List<HistorialAutorizacionDTO> historial(
            Long idUsuario,
            int pagina,
            int cantidad) {

        // Comprueba que el solicitante tenga permisos.
        validarTitularOAdministrador(idUsuario);

        // Consulta únicamente la página solicitada.
        return autorizacionRepository.consultarEvidencia(
                idUsuario,
                PaginaConsulta.de(
                        pagina,
                        cantidad,
                        "idAutorizacion"
                )
        );
    }


    // CONSULTA DE AUTORIZACIONES NO REVOCADAS

    // Consulta las autorizaciones que no han sido revocadas.
    //
    // Una autorización no revocada no necesariamente
    // corresponde a la política actualmente vigente.
    @PreAuthorize("isAuthenticated()")
    public List<AutorizacionTratamiento>
            consultarAutorizacionesActivas(
                    Long idUsuario) {

        // Comprueba los permisos del solicitante.
        validarTitularOAdministrador(idUsuario);

        return autorizacionRepository
                .findByUsuario_IdUsuarioAndFechaRevocacionIsNull(
                        idUsuario
                );
    }


    // REVOCACIÓN DEL CONSENTIMIENTO

    // Registra la revocación de una autorización.
    //
    // Conserva los datos originales del consentimiento.
    // No elimina usuarios, autorizaciones ni historiales.
    //
    // La revocación solamente puede ser registrada
    // por el titular o un administrador autorizado.
    @PreAuthorize("isAuthenticated()")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void revocarAutorizacion(
            Long idAutorizacion,
            Long idUsuarioResponsable,
            String motivo) {

        // Comprueba la identidad real del responsable.
        validarIdentidad(idUsuarioResponsable);

        // Comprueba que el identificador sea válido.
        validarIdentificador(
                idAutorizacion,
                "autorización"
        );

        // Valida y normaliza el motivo de revocación.
        String motivoNormalizado =
                validarMotivoRevocacion(motivo);

        // Busca la autorización solicitada.
        //
        // Utiliza una respuesta genérica para evitar
        // revelar la existencia de autorizaciones ajenas.
        AutorizacionTratamiento autorizacion =
                autorizacionRepository
                        .findById(idAutorizacion)
                        .orElseThrow(() ->
                                new AccessDeniedException(
                                        "Recurso no disponible"
                                )
                        );

        // Obtiene el identificador del titular.
        Long idUsuario =
                autorizacion.getUsuario().getIdUsuario();

        // Obtiene la identidad autenticada.
        UsuarioAutenticado autenticado =
                obtenerUsuarioAutenticado();

        // Comprueba los permisos iniciales antes
        // de adquirir los bloqueos de usuarios.
        if (!idUsuario.equals(idUsuarioResponsable)
                && !"ADMINISTRADOR".equals(
                        autenticado.getRol()
                )) {

            throw new AccessDeniedException(
                    "Recurso no disponible"
            );
        }

        // Variables para almacenar los usuarios bloqueados.
        Usuario titular;

        Usuario responsable;

        // Si el titular registra su propia revocación,
        // solamente se bloquea su cuenta.
        if (idUsuario.equals(idUsuarioResponsable)) {

            titular = buscarUsuarioConBloqueo(idUsuario);

            responsable = titular;

        } else if (
                idUsuario.compareTo(idUsuarioResponsable) < 0
        ) {

            // Conserva el orden ascendente de bloqueos.
            titular = buscarUsuarioConBloqueo(idUsuario);

            responsable = buscarUsuarioConBloqueo(
                    idUsuarioResponsable
            );

        } else {

            // Mantiene el mismo orden de adquisición
            // de bloqueos para reducir bloqueos cruzados.
            responsable = buscarUsuarioConBloqueo(
                    idUsuarioResponsable
            );

            titular = buscarUsuarioConBloqueo(idUsuario);
        }

        // Comprueba que el responsable continúe activo
        // después de adquirir los bloqueos.
        validarUsuarioActivo(responsable);

        // Comprueba si el responsable es el titular.
        boolean esTitular =
                titular.getIdUsuario()
                        .equals(responsable.getIdUsuario());

        // Comprueba los permisos administrativos actuales.
        boolean esAdministrador =
                tienePermisoAdministrativo(
                        autenticado,
                        responsable
                );

        // Impide revocaciones realizadas por terceros
        // que no tengan permisos administrativos.
        if (!esTitular && !esAdministrador) {

            throw new AccessDeniedException(
                    "No tienes permiso para revocar esta autorización"
            );
        }

        // Obtiene la fecha actual utilizando el reloj
        // compartido por los servicios de seguridad.
        //
        // La fecha se obtiene después de adquirir los bloqueos.
        LocalDateTime fechaActual = obtenerFechaActual();

        // Bajo el bloqueo del titular identifica qué evidencia controla actualmente el ámbito.
        var vigenteDelGrupo = autorizacionRepository
                .ultimaDecision(idUsuario, autorizacion.getPolitica().obtenerAmbitoConsentimiento(), true)
                .filter(evidencia -> !idAutorizacion.equals(evidencia.getIdAutorizacion())
                        && evidencia.getFechaRevocacion() == null);

        // Registra la revocación de forma condicional.
        //
        // El repositorio impide sobrescribir revocaciones
        // anteriores o registrar fechas inconsistentes.
        int registrosActualizados =
                autorizacionRepository.revocarAutorizacion(
                        idAutorizacion,
                        fechaActual,
                        motivoNormalizado,
                        responsable
                );

        // Comprueba que se haya actualizado
        // exactamente una autorización.
        if (registrosActualizados != 1) {

            throw new ConflictoPrivacidadException(
                    "No fue posible revocar la autorización"
            );
        }

        // Si se eligió una evidencia anterior activa, revoca también la que controla el ámbito.
        // Ambas actualizaciones conservan sus datos originales y comparten el rollback.
        if (vigenteDelGrupo.isPresent()
                && autorizacionRepository.revocarAutorizacion(vigenteDelGrupo.get().getIdAutorizacion(),
                        fechaActual, motivoNormalizado, responsable) != 1) {
            throw new ConflictoPrivacidadException("No fue posible revocar el consentimiento del ámbito");
        }
    }


    // VALIDACIONES DE REVOCACIÓN

    // Valida y normaliza el motivo de revocación.
    private String validarMotivoRevocacion(String motivo) {

        // Comprueba que el motivo sea obligatorio.
        if (motivo == null || motivo.isBlank()) {

            throw new IllegalArgumentException(
                    "El motivo de revocación es obligatorio"
            );
        }

        // Elimina espacios al inicio y al final.
        String motivoNormalizado = motivo.strip();

        // Comprueba la cantidad de caracteres Unicode.
        if (motivoNormalizado.codePointCount(
                0,
                motivoNormalizado.length()
        ) > 500) {

            throw new IllegalArgumentException(
                    "El motivo no puede superar 500 caracteres"
            );
        }

        return motivoNormalizado;
    }


    // MANEJO DE FECHAS Y HORAS

    // Obtiene la fecha y hora actual de Colombia.
    //
    // Utiliza precisión de segundos para mantener
    // coherencia con el servicio de políticas de privacidad.
    private LocalDateTime obtenerFechaActual() {

        return LocalDateTime.now(reloj)
                .truncatedTo(ChronoUnit.SECONDS);
    }

    // VALIDACIÓN DE IDENTIDAD

    // Obtiene la identidad almacenada por Spring Security.
    private UsuarioAutenticado obtenerUsuarioAutenticado() {

        Authentication autenticacion =
                SecurityContextHolder.getContext()
                        .getAuthentication();

        // Comprueba que exista una autenticación válida.
        if (autenticacion == null
                || !autenticacion.isAuthenticated()
                || !(autenticacion.getPrincipal()
                        instanceof UsuarioAutenticado usuario)) {

            throw new AccessDeniedException(
                    "Debes iniciar sesión"
            );
        }

        return usuario;
    }

    // Comprueba que el identificador recibido corresponda
    // al usuario que realmente inició sesión.
    private void validarIdentidad(Long idUsuario) {

        UsuarioAutenticado usuario =
                obtenerUsuarioAutenticado();

        // Impide realizar operaciones utilizando
        // el identificador de otra persona.
        if (!usuario.getIdUsuario().equals(idUsuario)) {

            throw new AccessDeniedException(
                    "No tienes permisos para realizar esta operación"
            );
        }
    }


    // VALIDACIÓN DE PERMISOS

    // Comprueba si el solicitante es el titular
    // o un administrador autorizado.
    private void validarTitularOAdministrador(
            Long idUsuario) {

        // Obtiene la identidad real del solicitante.
        UsuarioAutenticado autenticado =
                obtenerUsuarioAutenticado();

        // Comprueba que el identificador solicitado sea válido.
        validarIdentificador(idUsuario, "usuario");

        // Consulta la información actual del responsable.
        Usuario responsable =
                usuarioRepository
                        .findById(autenticado.getIdUsuario())
                        .orElseThrow(() ->
                                new AccessDeniedException(
                                        "El usuario autenticado no existe"
                                )
                        );

        // Comprueba que la cuenta continúe activa.
        validarUsuarioActivo(responsable);

        // Comprueba si está consultando sus propios datos.
        boolean esTitular =
                autenticado.getIdUsuario().equals(idUsuario);

        // Comprueba si posee permisos administrativos.
        boolean esAdministrador =
                tienePermisoAdministrativo(
                        autenticado,
                        responsable
                );

        // Rechaza el acceso cuando no se cumplen
        // las condiciones de autorización.
        if (!esTitular && !esAdministrador) {

            throw new AccessDeniedException(
                    "No tienes permisos para consultar estas autorizaciones"
            );
        }
    }

    // Comprueba el rol de la sesión y el rol actual
    // almacenado en MySQL.
    private boolean tienePermisoAdministrativo(
            UsuarioAutenticado autenticado,
            Usuario usuario) {

        return autenticado.getIdUsuario()
                        .equals(usuario.getIdUsuario())

                && Boolean.TRUE.equals(
                        usuario.getEstaActivo()
                )

                && Boolean.TRUE.equals(
                        usuario.getCorreoVerificado()
                )

                && "ADMINISTRADOR".equals(
                        autenticado.getRol()
                )

                && usuario.getRol() != null

                && "ADMINISTRADOR".equals(
                        usuario.getRol().getNombre()
                );
    }


    // VALIDACIONES GENERALES

    // Comprueba que la cuenta del usuario continúe activa.
    private void validarUsuarioActivo(Usuario usuario) {

        if (!Boolean.TRUE.equals(usuario.getEstaActivo())) {

            throw new AccessDeniedException(
                    "La cuenta se encuentra desactivada"
            );
        }
    }

    // Comprueba que un identificador sea válido.
    private void validarIdentificador(
            Long identificador,
            String recurso) {

        if (identificador == null || identificador <= 0) {

            throw new IllegalArgumentException(
                    "El identificador de "
                            + recurso
                            + " no es válido"
            );
        }
    }

    // Busca y bloquea al usuario durante
    // las operaciones críticas.
    private Usuario buscarUsuarioConBloqueo(
            Long idUsuario) {

        return usuarioRepository
                .buscarPorIdConBloqueo(idUsuario)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "El usuario no existe"
                        )
                );
    }


    // GENERACIÓN DE EVIDENCIAS

    // Genera el texto del consentimiento incluyendo
    // la versión de la política de privacidad aceptada.
    //
    // El texto se conserva en la autorización original.
    private String generarTextoAutorizacion(
            PoliticaPrivacidad politica) {

        return "Autorizo expresamente el tratamiento de mis "
                + "datos personales conforme a la política "
                + "de privacidad de Panclick, versión "
                + politica.getVersion()
                + ".";
    }
}
