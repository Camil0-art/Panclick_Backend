package com.panclick.pedidos.controller;

import org.springframework.web.bind.annotation.*;
import com.panclick.pedidos.dto.CambioPedido;
import com.panclick.pedidos.service.EstadoPedidoService;

// Expone los cambios de estado protegidos por sesión, propiedad y CSRF.
@RestController
@RequestMapping("/api/pedidos/{id}")
public class EstadoPedidoController {
    // DEPENDENCIAS
    private final EstadoPedidoService estados;

    // CONSTRUCTOR
    public EstadoPedidoController(EstadoPedidoService estados) {
        this.estados = estados;
    }

    // OPERACIONES
    @PostMapping("/transiciones")
    public CambioPedido.Resultado cambiar(@PathVariable Long id, @RequestBody CambioPedido.Transicion datos) {
        return estados.cambiar(id, datos);
    }

    @PostMapping("/cancelacion")
    public CambioPedido.Resultado cancelar(@PathVariable Long id, @RequestBody CambioPedido.Cancelacion datos) {
        return estados.cancelar(id, datos);
    }
}
