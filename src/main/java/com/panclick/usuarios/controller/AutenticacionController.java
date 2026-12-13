package com.panclick.usuarios.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

import com.panclick.security.GestionSesionesService;
import com.panclick.security.UsuarioAutenticado;
import com.panclick.usuarios.dto.InicioSesionDTO;

// Controlador REST para la autenticación y las sesiones
@RestController
@RequestMapping("/api/autenticacion")
public class AutenticacionController {

    private final GestionSesionesService gestionSesionesService;

    // Inyección del servicio de gestión de sesiones
    public AutenticacionController(
            GestionSesionesService gestionSesionesService) {

        this.gestionSesionesService = gestionSesionesService;
    }

    // Datos básicos que se devuelven al usuario autenticado
    public record SesionRespuesta(
            Long idUsuario,
            String correo,
            String rol) {
    }

    // Información necesaria para utilizar la protección CSRF
    public record CsrfRespuesta(
            String headerName,
            String parameterName,
            String token) {
    }

    // Respuesta genérica para errores de autenticación
    public record ErrorRespuesta(
            String codigo,
            String mensaje) {
    }

    // Obtener el token CSRF antes de realizar operaciones protegidas
    @GetMapping("/csrf")
    public ResponseEntity<CsrfRespuesta> consultarTokenCsrf(
            CsrfToken csrfToken) {

        CsrfRespuesta respuesta = new CsrfRespuesta(
                csrfToken.getHeaderName(),
                csrfToken.getParameterName(),
                csrfToken.getToken());

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(respuesta);
    }

    // Iniciar sesión mediante correo y contraseña
    @PostMapping("/iniciar-sesion")
    public ResponseEntity<SesionRespuesta> iniciarSesion(
            @Valid @RequestBody InicioSesionDTO datos,
            HttpServletRequest request,
            HttpServletResponse response) {

        UsuarioAutenticado usuario =
                gestionSesionesService.iniciarSesion(
                        datos,
                        request,
                        response);

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(construirRespuesta(usuario));
    }

    // Consultar la sesión del usuario autenticado
    @GetMapping("/sesion")
    public ResponseEntity<SesionRespuesta> consultarSesion() {

        UsuarioAutenticado usuario =
                gestionSesionesService.consultarSesionActual();

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(construirRespuesta(usuario));
    }

    // Cerrar la sesión del usuario autenticado
    @PostMapping("/cerrar-sesion")
    public ResponseEntity<Void> cerrarSesion(
            HttpServletRequest request,
            HttpServletResponse response) {

        gestionSesionesService.cerrarSesion(
                request,
                response);

        return ResponseEntity.noContent()
                .cacheControl(CacheControl.noStore())
                .build();
    }

    // Construir una respuesta sin exponer información sensible
    private SesionRespuesta construirRespuesta(
            UsuarioAutenticado usuario) {

        return new SesionRespuesta(
                usuario.getIdUsuario(),
                usuario.getCorreo(),
                usuario.getRol());
    }

    // Gestionar los errores de autenticación sin revelar detalles internos
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErrorRespuesta> manejarErrorAutenticacion(
            AuthenticationException excepcion) {

        ErrorRespuesta respuesta = new ErrorRespuesta(
                "AUTENTICACION_INVALIDA",
                "No fue posible autenticar al usuario");

        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .cacheControl(CacheControl.noStore())
                .body(respuesta);
    }
}