package com.panclick.pedidos.controller;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.panclick.pedidos.dto.DatosReaperturaPedido.*;
import com.panclick.pedidos.service.ReaperturaPedidoService;

// Expone la operación administrativa encargada
// de reabrir pedidos cancelados.
@RestController
@RequestMapping("/api/pedidos/{idPedido}/reapertura")
@PreAuthorize("hasRole('ADMINISTRADOR')")
public class ReaperturaPedidoController {

    // DEPENDENCIAS

    private final ReaperturaPedidoService reaperturas;

    // CONSTRUCTOR

    public ReaperturaPedidoController(
            ReaperturaPedidoService reaperturas) {

        this.reaperturas = reaperturas;
    }

    // REAPERTURA ADMINISTRATIVA

    // Solicita la reapertura de un pedido cancelado.
    //
    // El servicio debe verificar las existencias,
    // las devoluciones, los cupos y la situación
    // financiera antes de cambiar su estado.
    @PostMapping
    public ResponseEntity<Resultado> reabrir(
            @PathVariable Long idPedido,
            @Valid @RequestBody Solicitud solicitud) {

        Resultado resultado = reaperturas.reabrir(
            idPedido,
            solicitud
        );

        return ResponseEntity.ok()
            .header("Cache-Control", "no-store")
            .body(resultado);
    }
}