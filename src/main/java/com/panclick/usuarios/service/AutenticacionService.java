// Paquete de los servicios del módulo de usuarios.
package com.panclick.usuarios.service;

// Herramientas para normalizar textos y manejar valores opcionales.
import com.panclick.security.CambiosSeguridad;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

// Permite validar los datos recibidos mediante los DTO.
import jakarta.validation.Validator;

// Componentes de Spring Security para gestionar la autenticación.
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

// Anotaciones para gestionar servicios y transacciones.
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

// Importa la identidad del usuario autenticado.
import com.panclick.security.UsuarioAutenticado;

// Importa los DTO utilizados por el servicio.
import com.panclick.usuarios.dto.InicioSesionDTO;
import com.panclick.usuarios.dto.CambiarContrasenaDTO;
import com.panclick.usuarios.dto.UsuarioRespuestaDTO;

// Importa la entidad Usuario y su repositorio.
import com.panclick.usuarios.model.Usuario;
import com.panclick.usuarios.repository.UsuarioRepository;

// Servicio encargado de gestionar la autenticación
// y el cambio de contraseña de los usuarios.
@Service
@Transactional(readOnly = true)
public class AutenticacionService {

    // Repositorio encargado de consultar y actualizar usuarios.
    private final UsuarioRepository usuarioRepository;

    // Servicio encargado de validar y cifrar contraseñas mediante hash.
    private final ContrasenaService contrasenaService;

    // Servicio encargado de gestionar los tokens de recuperación.
    private final RecuperacionContrasenaService
            recuperacionContrasenaService;

    // Validador de los datos recibidos mediante los DTO.
    private final Validator validator;

    // Hash auxiliar utilizado durante la autenticación.
    private final String hashAuxiliar;

    // Coordina la seguridad del titular cuando cambian sus credenciales o permisos.
    private final CambiosSeguridad cambiosSeguridad;

    // Reúne las dependencias del servicio y la revocación transaccional.
    public AutenticacionService(
            CambiosSeguridad cambiosSeguridad,
            UsuarioRepository usuarioRepository,
            ContrasenaService contrasenaService,
            RecuperacionContrasenaService recuperacionContrasenaService,
            Validator validator) {

        this.cambiosSeguridad = cambiosSeguridad;
        this.usuarioRepository = usuarioRepository;
        this.contrasenaService = contrasenaService;
        this.recuperacionContrasenaService =
                recuperacionContrasenaService;
        this.validator = validator;

        // Genera un hash auxiliar para reducir las diferencias
        // de tiempo entre correos existentes y no registrados.
        this.hashAuxiliar = contrasenaService.generarHash(
            UUID.randomUUID().toString()
        );
    }

    // Valida las credenciales durante el inicio de sesión.
    // No exige autenticación previa porque este método
    // participa precisamente en el proceso de autenticación.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public UsuarioRespuestaDTO autenticar(
            InicioSesionDTO datos) {

        // Comprueba que los datos recibidos sean válidos.
        if (datos == null
                || !validator.validate(datos).isEmpty()) {

            throw new BadCredentialsException(
                "Correo o contraseña incorrectos"
            );
        }

        // Normaliza el correo electrónico antes de buscarlo.
        String correo = datos.correo()
                .strip()
                .toLowerCase(Locale.ROOT);

        // Busca al usuario mediante su correo electrónico.
        Optional<Usuario> usuarioEncontrado =
                usuarioRepository.buscarPorCorreoConBloqueo(correo)
                    // La intercalación de MySQL puede considerar equivalentes direcciones distintas.
                    .filter(usuario -> correo.equals(usuario.getCorreo().strip().toLowerCase(Locale.ROOT)));

        // Obtiene el hash real o utiliza el hash auxiliar
        // cuando el correo no se encuentra registrado.
        String hash = usuarioEncontrado
                .map(Usuario::getHashContrasena)
                .orElse(hashAuxiliar);

        // Comprueba la contraseña mediante BCrypt.
        boolean contrasenaCorrecta =
                contrasenaService.verificarContrasena(
                    datos.contrasena(),
                    hash
                );

        // Utiliza un mensaje genérico para evitar revelar
        // si el correo electrónico se encuentra registrado.
        if (usuarioEncontrado.isEmpty()
                || !contrasenaCorrecta) {

            throw new BadCredentialsException(
                "Correo o contraseña incorrectos"
            );
        }

        // Obtiene el usuario encontrado.
        Usuario usuario = usuarioEncontrado.get();

        // Comprueba que la cuenta esté activa
        // y que el correo electrónico esté verificado.
        if (!Boolean.TRUE.equals(usuario.getEstaActivo())
                || !Boolean.TRUE.equals(
                    usuario.getCorreoVerificado())) {

            throw new BadCredentialsException(
                "Correo o contraseña incorrectos"
            );
        }

        // Devuelve los datos del usuario sin incluir su contraseña.
        return convertirDTO(usuario);
    }

    // Permite cambiar la contraseña de la cuenta autenticada.
    // Exige que el usuario haya iniciado sesión.
    @PreAuthorize("isAuthenticated()")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void cambiarContrasena(
            Long idUsuario,
            CambiarContrasenaDTO datos) {

        // Comprueba que el identificador recibido corresponda
        // al usuario que realmente inició sesión.
        validarIdentidad(idUsuario);

        // Valida los datos recibidos mediante el DTO.
        validarDTO(datos);

        // Busca y bloquea al usuario durante la operación
        // para evitar modificaciones simultáneas.
        Usuario usuario = usuarioRepository
                .buscarPorIdConBloqueo(idUsuario)
                .orElseThrow(() ->
                    new IllegalArgumentException(
                        "El usuario no existe"
                    )
                );

        // Comprueba que la cuenta continúe habilitada.
        if (!Boolean.TRUE.equals(usuario.getEstaActivo())
                || !Boolean.TRUE.equals(
                    usuario.getCorreoVerificado())) {

            throw new AccessDeniedException(
                "La cuenta no está habilitada"
            );
        }

        // Comprueba que el usuario conozca su contraseña actual.
        if (!contrasenaService.verificarContrasena(
                datos.contrasenaActual(),
                usuario.getHashContrasena())) {

            throw new BadCredentialsException(
                "La contraseña actual no es correcta"
            );
        }

        // Comprueba que la nueva contraseña y su confirmación coincidan.
        contrasenaService.validarConfirmacion(
            datos.nuevaContrasena(),
            datos.confirmarContrasena()
        );

        // Valida las condiciones de seguridad de la nueva contraseña.
        contrasenaService.validarContrasena(
            datos.nuevaContrasena()
        );

        // Impide reutilizar la contraseña actual.
        if (contrasenaService.verificarContrasena(
                datos.nuevaContrasena(),
                usuario.getHashContrasena())) {

            throw new IllegalArgumentException(
                "La nueva contraseña debe ser diferente a la actual"
            );
        }

        // Genera el hash BCrypt de la nueva contraseña.
        String nuevoHash = contrasenaService.generarHash(
            datos.nuevaContrasena()
        );

        // Actualiza únicamente el hash de la contraseña.
        usuario.setHashContrasena(nuevoHash);

        // Guarda los cambios y los sincroniza con MySQL.
        usuarioRepository.saveAndFlush(usuario);

        // Invalida los tokens de recuperación pendientes
        // para impedir que puedan utilizarse posteriormente.
        recuperacionContrasenaService
                .invalidarRecuperaciones(idUsuario);
        cambiosSeguridad.invalidarVerificacionesYSesiones(idUsuario);
    }

    // Comprueba que el usuario solamente pueda realizar
    // operaciones sensibles sobre su propia cuenta.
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
        // Impide cambiar la contraseña de otra cuenta.
        if (!usuario.getIdUsuario().equals(idUsuario)) {

            throw new AccessDeniedException(
                "No tienes permisos para realizar esta operación"
            );
        }
    }

    // Valida los datos mediante las anotaciones del DTO.
    private void validarDTO(Object datos) {

        // Comprueba que los datos sean obligatorios.
        if (datos == null) {

            throw new IllegalArgumentException(
                "Los datos son obligatorios"
            );
        }

        // Comprueba las restricciones definidas en el DTO.
        if (!validator.validate(datos).isEmpty()) {

            throw new IllegalArgumentException(
                "Los datos proporcionados no son válidos"
            );
        }
    }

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