package com.panclick.pedidos.service;

// Representa una cotización que no puede utilizarse
// para confirmar o modificar un pedido.
public class CotizacionPedidoInvalidaException
        extends RuntimeException {

    // IDENTIFICADOR

    private static final long serialVersionUID = 1L;

    // CONSTRUCTOR

    // Permite informar que la cotización no está disponible
    // sin revelar información de otros usuarios o sesiones.
    public CotizacionPedidoInvalidaException(
            String mensaje) {

        super(mensaje);
    }
}