package com.panclick.usuarios.service;

// Contrato interno del canal de entrega. El destinatario y el secreto nunca se registran.
public interface EntregaCorreo {
    enum Motivo { RECUPERACION, VERIFICACION }

    // Entrega únicamente al correo asociado a la operación confirmada en MySQL.
    void entregar(String correo, Motivo motivo, String token);
}
