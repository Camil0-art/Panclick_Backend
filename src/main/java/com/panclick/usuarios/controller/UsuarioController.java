package com.panclick.usuarios.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import com.panclick.security.UsuarioAutenticado;
import com.panclick.usuarios.dto.*;
import com.panclick.usuarios.service.*;

// Expone los cambios de seguridad. Ninguna respuesta contiene el token enviado por correo.
@RestController
@RequestMapping("/api/usuarios")
public class UsuarioController {
    private final UsuarioService usuarios;
    private final AutenticacionService autenticacion;
    private final RecuperacionContrasenaService recuperacion;
    private final VerificacionCorreoService verificaciones;
    private final SolicitudesRecuperacion solicitudes;
    private final EntregaCorreo entrega;
    private final PoliticaPrivacidadService politicas;

    // Recibe servicios transaccionales para entregar solo después de confirmar los cambios.
    public UsuarioController(UsuarioService usuarios, AutenticacionService autenticacion,
            RecuperacionContrasenaService recuperacion, VerificacionCorreoService verificaciones,
            SolicitudesRecuperacion solicitudes, EntregaCorreo entrega, PoliticaPrivacidadService politicas) {
        this.usuarios = usuarios;
        this.autenticacion = autenticacion;
        this.recuperacion = recuperacion;
        this.verificaciones = verificaciones;
        this.solicitudes = solicitudes;
        this.entrega = entrega;
        this.politicas = politicas;
    }

    // El titular se obtiene del principal de sesión para las dos operaciones de perfil.
    @GetMapping("/mi-perfil")
    public UsuarioRespuestaDTO perfil(@AuthenticationPrincipal UsuarioAutenticado titular) {
        return usuarios.consultarPerfil(titular.getIdUsuario());
    }

    @PutMapping("/mi-perfil")
    public UsuarioRespuestaDTO actualizarPerfil(@AuthenticationPrincipal UsuarioAutenticado titular,
            @Valid @RequestBody ActualizarPerfilDTO datos) {
        return usuarios.actualizarPerfil(titular.getIdUsuario(), datos);
    }

    // Las consultas de terceros se reservan al administrador.
    @GetMapping
    public List<UsuarioRespuestaDTO> listar(@AuthenticationPrincipal UsuarioAutenticado administrador,
            @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "20") int cantidad) {
        return usuarios.listarUsuarios(administrador.getIdUsuario(), pagina, cantidad);
    }

    @GetMapping("/{id:[0-9]+}")
    public UsuarioRespuestaDTO cuenta(@PathVariable @Positive Long id, @AuthenticationPrincipal UsuarioAutenticado administrador) {
        return usuarios.consultarCuenta(administrador.getIdUsuario(), id);
    }

    @GetMapping("/roles")
    public List<RolRespuestaDTO> roles(@AuthenticationPrincipal UsuarioAutenticado administrador) {
        return usuarios.consultarRoles(administrador.getIdUsuario());
    }

    // Expone la política necesaria para que el registro recoja un consentimiento válido.
    @GetMapping("/politica-vigente")
    public PoliticaPrivacidadDTO politicaVigente() { return politicas.consultarPoliticaVigente(); }

    // La solicitud de registro no permite elegir rol ni obtener el token en la respuesta.
    @PostMapping("/registro")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void registrar(@Valid @RequestBody RegistroUsuarioDTO datos) {
        var resultado = usuarios.registrarUsuario(datos);
        entrega.entregar(resultado.usuario().correo(), EntregaCorreo.Motivo.VERIFICACION, resultado.tokenVerificacion());
    }

    // Responde de forma uniforme también cuando el límite se agota o el correo no existe.
    @PostMapping("/recuperacion")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void solicitar(@Valid @RequestBody SolicitudRecuperacionDTO datos, HttpServletRequest request) {
        solicitudes.solicitar(datos, request.getRemoteAddr());
    }

    // Consume el token y cambia la contraseña en una única transacción.
    @PostMapping("/restablecer-contrasena")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void restablecer(@Valid @RequestBody RestablecerContrasenaDTO datos) {
        recuperacion.restablecerContrasena(datos);
    }

    // Confirma el correo destinatario del token de registro o de cambio.
    @PostMapping("/verificar-correo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void verificar(@Valid @RequestBody VerificarCorreoDTO datos) {
        verificaciones.verificarCorreo(datos.token());
    }

    // Obtiene el titular desde la sesión y exige la contraseña actual.
    @PostMapping("/mi-contrasena")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cambiarContrasena(@AuthenticationPrincipal UsuarioAutenticado titular,
            @Valid @RequestBody CambiarContrasenaDTO datos) {
        autenticacion.cambiarContrasena(titular.getIdUsuario(), datos);
    }

    // Envía la confirmación al nuevo correo sin alterar todavía la cuenta.
    @PostMapping("/mi-correo")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void cambiarCorreo(@AuthenticationPrincipal UsuarioAutenticado titular,
            @Valid @RequestBody CambiarCorreoDTO datos) {
        String token = verificaciones.solicitarCambioCorreo(titular.getIdUsuario(), datos.nuevoCorreo(),
                datos.contrasenaActual());
        entrega.entregar(datos.nuevoCorreo(), EntregaCorreo.Motivo.VERIFICACION, token);
    }

    // El servicio comprueba de nuevo el rol y el estado del administrador en MySQL.
    @PatchMapping("/{id}/rol")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void asignarRol(@PathVariable @Positive Long id, @AuthenticationPrincipal UsuarioAutenticado administrador,
            @Valid @RequestBody AsignarRolDTO datos) {
        usuarios.asignarRol(id, datos.idRol(), administrador.getIdUsuario());
    }

    // La identidad del actor procede de la sesión, nunca del cuerpo de la petición.
    @PatchMapping("/{id}/estado")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cambiarEstado(@PathVariable @Positive Long id, @AuthenticationPrincipal UsuarioAutenticado administrador,
            @Valid @RequestBody CambiarEstadoUsuarioDTO datos) {
        usuarios.cambiarEstadoUsuario(id, datos.estaActivo(), administrador.getIdUsuario());
    }
}
