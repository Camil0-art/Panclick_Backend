package com.panclick.security;

import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import com.panclick.usuarios.dto.InicioSesionDTO;
import com.panclick.usuarios.dto.UsuarioRespuestaDTO;
import com.panclick.usuarios.service.AutenticacionService;

// Integra la autenticación de Panclick con Spring Security.
@Component
public class ProveedorAutenticacion implements AuthenticationProvider {

    // Servicio encargado de validar las credenciales del usuario.
    private final AutenticacionService autenticacionService;

    // Servicio encargado de controlar los intentos de autenticación.
    private final ControlIntentosService controlIntentosService;

    // Recibe los servicios mediante inyección de dependencias.
    public ProveedorAutenticacion(
            AutenticacionService autenticacionService,
            ControlIntentosService controlIntentosService) {

        this.autenticacionService = autenticacionService;

        this.controlIntentosService = controlIntentosService;
    }

    // Recibe y autentica las credenciales enviadas por el usuario.
    @Override
    public Authentication authenticate(
            Authentication authentication) {

        // Obtiene el correo recibido en la solicitud.
        String correo = authentication.getName();

        // Comprueba que la contraseña recibida sea de tipo String.
        if (!(authentication.getCredentials() instanceof String contrasena)) {

            throw new BadCredentialsException(
                "Correo o contraseña incorrectos"
            );
        }

        // Ejecuta la autenticación bajo el control de intentos.
        return controlIntentosService.ejecutarIntento(
            correo,
            () -> autenticarCredenciales(correo, contrasena)
        );
    }

    // Valida las credenciales y construye la identidad autenticada.
    private Authentication autenticarCredenciales(
            String correo,
            String contrasena) {

        // Agrupa los datos recibidos en el DTO de inicio de sesión.
        InicioSesionDTO datos = new InicioSesionDTO(
            correo,
            contrasena
        );

        // Valida las credenciales, el estado de la cuenta
        // y la verificación del correo.
        UsuarioRespuestaDTO usuario =
                autenticacionService.autenticar(datos);

        // Comprueba que el usuario tenga un rol permitido.
        if (!UsuarioAutenticado.esRolPermitido(usuario.rol())) {

            throw new BadCredentialsException(
                "Correo o contraseña incorrectos"
            );
        }

        // Construye la identidad del usuario autenticado.
        UsuarioAutenticado principal = new UsuarioAutenticado(
            usuario.idUsuario(),
            usuario.correo(),
            usuario.rol()
        );

        // Genera la autenticación reconocida por Spring Security.
        // No conserva la contraseña dentro de la sesión.
        return UsernamePasswordAuthenticationToken.authenticated(
            principal,
            null,
            principal.getAuthorities()
        );
    }

    // Indica qué tipo de autenticación admite este proveedor.
    @Override
    public boolean supports(Class<?> authentication) {

        // Admite autenticación mediante usuario y contraseña.
        return UsernamePasswordAuthenticationToken.class
            .isAssignableFrom(authentication);
    }
}