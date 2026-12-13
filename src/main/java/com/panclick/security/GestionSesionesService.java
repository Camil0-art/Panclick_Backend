package com.panclick.security;

// Componentes para gestionar las solicitudes y respuestas HTTP.
import org.springframework.transaction.support.TransactionOperations;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// Componentes de autenticación y seguridad.
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;

// Componentes de Spring.
import org.springframework.stereotype.Service;

// DTO utilizado para iniciar sesión.
import com.panclick.usuarios.dto.InicioSesionDTO;

// Gestiona las sesiones autenticadas de los usuarios de Panclick.
@Service
public class GestionSesionesService {

    private final TransactionOperations transacciones;
    private final RegistroSesiones registroSesiones;
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final SessionAuthenticationStrategy sessionAuthenticationStrategy;
    private final SecurityContextLogoutHandler logoutHandler;

    // Controla las solicitudes de autenticación por IP.
    private final ControlIntentosIpService controlIntentosIpService;

    // Inyección de los componentes de seguridad.
    public GestionSesionesService(
            AuthenticationManager authenticationManager,
            SecurityContextRepository securityContextRepository,
            SessionAuthenticationStrategy sessionAuthenticationStrategy,
            ControlIntentosIpService controlIntentosIpService, RegistroSesiones registroSesiones,
            TransactionOperations transacciones) {

        this.transacciones = transacciones;
        this.registroSesiones = registroSesiones;
        this.authenticationManager = authenticationManager;
        this.securityContextRepository = securityContextRepository;
        this.sessionAuthenticationStrategy = sessionAuthenticationStrategy;
        this.controlIntentosIpService = controlIntentosIpService;

        // Configurar la limpieza del contexto al cerrar sesión.
        this.logoutHandler = new SecurityContextLogoutHandler();

        this.logoutHandler.setSecurityContextRepository(
                securityContextRepository);

        this.logoutHandler.setInvalidateHttpSession(true);
        this.logoutHandler.setClearAuthentication(true);
    }

    // Autenticar al usuario y establecer una sesión segura.
    public UsuarioAutenticado iniciarSesion(
            InicioSesionDTO datos,
            HttpServletRequest request,
            HttpServletResponse response) {

        // Comprobar que se recibieron los datos de autenticación.
        if (datos == null) {

            throw new BadCredentialsException(
                    "Correo o contraseña incorrectos");
        }

        // Obtener la dirección IP de la solicitud.
        // No se utilizan encabezados enviados por el cliente.
        String direccionIp = request.getRemoteAddr();

        // Comprobar y registrar la solicitud de autenticación.
        if (!controlIntentosIpService.permitirAutenticacion(
                direccionIp)) {

            throw new BadCredentialsException(
                    "Correo o contraseña incorrectos");
        }

        // Una IP restringida tampoco ocupa una conexión a MySQL.
        return transacciones.execute(estado -> autenticarYGuardar(datos, request, response));
    }

    // Mantiene el bloqueo de la fila desde la lectura de credenciales hasta registrar la sesión.
    private UsuarioAutenticado autenticarYGuardar(InicioSesionDTO datos,
            HttpServletRequest request, HttpServletResponse response) {
        // Construir la solicitud de autenticación.
        Authentication solicitud =
                UsernamePasswordAuthenticationToken.unauthenticated(
                        datos.correo(),
                        datos.contrasena());

        // Validar las credenciales mediante el proveedor configurado.
        // El proveedor también controla los intentos por correo.
        Authentication autenticacion =
                authenticationManager.authenticate(solicitud);

        // Comprobar que la identidad autenticada sea válida.
        if (!autenticacion.isAuthenticated()
                || !(autenticacion.getPrincipal()
                        instanceof UsuarioAutenticado usuario)) {

            throw new BadCredentialsException(
                    "Correo o contraseña incorrectos");
        }

        // Dos logins que comparten la cookie anónima no deben mezclar contexto y titular.
        synchronized (request.getSession()) {
            establecerSesion(request, response, autenticacion, usuario);
        }
        return usuario;
    }

    // Publica el vínculo y el contexto de un mismo titular durante la transacción de login.
    private void establecerSesion(HttpServletRequest request, HttpServletResponse response,
            Authentication autenticacion, UsuarioAutenticado usuario) {
        // Un nuevo login desde una sesión autenticada debe tener un vínculo propio.
        var previa = request.getSession(false);
        if (previa != null && registroSesiones.estaRegistrada(previa)) {
            previa.invalidate();
        }
        sessionAuthenticationStrategy.onAuthentication(
                autenticacion,
                request,
                response);

        // Crear el contexto de seguridad del usuario autenticado.
        SecurityContext contexto =
                SecurityContextHolder.createEmptyContext();

        contexto.setAuthentication(autenticacion);

        SecurityContextHolder.setContext(contexto);

        // Guardar el contexto para las siguientes peticiones HTTP.
        registroSesiones.registrar(usuario.getIdUsuario(), request.getSession());
        securityContextRepository.saveContext(contexto, request, response);
    }

    // Consultar la identidad del usuario de la sesión actual.
    public UsuarioAutenticado consultarSesionActual() {

        Authentication autenticacion =
                SecurityContextHolder.getContext()
                        .getAuthentication();

        // Impedir consultas sin una autenticación válida.
        if (autenticacion == null
                || !autenticacion.isAuthenticated()
                || !(autenticacion.getPrincipal()
                        instanceof UsuarioAutenticado usuario)) {

            throw new BadCredentialsException(
                    "Debes iniciar sesión");
        }

        return usuario;
    }

    // Invalidar la sesión y eliminar el contexto de seguridad.
    public void cerrarSesion(
            HttpServletRequest request,
            HttpServletResponse response) {

        Authentication autenticacion =
                SecurityContextHolder.getContext()
                        .getAuthentication();

        logoutHandler.logout(
                request,
                response,
                autenticacion);
    }
}