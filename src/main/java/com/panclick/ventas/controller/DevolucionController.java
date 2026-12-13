package com.panclick.ventas.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.annotation.*;

import com.panclick.ventas.dto.DatosDevolucion;
import com.panclick.ventas.service.DevolucionPedidoService;

// Expone las operaciones REST relacionadas
// con las devoluciones económicas de pedidos.
@RestController
@RequestMapping("/api/pedidos/{idPedido}/devoluciones")
public class DevolucionController {

    // DEPENDENCIAS

    private final DevolucionPedidoService devoluciones;

    // CONSTRUCTOR

    // Inyecta el servicio encargado de gestionar
    // las obligaciones económicas de devolución.
    public DevolucionController(
            DevolucionPedidoService devoluciones) {

        this.devoluciones = devoluciones;
    }

    // CONSULTA DE DEVOLUCIONES

    // Devuelve las devoluciones registradas,
    // los importes disponibles y el saldo del pedido.
    @GetMapping
    public ResponseEntity<DatosDevolucion.Consulta> consultar(
            @PathVariable("idPedido") Long idPedido) {

        return ResponseEntity.ok(
            devoluciones.consultar(idPedido)
        );
    }

    // REGISTRO DE DEVOLUCIONES

    // Registra una obligación económica pendiente
    // sin confirmar automáticamente su realización.
    @PostMapping
    public ResponseEntity<DatosDevolucion.Resultado> registrar(
            @PathVariable("idPedido") Long idPedido,
            @RequestBody DatosDevolucion.Registro datos) {

        DatosDevolucion.Resultado resultado =
            devoluciones.registrar(
                idPedido,
                datos
            );

        return ResponseEntity
            .status(HttpStatus.CREATED)
            .body(resultado);
    }

    // CONFIRMACIÓN DE DEVOLUCIONES

    // Confirma la devolución efectiva del dinero
    // y actualiza la situación financiera del pedido.
    @PostMapping("/{idDevolucion}/confirmacion")
    public ResponseEntity<DatosDevolucion.Resultado> confirmar(
            @PathVariable("idPedido") Long idPedido,
            @PathVariable("idDevolucion") Long idDevolucion,
            @RequestBody DatosDevolucion.Confirmacion datos) {

        return ResponseEntity.ok(
            devoluciones.confirmar(
                idPedido,
                idDevolucion,
                datos
            )
        );
    }
}