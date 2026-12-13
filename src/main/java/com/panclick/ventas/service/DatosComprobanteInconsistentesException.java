package com.panclick.ventas.service;

// Identifica exclusivamente rechazos comerciales al leer el historial para un comprobante.
// El generador puede registrar el intento. Los errores de persistencia conservan su rollback.
final class DatosComprobanteInconsistentesException extends IllegalStateException {

    // CONSTRUCTOR
    DatosComprobanteInconsistentesException(String mensaje) {
        super(mensaje);
    }
}
