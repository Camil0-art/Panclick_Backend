package com.panclick.ventas.exception;

// Representa un fallo durante la recuperación
// o verificación de un comprobante PDF.
//
// Evita divulgar detalles internos del almacenamiento
// mediante las respuestas HTTP de Panclick.
public class ArchivoComprobanteNoDisponibleException
        extends RuntimeException {

    // IDENTIFICADOR DE SERIALIZACIÓN

    private static final long serialVersionUID = 1L;

    // CONSTRUCTOR

    // Conserva la causa técnica para su tratamiento
    // interno sin utilizarla como mensaje público.
    public ArchivoComprobanteNoDisponibleException(
            Throwable causa) {

        super(
            "El archivo del comprobante no está disponible",
            causa
        );
    }
}