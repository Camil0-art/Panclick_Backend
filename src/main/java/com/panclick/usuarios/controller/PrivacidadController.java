package com.panclick.usuarios.controller;

import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import com.panclick.security.UsuarioAutenticado;
import com.panclick.usuarios.dto.*;
import com.panclick.usuarios.service.AutorizacionTratamientoService;
import com.panclick.usuarios.service.PoliticaPrivacidadService;

// El registro público conserva su ruta. Todas las escrituras siguientes requieren sesión y CSRF.
@RestController
@RequestMapping("/api/usuarios")
public class PrivacidadController {
    private final PoliticaPrivacidadService politicas;
    private final AutorizacionTratamientoService autorizaciones;

    public PrivacidadController(PoliticaPrivacidadService politicas, AutorizacionTratamientoService autorizaciones) {
        this.politicas = politicas;
        this.autorizaciones = autorizaciones;
    }

    @GetMapping("/politicas")
    public List<PoliticaPrivacidadDTO> listar(@RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "20") int cantidad) {
        return politicas.listarPoliticas(pagina, cantidad);
    }

    @GetMapping("/politicas/{id}")
    public PoliticaPrivacidadDTO consultar(@PathVariable @Positive Long id) {
        return politicas.consultarPorId(id);
    }

    @PostMapping("/politicas")
    @ResponseStatus(HttpStatus.CREATED)
    public PoliticaPrivacidadDTO crear(@Valid @RequestBody BorradorPoliticaDTO datos) {
        return politicas.crearBorrador(datos);
    }

    @PatchMapping("/politicas/{id}/publicar")
    public PoliticaPrivacidadDTO publicar(@PathVariable @Positive Long id, @Valid @RequestBody PublicarPoliticaDTO datos) {
        return politicas.publicar(id, datos);
    }

    // Solo se aceptan los dos campos editables del borrador.
    @PutMapping("/politicas/{id}")
    public PoliticaPrivacidadDTO editar(@PathVariable @Positive Long id, @Valid @RequestBody EditarPoliticaDTO datos) {
        return politicas.editar(id, datos);
    }

    // La ruta identifica explícitamente la política anterior y el borrador sucesor.
    @PatchMapping("/politicas/{id}/sustituir/{idNueva}")
    public PoliticaPrivacidadDTO sustituir(@PathVariable @Positive Long id, @PathVariable @Positive Long idNueva,
            @Valid @RequestBody PublicarPoliticaDTO datos) {
        return politicas.sustituir(id, idNueva, datos);
    }

    @PatchMapping("/politicas/{id}/retirar")
    public PoliticaPrivacidadDTO retirar(@PathVariable @Positive Long id) {
        return politicas.retirar(id);
    }

    @GetMapping("/mis-autorizaciones")
    public List<HistorialAutorizacionDTO> historial(@AuthenticationPrincipal UsuarioAutenticado titular,
            @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "20") int cantidad) {
        return autorizaciones.historial(titular.getIdUsuario(), pagina, cantidad);
    }

    @GetMapping("/{id}/autorizaciones")
    public List<HistorialAutorizacionDTO> historialAdministrativo(@PathVariable @Positive Long id,
            @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "20") int cantidad) {
        return autorizaciones.historial(id, pagina, cantidad);
    }

    @PostMapping("/mis-autorizaciones")
    @ResponseStatus(HttpStatus.CREATED)
    public void aceptar(@AuthenticationPrincipal UsuarioAutenticado titular, @Valid @RequestBody AutorizacionTratamientoDTO datos) {
        autorizaciones.actualizarAutorizacion(titular.getIdUsuario(), datos.idPolitica(), datos.autorizaTratamientoDatos());
    }

    // El servicio comprueba propiedad o rol administrativo vigente antes de revocar.
    @PatchMapping("/autorizaciones/{id}/revocar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revocar(@PathVariable @Positive Long id, @AuthenticationPrincipal UsuarioAutenticado actor,
            @Valid @RequestBody RevocarAutorizacionDTO datos) {
        autorizaciones.revocarAutorizacion(id, actor.getIdUsuario(), datos.motivo());
    }
}
