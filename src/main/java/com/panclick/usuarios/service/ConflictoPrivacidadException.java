package com.panclick.usuarios.service;

// Diferencia los conflictos de estado de privacidad de los errores públicos de credenciales.
public class ConflictoPrivacidadException extends IllegalStateException {
    public ConflictoPrivacidadException(String mensaje) {
        super(mensaje);
    }
}
