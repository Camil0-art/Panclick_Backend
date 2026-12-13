package com.panclick.usuarios.service;

// Herramientas para gestionar fechas y precisión temporal.
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

// Herramientas para normalizar textos y gestionar resultados.
import java.util.Locale;
import java.util.Optional;

// Permite ejecutar las validaciones de los DTO.
import jakarta.validation.Validator;

// Anotaciones para gestionar servicios y transacciones.
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

// Componente encargado de coordinar cambios de seguridad.
import com.panclick.security.CambiosSeguridad;

// DTO utilizados en la recuperación de contraseñas.
import com.panclick.usuarios.dto.SolicitudRecuperacionDTO;
import com.panclick.usuarios.dto.RestablecerContrasenaDTO;

// Entidades utilizadas durante la recuperación.
import com.panclick.usuarios.model.RecuperacionContrasena;
import com.panclick.usuarios.model.Usuario;

// Repositorios utilizados para acceder a MySQL.
import com.panclick.usuarios.repository.RecuperacionContrasenaRepository;
import com.panclick.usuarios.repository.UsuarioRepository;

// Servicio encargado de gestionar la recuperación de contraseñas.
// Controla la emisión, expiración, invalidación y consumo de tokens.
@Service
public class RecuperacionContrasenaService {

    // Zona horaria oficial del proyecto.
    private static final ZoneId ZONA_HORARIA =
            ZoneId.of("America/Bogota");

    // Tiempo máximo de vigencia de un token.
    private static final int MINUTOS_EXPIRACION = 10;

    // Periodo utilizado para limitar las solicitudes.
    private static final int MINUTOS_LIMITE = 15;

    // Cantidad máxima de solicitudes durante el periodo establecido.
    private static final int MAXIMO_SOLICITUDES = 3;

    // Repositorio encargado de las solicitudes de recuperación.
    private final RecuperacionContrasenaRepository
            recuperacionRepository;

    // Repositorio encargado de consultar y actualizar usuarios.
    private final UsuarioRepository usuarioRepository;

    // Servicio encargado de generar tokens y calcular su hash.
    private final TokenService tokenService;

    // Servicio encargado de validar y proteger las contraseñas.
    private final ContrasenaService contrasenaService;

    // Componente encargado de validar los DTO.
    private final Validator validator;

    // Reloj inyectado para controlar las fechas de recuperación.
    private final Clock reloj;

    // Componente encargado de invalidar credenciales incompatibles.
    private final CambiosSeguridad cambiosSeguridad;

    // Constructor utilizado para inyectar las dependencias del servicio.
    public RecuperacionContrasenaService(
            Clock reloj,
            CambiosSeguridad cambiosSeguridad,
            RecuperacionContrasenaRepository recuperacionRepository,
            UsuarioRepository usuarioRepository,
            TokenService tokenService,
            ContrasenaService contrasenaService,
            Validator validator) {

        // Configura el reloj con la zona horaria de Bogotá.
        this.reloj = reloj.withZone(ZONA_HORARIA);

        this.cambiosSeguridad = cambiosSeguridad;
        this.recuperacionRepository = recuperacionRepository;
        this.usuarioRepository = usuarioRepository;
        this.tokenService = tokenService;
        this.contrasenaService = contrasenaService;
        this.validator = validator;
    }

    // Obtiene la fecha actual con precisión de segundos.
    // Evita diferencias entre los nanosegundos de Java
    // y las columnas DATETIME sin decimales de MySQL.
    private LocalDateTime obtenerFechaActual() {

        return LocalDateTime.now(reloj)
                .truncatedTo(ChronoUnit.SECONDS);
    }

    // Resultado interno utilizado para entregar el token
    // al componente encargado del envío de correo.
    public record ResultadoRecuperacion(
            String correo,
            String token) {

        // Impide exponer el correo y el token
        // cuando se imprime el resultado.
        @Override
        public String toString() {
            return "ResultadoRecuperacion[datos protegidos]";
        }
    }

    // Gestiona una solicitud de recuperación de contraseña.
    // READ_COMMITTED evita leer cambios no confirmados.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Optional<ResultadoRecuperacion> solicitarRecuperacion(
            SolicitudRecuperacionDTO datos) {

        // 1. Validar los datos recibidos.
        validarDTO(datos);

        // 2. Normalizar el correo electrónico.
        String correo = datos.correo()
                .strip()
                .toLowerCase(Locale.ROOT);

        // 3. Buscar y bloquear al usuario mediante su correo.
        Optional<Usuario> usuarioEncontrado =
                usuarioRepository.buscarPorCorreoConBloqueo(correo);

        // 4. No generar tokens para correos inexistentes.
        if (usuarioEncontrado.isEmpty()) {
            return Optional.empty();
        }

        // 5. Obtener el usuario y su identificador.
        Usuario usuario = usuarioEncontrado.get();

        Long idUsuario = usuario.getIdUsuario();

        // 6. Comprobar que el correo corresponda al usuario,
        // que la cuenta esté activa y que el correo esté verificado.
        if (!usuario.getCorreo()
                .strip()
                .toLowerCase(Locale.ROOT)
                .equals(correo)

                || !Boolean.TRUE.equals(usuario.getEstaActivo())

                || !Boolean.TRUE.equals(
                        usuario.getCorreoVerificado())) {

            return Optional.empty();
        }

        // 7. Obtener la fecha actual normalizada a segundos.
        LocalDateTime fechaActual = obtenerFechaActual();

        // 8. Calcular el inicio del periodo de los últimos 15 minutos.
        LocalDateTime fechaLimite =
                fechaActual.minusMinutes(MINUTOS_LIMITE);

        // 9. Consultar la cantidad de solicitudes recientes.
        long cantidadSolicitudes =
                recuperacionRepository
                        .countByUsuario_IdUsuarioAndFechaSolicitudGreaterThan(
                                idUsuario,
                                fechaLimite
                        );

        // 10. Impedir nuevas solicitudes cuando se alcance el límite.
        if (cantidadSolicitudes >= MAXIMO_SOLICITUDES) {
            return Optional.empty();
        }

        // 11. Invalidar los tokens vigentes anteriores.
        recuperacionRepository.invalidarTokensVigentes(
                idUsuario,
                fechaActual
        );

        // 12. Generar un token aleatorio de seguridad.
        String token = tokenService.generarToken();

        // 13. Crear la entidad de recuperación.
        RecuperacionContrasena recuperacion =
                new RecuperacionContrasena();

        // 14. Asociar la solicitud con su usuario titular.
        recuperacion.setUsuario(usuario);

        // 15. Almacenar exclusivamente el hash SHA-256.
        recuperacion.setTokenHash(
                tokenService.generarHash(token)
        );

        // 16. Establecer la fecha de solicitud desde el mismo
        // reloj utilizado para calcular la expiración.
        recuperacion.setFechaSolicitud(fechaActual);

        // 17. Establecer una vigencia de diez minutos.
        recuperacion.setFechaExpiracion(
                fechaActual.plusMinutes(MINUTOS_EXPIRACION)
        );

        // 18. Guardar la solicitud de recuperación.
        recuperacionRepository.save(recuperacion);

        // 19. Entregar el token original únicamente
        // al flujo interno encargado del envío.
        return Optional.of(
                new ResultadoRecuperacion(correo, token)
        );
    }

    // Restablece la contraseña mediante un token válido.
    // El consumo del token y el cambio de contraseña
    // participan en la misma transacción.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Long restablecerContrasena(
            RestablecerContrasenaDTO datos) {

        // 1. Validar los datos recibidos.
        validarDTO(datos);

        // 2. Comprobar que las contraseñas coincidan.
        contrasenaService.validarConfirmacion(
                datos.nuevaContrasena(),
                datos.confirmarContrasena()
        );

        // 3. Comprobar las reglas de seguridad de la contraseña.
        contrasenaService.validarContrasena(
                datos.nuevaContrasena()
        );

        // 4. Calcular el hash del token recibido.
        String tokenHash =
                tokenService.generarHash(datos.token());

        // 5. Buscar la solicitud de recuperación.
        RecuperacionContrasena recuperacion =
                recuperacionRepository
                        .findByTokenHash(tokenHash)
                        .orElseThrow(() ->
                                new IllegalArgumentException(
                                        "El token no es válido o ha expirado"
                                )
                        );

        // 6. Obtener el identificador del titular del token.
        Long idUsuario =
                recuperacion.getUsuario().getIdUsuario();

        // 7. Bloquear al usuario durante la operación crítica.
        Usuario usuario = buscarUsuarioConBloqueo(idUsuario);

        // 8. Comprobar que la cuenta siga activa y verificada.
        if (!Boolean.TRUE.equals(usuario.getEstaActivo())

                || !Boolean.TRUE.equals(
                        usuario.getCorreoVerificado())) {

            throw new IllegalArgumentException(
                    "El token no es válido o ha expirado"
            );
        }

        // 9. Obtener la fecha actual con precisión de segundos.
        LocalDateTime fechaActual = obtenerFechaActual();

        // 10. Intentar consumir el token de forma atómica.
        // El repositorio comprueba que no esté utilizado,
        // invalidado o expirado.
        int registrosActualizados =
                recuperacionRepository.consumirToken(
                        tokenHash,
                        fechaActual
                );

        // 11. Comprobar que se haya consumido exactamente un token.
        if (registrosActualizados != 1) {

            throw new IllegalArgumentException(
                    "El token no es válido o ha expirado"
            );
        }

        // 12. Generar el hash BCrypt de la nueva contraseña.
        String nuevoHash =
                contrasenaService.generarHash(
                        datos.nuevaContrasena()
                );

        // 13. Actualizar la contraseña del usuario.
        usuario.setHashContrasena(nuevoHash);

        // 14. Guardar y sincronizar los cambios con MySQL.
        usuarioRepository.saveAndFlush(usuario);

        // 15. Invalidar los demás tokens de recuperación vigentes.
        recuperacionRepository.invalidarTokensVigentes(
                idUsuario,
                fechaActual
        );

        // 16. Invalidar verificaciones incompatibles
        // y coordinar la revocación de las sesiones.
        cambiosSeguridad.invalidarVerificacionesYSesiones(
                idUsuario
        );

        // 17. Retornar el identificador del usuario actualizado.
        return idUsuario;
    }

    // Invalida los tokens de recuperación pendientes de un usuario.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void invalidarRecuperaciones(Long idUsuario) {

        // 1. Bloquear al usuario durante la invalidación.
        buscarUsuarioConBloqueo(idUsuario);

        // 2. Invalidar los tokens utilizando la fecha normalizada.
        recuperacionRepository.invalidarTokensVigentes(
                idUsuario,
                obtenerFechaActual()
        );
    }

    // Busca y bloquea al usuario durante operaciones críticas.
    // Evita que dos operaciones incompatibles modifiquen
    // simultáneamente las credenciales del mismo usuario.
    private Usuario buscarUsuarioConBloqueo(Long idUsuario) {

        return usuarioRepository
                .buscarPorIdConBloqueo(idUsuario)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "El usuario no existe"
                        )
                );
    }

    // Valida los datos mediante las anotaciones del DTO.
    private void validarDTO(Object datos) {

        // Comprobar que los datos no sean nulos.
        if (datos == null) {

            throw new IllegalArgumentException(
                    "Los datos son obligatorios"
            );
        }

        // Ejecutar las validaciones declaradas en el DTO.
        if (!validator.validate(datos).isEmpty()) {

            throw new IllegalArgumentException(
                    "Los datos proporcionados no son válidos"
            );
        }
    }
}