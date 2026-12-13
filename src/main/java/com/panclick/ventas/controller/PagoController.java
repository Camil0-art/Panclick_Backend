package com.panclick.ventas.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.annotation.*;

import com.panclick.pedidos.model.ModalidadEntrega;
import com.panclick.ventas.dto.DatosPago;
import com.panclick.ventas.service.PagoPedidoService;

// Expone las operaciones REST relacionadas
// con los pagos de pedidos y métodos disponibles.
@RestController
@RequestMapping("/api")
public class PagoController {

    // DEPENDENCIAS

    private final PagoPedidoService pagos;

    // CONSTRUCTOR

    // Inyecta el servicio encargado de gestionar
    // las operaciones financieras de los pedidos.
    public PagoController(PagoPedidoService pagos) {

        this.pagos = pagos;
    }

    // CONSULTA DE MÉTODOS DE PAGO

    // Devuelve los métodos activos disponibles
    // para la modalidad de entrega seleccionada.
    @GetMapping("/metodos-pago")
    public ResponseEntity<List<DatosPago.MetodoDisponible>>
            consultarMetodos(
                @RequestParam("modalidad")
                ModalidadEntrega modalidad) {

        return ResponseEntity.ok(
            pagos.consultarMetodos(modalidad)
        );
    }

    // CONSULTA FINANCIERA

    // Devuelve los pagos registrados y el saldo
    // de un pedido autorizado.
    @GetMapping("/pedidos/{idPedido}/pagos")
    public ResponseEntity<DatosPago.Consulta> consultar(
            @PathVariable("idPedido") Long idPedido) {

        return ResponseEntity.ok(
            pagos.consultar(idPedido)
        );
    }

    // REGISTRO DE PAGOS

    // Registra un pago pendiente de confirmación.
    // No considera recibido el dinero automáticamente.
    @PostMapping("/pedidos/{idPedido}/pagos")
    public ResponseEntity<DatosPago.Resultado> registrar(
            @PathVariable("idPedido") Long idPedido,
            @RequestBody DatosPago.Registro datos) {

        DatosPago.Resultado resultado =
            pagos.registrar(idPedido, datos);

        return ResponseEntity
            .status(HttpStatus.CREATED)
            .body(resultado);
    }

    // CONFIRMACIÓN DE PAGOS

    // Confirma la recepción efectiva de un pago
    // y actualiza el estado financiero del pedido.
    @PostMapping(
        "/pedidos/{idPedido}/pagos/{idPago}/confirmacion"
    )
    public ResponseEntity<DatosPago.Resultado> confirmar(
            @PathVariable("idPedido") Long idPedido,
            @PathVariable("idPago") Long idPago,
            @RequestBody DatosPago.Confirmacion datos) {

        return ResponseEntity.ok(
            pagos.confirmar(
                idPedido,
                idPago,
                datos
            )
        );
    }

    // Confirma un ingreso electrónico sin referencia con motivo y evidencia privada.
    @PostMapping("/pedidos/{idPedido}/pagos/{idPago}/confirmacion-sin-referencia")
    public ResponseEntity<DatosPago.Resultado> confirmarSinReferencia(
            @PathVariable Long idPedido, @PathVariable Long idPago,
            @RequestBody DatosPago.ConfirmacionSinReferencia datos) {
        return ResponseEntity.ok(pagos.confirmarSinReferencia(idPedido, idPago, datos));
    }
}
