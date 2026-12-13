package com.panclick.pedidos.controller;

import java.net.URI;
import java.util.List;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.ResponseEntity;

import org.springframework.security.access.prepost.PreAuthorize;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.panclick.pedidos.dto.DatosConsultaPedido.*;

import com.panclick.pedidos.dto.DatosCotizacionPedido
    .SolicitudEntrega;

import com.panclick.pedidos.dto.DatosCotizacionPedido
    .SolicitudConfirmacion;

import com.panclick.pedidos.dto.DatosCotizacionPedido
    .CotizacionEmitida;

import com.panclick.pedidos.model.EstadoPedido;

import com.panclick.pedidos.service.ConfirmacionPedidoService;
import com.panclick.pedidos.service.ConsultaPedidoService;

// Expone las operaciones REST relacionadas con
// la cotización, confirmación y consulta de pedidos.
@RestController
@RequestMapping("/api/pedidos")
public class PedidoController {

    // DEPENDENCIAS

    private final ConfirmacionPedidoService confirmacion;

    private final ConsultaPedidoService consultas;

    // CONSTRUCTOR

    // Inyecta los servicios responsables de crear
    // y consultar pedidos.
    public PedidoController(
            ConfirmacionPedidoService confirmacion,
            ConsultaPedidoService consultas) {

        this.confirmacion = confirmacion;
        this.consultas = consultas;
    }

    // GENERACIÓN DE COTIZACIONES

    // Genera una cotización temporal del carrito
    // perteneciente al cliente autenticado.
    @PostMapping("/cotizaciones")
    @PreAuthorize("hasRole('CLIENTE')")
    public ResponseEntity<CotizacionEmitida> cotizar(
            @RequestBody SolicitudEntrega solicitud,
            HttpServletRequest peticion) {

        CotizacionEmitida resultado =
            confirmacion.cotizar(
                solicitud,
                peticion
            );

        // Evita almacenar en caché una respuesta
        // que contiene datos personales y comerciales.
        return ResponseEntity.ok()
            .header("Cache-Control", "no-store")
            .body(resultado);
    }

    // CONFIRMACIÓN DE PEDIDOS

    // Confirma una cotización aceptada y registra
    // el pedido dentro de una transacción.
    @PostMapping
    @PreAuthorize("hasRole('CLIENTE')")
    public ResponseEntity<Confirmacion> confirmar(
            @RequestBody SolicitudConfirmacion solicitud,
            HttpServletRequest peticion) {

        Long idPedido =
            confirmacion.confirmar(
                solicitud,
                peticion
            );

        Confirmacion resultado =
            new Confirmacion(
                idPedido,
                EstadoPedido.PENDIENTE
            );

        // Devuelve HTTP 201 e identifica la ubicación
        // del pedido que acaba de registrarse.
        return ResponseEntity
            .created(
                URI.create(
                    "/api/pedidos/" + idPedido
                )
            )
            .header("Cache-Control", "no-store")
            .body(resultado);
    }

    // LISTADO DE PEDIDOS

    // Consulta los pedidos permitidos para el usuario.
    // Permite filtrar por estado y utilizar paginación.
    @GetMapping
    @PreAuthorize(
        "hasAnyRole('CLIENTE', 'VENDEDOR', 'ADMINISTRADOR')"
    )
    public ResponseEntity<PaginaPedidos> listar(
            @RequestParam(defaultValue = "0")
            Integer pagina,

            @RequestParam(defaultValue = "20")
            Integer limite,

            @RequestParam(required = false)
            EstadoPedido estado) {

        PaginaPedidos resultado =
            consultas.listar(
                pagina,
                limite,
                estado
            );

        return ResponseEntity.ok()
            .header("Cache-Control", "no-store")
            .body(resultado);
    }

    // CONSULTA INDIVIDUAL

    // Recupera los detalles de un pedido después
    // de verificar los permisos y su propiedad.
    @GetMapping("/{idPedido}")
    @PreAuthorize(
        "hasAnyRole('CLIENTE', 'VENDEDOR', 'ADMINISTRADOR')"
    )
    public ResponseEntity<Detalle> consultar(
            @PathVariable Long idPedido) {

        Detalle resultado =
            consultas.consultar(idPedido);

        return ResponseEntity.ok()
            .header("Cache-Control", "no-store")
            .body(resultado);
    }

    // HISTORIAL DE ESTADOS

    // Consulta los cambios de estado registrados
    // para un pedido autorizado.
    @GetMapping("/{idPedido}/historial")
    @PreAuthorize(
        "hasAnyRole('CLIENTE', 'VENDEDOR', 'ADMINISTRADOR')"
    )
    public ResponseEntity<List<CambioEstado>>
            consultarHistorial(
                @PathVariable Long idPedido) {

        List<CambioEstado> resultado =
            consultas.consultarHistorial(
                idPedido
            );

        return ResponseEntity.ok()
            .header("Cache-Control", "no-store")
            .body(resultado);
    }
}