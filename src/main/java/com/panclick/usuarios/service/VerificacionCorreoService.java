// Paquete de los servicios del módulo de usuarios.
package com.panclick.usuarios.service;

import java.time.Clock;

// Herramientas para manejar fechas y normalizar textos.
import com.panclick.security.CambiosSeguridad;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Locale;

// Componentes de Spring Security para controlar el acceso.
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

// Anotaciones para gestionar servicios y transacciones.
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;

// Importa la identidad del usuario autenticado.
import com.panclick.security.UsuarioAutenticado;

// Importa las entidades y enumeraciones necesarias.
import com.panclick.usuarios.model.TipoVerificacion;
import com.panclick.usuarios.model.Usuario;
import com.panclick.usuarios.model.VerificacionCorreo;

// Importa los repositorios necesarios.
import com.panclick.usuarios.repository.UsuarioRepository;
import com.panclick.usuarios.repository.VerificacionCorreoRepository;

// Servicio encargado de gestionar la verificación
// y el cambio del correo electrónico de los usuarios.
@Service
public class VerificacionCorreoService {

    // Establece la zona horaria utilizada en Colombia.
    private static final ZoneId ZONA_HORARIA =
            ZoneId.of("America/Bogota");

    // Establece la vigencia del token en 30 minutos.
    private static final int MINUTOS_EXPIRACION = 30;

    // Repositorio encargado de gestionar las verificaciones.
    private final VerificacionCorreoRepository
            verificacionRepository;

    // Repositorio encargado de consultar y actualizar usuarios.
    private final UsuarioRepository usuarioRepository;

    // Servicio encargado de generar tokens y sus hashes.
    private final TokenService tokenService;

    // Servicio encargado de verificar contraseñas.
    private final ContrasenaService contrasenaService;

    // Coordina la seguridad del titular cuando cambian sus credenciales o permisos.
    private final Clock reloj;
    private final CambiosSeguridad cambiosSeguridad;

    // Reúne las dependencias del servicio y la revocación transaccional.
    public VerificacionCorreoService(
            Clock reloj, CambiosSeguridad cambiosSeguridad,
            VerificacionCorreoRepository verificacionRepository,
            UsuarioRepository usuarioRepository,
            TokenService tokenService,
            ContrasenaService contrasenaService) {

        this.reloj = reloj.withZone(ZONA_HORARIA);
        this.cambiosSeguridad = cambiosSeguridad;
        this.verificacionRepository = verificacionRepository;
        this.usuarioRepository = usuarioRepository;
        this.tokenService = tokenService;
        this.contrasenaService = contrasenaService;
    }

    // Genera una verificación de correo durante el registro.
    // No exige autenticación porque el usuario todavía
    // no ha verificado su correo electrónico.
    // Es un método interno que no debe exponerse directamente
    // mediante un controlador.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public String generarVerificacionRegistro(
            Long idUsuario) {

        // Busca y bloquea al usuario durante la operación.
        Usuario usuario =
                buscarUsuarioConBloqueo(idUsuario);

        // Comprueba que la cuenta esté activa.
        validarUsuarioActivo(usuario);

        // Impide generar verificaciones para correos
        // que ya se encuentran verificados.
        if (Boolean.TRUE.equals(
                usuario.getCorreoVerificado())) {

            throw new IllegalStateException(
                "El correo electrónico ya está verificado"
            );
        }

        // Genera el token correspondiente al registro.
        return generarVerificacion(
            usuario,
            usuario.getCorreo(),
            TipoVerificacion.REGISTRO
        );
    }

    // Gestiona la solicitud de cambio de correo electrónico.
    // Solamente un usuario autenticado puede solicitarla.
    @PreAuthorize("isAuthenticated()")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public String solicitarCambioCorreo(
            Long idUsuario,
            String nuevoCorreo,
            String contrasenaActual) {

        // Comprueba que el usuario esté solicitando
        // el cambio de su propio correo electrónico.
        validarIdentidad(idUsuario);

        // Busca y bloquea al usuario durante la operación.
        Usuario usuario =
                buscarUsuarioConBloqueo(idUsuario);

        // Comprueba que la cuenta continúe activa.
        validarUsuarioActivo(usuario);

        // Exige que el correo actual esté verificado.
        if (!Boolean.TRUE.equals(
                usuario.getCorreoVerificado())) {

            throw new IllegalStateException(
                "Debes verificar primero tu correo actual"
            );
        }

        // Comprueba que la contraseña actual sea correcta.
        // Esta validación proporciona una protección adicional
        // antes de solicitar el cambio de correo.
        if (!contrasenaService.verificarContrasena(
                contrasenaActual,
                usuario.getHashContrasena())) {

            throw new IllegalArgumentException(
                "La contraseña actual no es correcta"
            );
        }

        // Normaliza el nuevo correo electrónico.
        nuevoCorreo = normalizarCorreo(nuevoCorreo);

        // Comprueba que el nuevo correo sea diferente al actual.
        if (usuario.getCorreo().equals(nuevoCorreo)) {

            throw new IllegalArgumentException(
                "El nuevo correo debe ser diferente al actual"
            );
        }

        // Comprueba que el nuevo correo no esté registrado
        // por otro usuario de Panclick.
        if (usuarioRepository.existsByCorreoAndIdUsuarioNot(
                nuevoCorreo,
                idUsuario)) {

            throw new IllegalArgumentException(
                "No fue posible utilizar el correo solicitado"
            );
        }

        // Genera el token que permitirá verificar el nuevo correo.
        // El correo actual todavía no se modifica.
        return generarVerificacion(
            usuario,
            nuevoCorreo,
            TipoVerificacion.CAMBIO_CORREO
        );
    }

    // Método privado encargado de generar y almacenar
    // una nueva solicitud de verificación.
    private String generarVerificacion(
            Usuario usuario,
            String correo,
            TipoVerificacion tipo) {

        // Obtiene la fecha y hora actual de Colombia.
        LocalDateTime fechaActual =
                LocalDateTime.now(reloj);

        // Invalida los tokens vigentes anteriores del mismo tipo.
        // Evita mantener varias solicitudes válidas simultáneamente.
        verificacionRepository.invalidarTokensVigentes(
            usuario.getIdUsuario(),
            tipo,
            fechaActual
        );

        // Genera un nuevo token aleatorio de seguridad.
        String token = tokenService.generarToken();

        // Crea una nueva entidad de verificación.
        VerificacionCorreo verificacion =
                new VerificacionCorreo();

        // Asocia el usuario, el correo y el tipo de verificación.
        verificacion.setUsuario(usuario);
        verificacion.setCorreoAVerificar(correo);
        verificacion.setTipoVerificacion(tipo);

        // Almacena únicamente el hash SHA-256 del token.
        // El token original no se guarda en MySQL.
        verificacion.setTokenHash(
            tokenService.generarHash(token)
        );

        // Establece la fecha de expiración del token.
        verificacion.setFechaExpiracion(
            fechaActual.plusMinutes(MINUTOS_EXPIRACION)
        );

        // Guarda la solicitud de verificación en MySQL.
        verificacionRepository.save(verificacion);

        // Devuelve el token original para su envío por correo.
        // No debe entregarse directamente al frontend.
        return token;
    }

    // Verifica el correo electrónico mediante el token recibido.
    // No exige una sesión previa porque la autorización
    // de esta operación depende de un token válido.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void verificarCorreo(String token) {

        // Genera el hash del token recibido para buscarlo en MySQL.
        String tokenHash =
                tokenService.generarHash(token);

        // Busca la solicitud de verificación correspondiente.
        VerificacionCorreo verificacion =
                verificacionRepository.findByTokenHash(tokenHash)
                    .orElseThrow(() ->
                        new IllegalArgumentException(
                            "El token no es válido o ha expirado"
                        )
                    );

        // Busca y bloquea al usuario asociado al token.
        Usuario usuario = buscarUsuarioConBloqueo(
            verificacion.getUsuario().getIdUsuario()
        );

        // Comprueba que la cuenta continúe activa.
        validarUsuarioActivo(usuario);

        // Obtiene la fecha y hora actual de Colombia.
        LocalDateTime fechaActual =
                LocalDateTime.now(reloj);

        // Obtiene el correo que se desea verificar.
        String correo =
                verificacion.getCorreoAVerificar();

        // Identifica el tipo de verificación solicitada.
        TipoVerificacion tipo =
                verificacion.getTipoVerificacion();

        // Comprueba si corresponde a una verificación de registro.
        if (tipo == TipoVerificacion.REGISTRO) {

            // El correo debe coincidir con el correo actual
            // y todavía no debe encontrarse verificado.
            if (!usuario.getCorreo().equals(correo)
                    || Boolean.TRUE.equals(
                        usuario.getCorreoVerificado())) {

                throw new IllegalStateException(
                    "No fue posible verificar el correo"
                );
            }

        // Comprueba si corresponde a un cambio de correo.
        } else if (tipo == TipoVerificacion.CAMBIO_CORREO) {

            // El correo actual debe estar verificado.
            // El nuevo correo debe ser diferente y estar disponible.
            if (!Boolean.TRUE.equals(
                    usuario.getCorreoVerificado())
                    || usuario.getCorreo().equals(correo)
                    || usuarioRepository
                        .existsByCorreoAndIdUsuarioNot(
                            correo,
                            usuario.getIdUsuario())) {

                throw new IllegalStateException(
                    "No fue posible actualizar el correo"
                );
            }

        } else {

            // Rechaza cualquier tipo de verificación no permitido.
            throw new IllegalStateException(
                "El tipo de verificación no es válido"
            );
        }

        // Intenta consumir el token mediante el repositorio.
        // La operación debe impedir que pueda utilizarse nuevamente.
        int registrosActualizados =
                verificacionRepository.consumirToken(
                    tokenHash,
                    fechaActual
                );

        // Comprueba que se haya consumido exactamente un token.
        if (registrosActualizados != 1) {

            throw new IllegalArgumentException(
                "El token no es válido o ha expirado"
            );
        }

        // Actualiza el correo electrónico del usuario.
        if (tipo == TipoVerificacion.CAMBIO_CORREO) {
            cambiosSeguridad.invalidarTodo(usuario.getIdUsuario());
        }
        usuario.setCorreo(correo);

        // Establece el correo como verificado.
        usuario.setCorreoVerificado(true);

        // Registra la fecha de verificación.
        usuario.setFechaVerificacionCorreo(fechaActual);

        // Guarda los cambios en MySQL.
        usuarioRepository.save(usuario);
    }

    // Comprueba que el identificador recibido corresponda
    // al usuario que realmente inició sesión.
    private void validarIdentidad(Long idUsuario) {

        // Obtiene la autenticación almacenada por Spring Security.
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

        // Compara la identidad real con el identificador recibido.
        // Impide solicitar el cambio de correo de otra persona.
        if (!usuario.getIdUsuario().equals(idUsuario)) {

            throw new AccessDeniedException(
                "No tienes permisos para realizar esta operación"
            );
        }
    }

    // Busca y bloquea al usuario durante operaciones críticas.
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

    // Comprueba que la cuenta del usuario continúe activa.
    private void validarUsuarioActivo(Usuario usuario) {

        if (!Boolean.TRUE.equals(usuario.getEstaActivo())) {

            throw new AccessDeniedException(
                "La cuenta se encuentra desactivada"
            );
        }
    }

    // Normaliza el correo electrónico antes de utilizarlo.
    private String normalizarCorreo(String correo) {

        // Comprueba que el correo no sea nulo ni esté vacío.
        if (correo == null || correo.isBlank()) {

            throw new IllegalArgumentException(
                "El correo electrónico es obligatorio"
            );
        }

        // Elimina espacios de los extremos
        // y convierte el correo a minúsculas.
        correo = correo.strip().toLowerCase(Locale.ROOT);

        // Comprueba que no supere la longitud máxima permitida.
        if (correo.length() > 254) {

            throw new IllegalArgumentException(
                "El correo no puede superar 254 caracteres"
            );
        }

        return correo;
    }
}