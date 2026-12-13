package com.panclick.usuarios.service;

// Herramientas para controlar errores de persistencia.
import java.sql.SQLException;
import org.springframework.dao.DataIntegrityViolationException;

// Herramientas para manejar fechas, colecciones y resultados opcionales.
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

// Componentes de persistencia y validación.
import jakarta.persistence.EntityManager;
import jakarta.validation.Validator;

// Componentes de seguridad de Spring.
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

// Componentes para gestionar servicios y transacciones.
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

// Componentes de seguridad de Panclick.
import com.panclick.security.CambiosSeguridad;
import com.panclick.security.UsuarioAutenticado;

// DTO del módulo de usuarios.
import com.panclick.usuarios.dto.ActualizarPerfilDTO;
import com.panclick.usuarios.dto.PaginaConsulta;
import com.panclick.usuarios.dto.RolRespuestaDTO;
import com.panclick.usuarios.dto.RegistroUsuarioDTO;
import com.panclick.usuarios.dto.UsuarioRespuestaDTO;

// Entidades del módulo de usuarios.
import com.panclick.usuarios.model.MedioDeclaracionMayoriaEdad;
import com.panclick.usuarios.model.Rol;
import com.panclick.usuarios.model.Usuario;

// Repositorio de usuarios.
import com.panclick.usuarios.repository.UsuarioRepository;

// Gestiona el registro, los perfiles y la administración de usuarios.
// Service permite que Spring gestione esta clase.
// Transactional establece transacciones de consulta por defecto.
@Service
@Transactional(readOnly = true)
public class UsuarioService {

    // Zona horaria utilizada para registrar las fechas.
    private static final ZoneId ZONA_HORARIA =
            ZoneId.of("America/Bogota");

    // Repositorio para consultar y guardar usuarios.
    private final UsuarioRepository usuarioRepository;

    // Servicio encargado de consultar los roles.
    private final RolService rolService;

    // Servicio encargado de validar y proteger contraseñas.
    private final ContrasenaService contrasenaService;

    // Servicio encargado de consultar las políticas de privacidad.
    private final PoliticaPrivacidadService
            politicaPrivacidadService;

    // Servicio encargado de registrar las autorizaciones.
    private final AutorizacionTratamientoService
            autorizacionTratamientoService;

    // Servicio encargado de verificar los correos electrónicos.
    private final VerificacionCorreoService
            verificacionCorreoService;

    // Permite actualizar los datos de una entidad desde MySQL.
    private final EntityManager entityManager;

    // Permite comprobar las restricciones de los DTO.
    private final Validator validator;

    // Coordina la seguridad cuando cambian las credenciales o permisos.
    private final CambiosSeguridad cambiosSeguridad;

    // Reúne las dependencias del servicio.
    public UsuarioService(
            CambiosSeguridad cambiosSeguridad,
            UsuarioRepository usuarioRepository,
            RolService rolService,
            ContrasenaService contrasenaService,
            PoliticaPrivacidadService politicaPrivacidadService,
            AutorizacionTratamientoService autorizacionTratamientoService,
            VerificacionCorreoService verificacionCorreoService,
            EntityManager entityManager,
            Validator validator) {

        this.cambiosSeguridad = cambiosSeguridad;
        this.usuarioRepository = usuarioRepository;
        this.rolService = rolService;
        this.contrasenaService = contrasenaService;
        this.politicaPrivacidadService = politicaPrivacidadService;
        this.autorizacionTratamientoService = autorizacionTratamientoService;
        this.verificacionCorreoService = verificacionCorreoService;
        this.entityManager = entityManager;
        this.validator = validator;
    }

    // Distingue internamente una duplicación de correo
    // sin revelar la existencia de la cuenta en la respuesta HTTP.
    public static class CorreoRegistradoException
            extends IllegalArgumentException {
    }

    // Resultado interno del registro de un usuario.
    // Contiene los datos del usuario y su token de verificación.
    public record ResultadoRegistro(
            UsuarioRespuestaDTO usuario,
            String tokenVerificacion) {

        // Evita mostrar datos sensibles al imprimir el objeto.
        @Override
        public String toString() {

            return "ResultadoRegistro[datos protegidos]";
        }
    }

    // Representa los dos usuarios bloqueados durante
    // una operación administrativa.
    // Conserva la distinción entre el responsable y el objetivo,
    // independientemente del orden de adquisición de los bloqueos.
    private record UsuariosBloqueados(
            Usuario administrador,
            Usuario usuario) {
    }

    // =========================================================
    // REGISTRO DE USUARIOS
    // =========================================================

    // Registra un nuevo cliente sin exigir una sesión iniciada.
    // La transacción permite guardar todos los datos conjuntamente.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ResultadoRegistro registrarUsuario(
            RegistroUsuarioDTO datos) {

        // Comprueba que los datos recibidos sean válidos.
        validarDTO(datos);

        // Elimina espacios innecesarios y normaliza los datos.
        String nombre = normalizarNombre(datos.nombre());

        String apellido = normalizarNombre(datos.apellido());

        String correo = normalizarCorreo(datos.correo());

        validarTelefono(datos.telefono());

        // Comprueba que ambas contraseñas coincidan.
        contrasenaService.validarConfirmacion(
                datos.contrasena(),
                datos.confirmarContrasena()
        );

        // Genera el hash seguro de la contraseña.
        String hashContrasena =
                contrasenaService.generarHash(
                        datos.contrasena()
                );

        // Exige la declaración de mayoría de edad.
        if (!datos.declaraMayoriaDeEdad()) {

            throw new IllegalArgumentException(
                    "Debes declarar que eres mayor de edad"
            );
        }

        // Exige la autorización del tratamiento de datos.
        if (!datos.autorizaTratamientoDatos()) {

            throw new IllegalArgumentException(
                    "Debes autorizar el tratamiento de datos"
            );
        }

        // Comprueba que la política aceptada esté vigente.
        politicaPrivacidadService.validarPoliticaVigente(
                datos.idPolitica()
        );

        // Comprueba los requisitos y BCrypt también
        // para un correo previamente registrado.
        if (usuarioRepository.existsByCorreo(correo)) {

            throw new CorreoRegistradoException();
        }

        // Todo registro público recibe únicamente el rol CLIENTE.
        Rol rolCliente =
                rolService.buscarPorNombre("CLIENTE");

        // Crea la entidad que se almacenará en MySQL.
        Usuario usuario = new Usuario();

        usuario.setNombre(nombre);
        usuario.setApellido(apellido);
        usuario.setCorreo(correo);
        usuario.setTelefono(datos.telefono());
        usuario.setHashContrasena(hashContrasena);
        usuario.setRol(rolCliente);

        // Estado inicial de la cuenta.
        usuario.setEstaActivo(true);
        usuario.setCorreoVerificado(false);
        usuario.setDeclaraMayoriaDeEdad(true);

        // Registra cuándo declaró su mayoría de edad.
        usuario.setFechaDeclaracionMayoriaEdad(
                LocalDateTime.now(ZONA_HORARIA)
        );

        // Registra el medio utilizado para la declaración.
        usuario.setMedioDeclaracionMayoriaEdad(
                MedioDeclaracionMayoriaEdad.REGISTRO_WEB
        );

        // Guarda el usuario y sincroniza los cambios con MySQL.
        try {

            usuarioRepository.saveAndFlush(usuario);

        } catch (DataIntegrityViolationException conflicto) {

            // Dos registros concurrentes pueden superar
            // la consulta previa de existencia.
            // El índice único de MySQL evita la duplicación.
            if (conflicto.getMostSpecificCause()
                    instanceof SQLException sql
                    && sql.getErrorCode() == 1062) {

                throw new CorreoRegistradoException();
            }

            throw conflicto;
        }

        // Registra la autorización del tratamiento de datos.
        autorizacionTratamientoService
                .registrarAutorizacionInicial(
                        usuario.getIdUsuario(),
                        datos.idPolitica(),
                        datos.autorizaTratamientoDatos()
                );

        // Genera el token para verificar el correo electrónico.
        String token = verificacionCorreoService
                .generarVerificacionRegistro(
                        usuario.getIdUsuario()
                );

        // Recupera los valores generados por la base de datos.
        entityManager.refresh(usuario);

        // Retorna el resultado interno del registro.
        return new ResultadoRegistro(
                convertirDTO(usuario),
                token
        );
    }

    // =========================================================
    // CONSULTAS INTERNAS DE USUARIOS
    // =========================================================

    // Busca un usuario mediante su identificador.
    // Método interno, no destinado a respuestas HTTP directas.
    public Usuario buscarPorId(Long idUsuario) {

        return usuarioRepository.findById(idUsuario)
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                "El usuario no existe"
                        )
                );
    }

    // Busca un usuario mediante su correo normalizado.
    // Método interno de consulta.
    public Usuario buscarPorCorreo(String correo) {

        return usuarioRepository
                .findByCorreo(normalizarCorreo(correo))
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "El usuario no existe"
                        )
                );
    }

    // =========================================================
    // CONSULTA Y ACTUALIZACIÓN DEL PERFIL
    // =========================================================

    // Consulta el perfil del usuario autenticado.
    @PreAuthorize("isAuthenticated()")
    public UsuarioRespuestaDTO consultarPerfil(
            Long idUsuario) {

        // Impide consultar el perfil de otro usuario.
        validarIdentidad(idUsuario);

        Usuario usuario = buscarPorId(idUsuario);

        // Comprueba que la cuenta continúe activa.
        validarUsuarioActivo(usuario);

        return convertirDTO(usuario);
    }

    // Actualiza los datos personales del usuario autenticado.
    @PreAuthorize("isAuthenticated()")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public UsuarioRespuestaDTO actualizarPerfil(
            Long idUsuario,
            ActualizarPerfilDTO datos) {

        // Comprueba que el perfil pertenezca al usuario autenticado.
        validarIdentidad(idUsuario);

        validarDTO(datos);

        // Bloquea temporalmente el registro durante la modificación.
        Usuario usuario = buscarUsuarioConBloqueo(idUsuario);

        validarUsuarioActivo(usuario);

        // Actualiza únicamente los datos personales permitidos.
        usuario.setNombre(
                normalizarNombre(datos.nombre())
        );

        usuario.setApellido(
                normalizarNombre(datos.apellido())
        );

        validarTelefono(datos.telefono());

        usuario.setTelefono(datos.telefono());

        // Guarda los cambios realizados.
        usuarioRepository.saveAndFlush(usuario);

        entityManager.refresh(usuario);

        return convertirDTO(usuario);
    }

    // =========================================================
    // CONSULTAS ADMINISTRATIVAS
    // =========================================================

    // Consulta los usuarios registrados utilizando
    // la primera página y el tamaño predeterminado.
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public List<UsuarioRespuestaDTO> listarUsuarios(
            Long idAdministrador) {

        return listarUsuarios(
                idAdministrador,
                0,
                20
        );
    }

    // Consulta los usuarios registrados mediante paginación.
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public List<UsuarioRespuestaDTO> listarUsuarios(
            Long idAdministrador,
            int pagina,
            int cantidad) {

        // Comprueba la identidad del administrador solicitante.
        validarIdentidad(idAdministrador);

        // Verifica sus permisos actuales en la base de datos.
        validarAdministrador(
                buscarPorId(idAdministrador)
        );

        // Convierte cada entidad en un DTO de respuesta.
        return usuarioRepository.findAll(
                        PaginaConsulta.de(
                                pagina,
                                cantidad,
                                "idUsuario"
                        )
                )
                .stream()
                .map(this::convertirDTO)
                .toList();
    }

    // Consulta los roles disponibles para el administrador.
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public List<RolRespuestaDTO> consultarRoles(
            Long idAdministrador) {

        validarIdentidad(idAdministrador);

        validarAdministrador(
                buscarPorId(idAdministrador)
        );

        return rolService.listarRoles()
                .stream()
                .map(rol -> new RolRespuestaDTO(
                        rol.getIdRol(),
                        rol.getNombre()
                ))
                .toList();
    }

    // Permite al administrador consultar una cuenta específica.
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public UsuarioRespuestaDTO consultarCuenta(
            Long idAdministrador,
            Long idUsuario) {

        validarIdentidad(idAdministrador);

        validarAdministrador(
                buscarPorId(idAdministrador)
        );

        return convertirDTO(
                buscarPorId(idUsuario)
        );
    }

    // =========================================================
    // ASIGNACIÓN ADMINISTRATIVA DE ROLES
    // =========================================================

    // Permite al administrador asignar roles a otros usuarios.
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public UsuarioRespuestaDTO asignarRol(
            Long idUsuario,
            Long idRol,
            Long idAdministrador) {

        // Comprueba quién está realizando la operación.
        validarIdentidad(idAdministrador);

        // Comprueba los identificadores recibidos.
        validarIdentificador(idUsuario, "usuario");

        validarIdentificador(idRol, "rol");

        // Adquiere los bloqueos en orden ascendente.
        // Comprueba nuevamente los permisos del administrador.
        // Impide que el responsable modifique su propio rol.
        UsuariosBloqueados bloqueados =
                bloquearUsuariosAdministrativos(
                        idAdministrador,
                        idUsuario,
                        "No puedes modificar tu propio rol"
                );

        // Recupera las entidades bloqueadas.
        Usuario administrador = bloqueados.administrador();

        Usuario usuario = bloqueados.usuario();

        // Consulta el rol solicitado.
        Rol nuevoRol = rolService.buscarPorId(idRol);

        // Comprueba que sea uno de los roles oficiales de Panclick.
        if (!UsuarioAutenticado.esRolPermitido(
                nuevoRol.getNombre())) {

            throw new IllegalArgumentException(
                    "El rol solicitado no está permitido"
            );
        }

        // Evita realizar cambios innecesarios.
        if (usuario.getRol().getIdRol().equals(idRol)) {

            return convertirDTO(usuario);
        }

        // El administrador responsable permanece bloqueado,
        // activo, verificado y conserva su propio rol.
        // Por tanto, esta operación no puede eliminar
        // al último administrador válido.

        // Asigna el nuevo rol.
        usuario.setRol(nuevoRol);

        // Invalida las sesiones y tokens del usuario modificado.
        cambiosSeguridad.invalidarTodo(idUsuario);

        // Registra quién realizó la asignación.
        usuario.setUsuarioQueAsignaRol(administrador);

        // Guarda y sincroniza los cambios con MySQL.
        usuarioRepository.saveAndFlush(usuario);

        entityManager.refresh(usuario);

        return convertirDTO(usuario);
    }

    // =========================================================
    // ACTIVACIÓN Y DESACTIVACIÓN DE CUENTAS
    // =========================================================

    // Permite al administrador activar o desactivar otras cuentas.
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public UsuarioRespuestaDTO cambiarEstadoUsuario(
            Long idUsuario,
            Boolean estaActivo,
            Long idAdministrador) {

        // Comprueba la identidad del administrador.
        validarIdentidad(idAdministrador);

        validarIdentificador(idUsuario, "usuario");

        // El estado de la cuenta debe ser verdadero o falso.
        if (estaActivo == null) {

            throw new IllegalArgumentException(
                    "Debes indicar el estado de la cuenta"
            );
        }

        // Adquiere los bloqueos en orden ascendente.
        // Impide que el administrador modifique su propia cuenta.
        UsuariosBloqueados bloqueados =
                bloquearUsuariosAdministrativos(
                        idAdministrador,
                        idUsuario,
                        "No puedes modificar el estado de tu propia cuenta"
                );

        // Recupera el usuario que será modificado.
        Usuario usuario = bloqueados.usuario();

        // Si la cuenta ya tiene el estado solicitado,
        // evita guardar cambios innecesarios.
        if (estaActivo.equals(usuario.getEstaActivo())) {

            return convertirDTO(usuario);
        }

        // Invalida las sesiones y tokens cuando
        // una cuenta activa pasa a estar desactivada.
        if (!estaActivo
                && Boolean.TRUE.equals(usuario.getEstaActivo())) {

            cambiosSeguridad.invalidarTodo(idUsuario);
        }

        // Actualiza el estado sin eliminar el usuario de MySQL.
        usuario.setEstaActivo(estaActivo);

        // Guarda los cambios realizados.
        usuarioRepository.saveAndFlush(usuario);

        entityManager.refresh(usuario);

        return convertirDTO(usuario);
    }

    // =========================================================
    // BLOQUEOS ADMINISTRATIVOS
    // =========================================================

    // Bloquea al administrador y al usuario objetivo
    // siguiendo siempre el orden ascendente de sus identificadores.
    //
    // Este orden reduce el riesgo de interbloqueos cuando
    // dos administradores intentan modificar sus cuentas mutuamente.
    //
    // Debe ejecutarse dentro de una transacción de escritura.
    private UsuariosBloqueados bloquearUsuariosAdministrativos(
            Long idAdministrador,
            Long idUsuario,
            String mensajeOperacionPropia) {

        // Comprueba los identificadores antes de compararlos.
        validarIdentificador(idAdministrador, "administrador");

        validarIdentificador(idUsuario, "usuario");

        // Impide modificar el propio rol o estado.
        if (idAdministrador.equals(idUsuario)) {

            Usuario administrador =
                    buscarUsuarioConBloqueo(idAdministrador);

            validarAdministrador(administrador);

            throw new IllegalArgumentException(
                    mensajeOperacionPropia
            );
        }

        Usuario administrador;

        Optional<Usuario> usuarioObjetivo;

        // Caso 1:
        // El identificador del administrador es menor.
        // Se bloquea primero al administrador.
        if (idAdministrador.compareTo(idUsuario) < 0) {

            administrador =
                    buscarUsuarioConBloqueo(idAdministrador);

            // Rechaza administradores sin permisos antes
            // de consultar la cuenta objetivo.
            validarAdministrador(administrador);

            usuarioObjetivo =
                    usuarioRepository.buscarPorIdConBloqueo(
                            idUsuario
                    );

        } else {

            // Caso 2:
            // El identificador del usuario objetivo es menor.
            // Se consulta y bloquea primero al usuario objetivo.
            usuarioObjetivo =
                    usuarioRepository.buscarPorIdConBloqueo(
                            idUsuario
                    );

            // Después se bloquea al administrador responsable.
            administrador =
                    buscarUsuarioConBloqueo(idAdministrador);
        }

        // Comprueba los permisos del administrador
        // después de adquirir los bloqueos.
        //
        // Si otra transacción modificó previamente su rol,
        // estado o verificación, se rechaza la operación.
        validarAdministrador(administrador);

        // Solo después de comprobar los permisos administrativos
        // se informa si el usuario objetivo no existe.
        Usuario usuario = usuarioObjetivo.orElseThrow(() ->
                new RecursoNoEncontradoException(
                        "El usuario no existe"
                )
        );

        // Devuelve las entidades manteniendo sus bloqueos
        // hasta que finalice la transacción.
        return new UsuariosBloqueados(
                administrador,
                usuario
        );
    }

    // Busca y bloquea un usuario durante una transacción.
    private Usuario buscarUsuarioConBloqueo(
            Long idUsuario) {

        return usuarioRepository
                .buscarPorIdConBloqueo(idUsuario)
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                "El usuario no existe"
                        )
                );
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

    // =========================================================
    // VALIDACIONES DE SEGURIDAD
    // =========================================================

    // Obtiene la identidad almacenada por Spring Security.
    private UsuarioAutenticado obtenerUsuarioAutenticado() {

        // Recupera la autenticación de la petición actual.
        Authentication autenticacion =
                SecurityContextHolder.getContext()
                        .getAuthentication();

        // Comprueba que exista una autenticación válida
        // y que corresponda a un usuario de Panclick.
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

    // Comprueba que el ID recibido pertenezca
    // al usuario autenticado.
    private void validarIdentidad(Long idUsuario) {

        UsuarioAutenticado usuario =
                obtenerUsuarioAutenticado();

        // Impide utilizar el identificador de otra persona.
        if (!usuario.getIdUsuario().equals(idUsuario)) {

            throw new AccessDeniedException(
                    "No tienes permisos para realizar esta operación"
            );
        }
    }

    // Comprueba que la cuenta continúe activa.
    private void validarUsuarioActivo(Usuario usuario) {

        if (!Boolean.TRUE.equals(usuario.getEstaActivo())) {

            throw new AccessDeniedException(
                    "La cuenta se encuentra desactivada"
            );
        }
    }

    // Comprueba los permisos administrativos actuales en MySQL.
    private void validarAdministrador(Usuario usuario) {

        validarUsuarioActivo(usuario);

        // Exige que el correo electrónico esté verificado
        // y que el usuario conserve el rol ADMINISTRADOR.
        if (!Boolean.TRUE.equals(usuario.getCorreoVerificado())
                || !"ADMINISTRADOR".equals(
                        usuario.getRol().getNombre())) {

            throw new AccessDeniedException(
                    "No tienes permisos administrativos"
            );
        }
    }

    // =========================================================
    // VALIDACIÓN Y NORMALIZACIÓN DE DATOS
    // =========================================================

    // Comprueba las restricciones definidas en los DTO.
    private void validarDTO(Object datos) {

        if (datos == null) {

            throw new IllegalArgumentException(
                    "Los datos son obligatorios"
            );
        }

        // Validator comprueba las anotaciones de validación.
        if (!validator.validate(datos).isEmpty()) {

            throw new IllegalArgumentException(
                    "Los datos proporcionados no son válidos"
            );
        }
    }

    // Normaliza y valida los nombres y apellidos.
    private String normalizarNombre(String nombre) {

        if (nombre == null || nombre.isBlank()) {

            throw new IllegalArgumentException(
                    "El nombre y apellido son obligatorios"
            );
        }

        // Elimina los espacios al inicio y al final.
        nombre = nombre.strip();

        // Cuenta los caracteres Unicode del nombre.
        int longitud = nombre.codePointCount(
                0,
                nombre.length()
        );

        // Comprueba la longitud permitida.
        if (longitud < 2 || longitud > 100) {

            throw new IllegalArgumentException(
                    "El nombre y apellido deben tener entre 2 y 100 caracteres"
            );
        }

        // Permite letras, tildes, espacios, guiones y apóstrofos.
        // Exige que exista al menos una letra.
        if (!nombre.matches(
                "^(?=.*\\p{L})[\\p{L}\\p{M} '\\u2019-]+$")) {

            throw new IllegalArgumentException(
                    "El nombre o apellido contiene caracteres no permitidos"
            );
        }

        return nombre;
    }

    // Normaliza el correo para evitar diferencias por mayúsculas.
    private String normalizarCorreo(String correo) {

        if (correo == null || correo.isBlank()) {

            throw new IllegalArgumentException(
                    "El correo electrónico es obligatorio"
            );
        }

        // Elimina espacios externos y convierte a minúsculas.
        correo = correo.strip()
                .toLowerCase(Locale.ROOT);

        // Comprueba la longitud máxima permitida.
        if (correo.length() > 254) {

            throw new IllegalArgumentException(
                    "El correo no puede superar 254 caracteres"
            );
        }

        return correo;
    }

    // Valida el formato de un número celular colombiano.
    private void validarTelefono(String telefono) {

        // Debe comenzar por 3 y contener exactamente 10 dígitos.
        if (telefono == null
                || !telefono.matches("^3[0-9]{9}$")) {

            throw new IllegalArgumentException(
                    "El teléfono debe tener 10 dígitos y comenzar por 3"
            );
        }
    }

    // =========================================================
    // CONVERSIÓN DE ENTIDADES A DTO
    // =========================================================

    // Convierte la entidad Usuario en un DTO de respuesta.
    // Evita entregar el hash de la contraseña al frontend.
    private UsuarioRespuestaDTO convertirDTO(
            Usuario usuario) {

        return new UsuarioRespuestaDTO(
                usuario.getIdUsuario(),
                usuario.getNombre(),
                usuario.getApellido(),
                usuario.getCorreo(),
                usuario.getTelefono(),
                usuario.getRol().getNombre(),
                usuario.getEstaActivo(),
                usuario.getCorreoVerificado(),
                usuario.getDeclaraMayoriaDeEdad(),
                usuario.getFechaDeCreacion(),
                usuario.getFechaUltimaActualizacion()
        );
    }
}