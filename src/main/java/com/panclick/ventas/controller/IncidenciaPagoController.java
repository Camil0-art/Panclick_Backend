package com.panclick.ventas.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.panclick.ventas.dto.DatosIncidenciaPago;
import com.panclick.ventas.model.EstadoIncidenciaPago;
import com.panclick.ventas.service.IncidenciaPagoService;

// Expone las operaciones relacionadas con el registro,
// revisión y resolución de incidencias financieras.
@RestController
@RequestMapping("/api")
@PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR')")
public class IncidenciaPagoController {

    // DEPENDENCIAS

    private final IncidenciaPagoService incidencias;

    // CONSTRUCTOR

    // Inyecta el servicio encargado de gestionar
    // las incidencias económicas de los pedidos.
    public IncidenciaPagoController(
            IncidenciaPagoService incidencias) {

        this.incidencias = incidencias;
    }

    // CONSULTA DE INCIDENCIAS DEL PEDIDO

    // Recupera las incidencias de un pedido autorizado.
    @GetMapping("/pedidos/{idPedido}/incidencias")
    public ResponseEntity<
            List<DatosIncidenciaPago.IncidenciaRegistrada>>
            consultarPorPedido(
                @PathVariable("idPedido")
                Long idPedido) {

        return ResponseEntity.ok()
            .header("Cache-Control", "no-store")
            .body(
                incidencias.consultarPorPedido(
                    idPedido
                )
            );
    }

    // REGISTRO DE INCIDENCIAS

    // Registra un problema financiero identificado.
    @PostMapping("/pedidos/{idPedido}/incidencias")
    public ResponseEntity<
            DatosIncidenciaPago.IncidenciaRegistrada>
            registrar(
                @PathVariable("idPedido")
                Long idPedido,

                @RequestBody
                DatosIncidenciaPago.Registro datos) {

        return ResponseEntity
            .status(HttpStatus.CREATED)
            .header("Cache-Control", "no-store")
            .body(
                incidencias.registrar(
                    idPedido,
                    datos
                )
            );
    }

    // REVISIÓN DE INCIDENCIAS

    // Inicia el proceso de investigación del problema.
    @PostMapping(
        "/pedidos/{idPedido}/incidencias/"
        + "{idIncidencia}/revision"
    )
    public ResponseEntity<
            DatosIncidenciaPago.IncidenciaRegistrada>
            revisar(
                @PathVariable("idPedido")
                Long idPedido,

                @PathVariable("idIncidencia")
                Long idIncidencia,

                @RequestBody
                DatosIncidenciaPago.Revision datos) {

        return ResponseEntity.ok()
            .header("Cache-Control", "no-store")
            .body(
                incidencias.revisar(
                    idPedido,
                    idIncidencia,
                    datos
                )
            );
    }

    // RESOLUCIÓN DE INCIDENCIAS

    // Finaliza el proceso de revisión.
    // Esta operación queda reservada al administrador.
    @PostMapping(
        "/pedidos/{idPedido}/incidencias/"
        + "{idIncidencia}/resolucion"
    )
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<
            DatosIncidenciaPago.IncidenciaRegistrada>
            resolver(
                @PathVariable("idPedido")
                Long idPedido,

                @PathVariable("idIncidencia")
                Long idIncidencia,

                @RequestBody
                DatosIncidenciaPago.Resolucion datos) {

        return ResponseEntity.ok()
            .header("Cache-Control", "no-store")
            .body(
                incidencias.resolver(
                    idPedido,
                    idIncidencia,
                    datos
                )
            );
    }

    // CONSULTA ADMINISTRATIVA

    // Permite al administrador consultar incidencias
    // según su estado actual.
    @GetMapping("/admin/incidencias-pago")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<
            List<DatosIncidenciaPago.IncidenciaRegistrada>>
            listarPorEstado(
                @RequestParam("estado")
                EstadoIncidenciaPago estado) {

        return ResponseEntity.ok()
            .header("Cache-Control", "no-store")
            .body(
                incidencias.listarPorEstado(estado)
            );
    }
}