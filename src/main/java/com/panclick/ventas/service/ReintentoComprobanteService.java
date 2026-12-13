package com.panclick.ventas.service;

import org.springframework.security.access.prepost.PreAuthorize;

import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.catalogo.service.ActorCatalogo;

import com.panclick.ventas.dto.DatosComprobante;

// Gestiona los reintentos administrativos
// de generación de comprobantes comerciales.
//
// No modifica los precios, pagos, productos
// ni movimientos de inventario de una venta.
@Service
@PreAuthorize("hasRole('ADMINISTRADOR')")
public class ReintentoComprobanteService {

    // DEPENDENCIAS

    private final ActorCatalogo actor;

    private final GeneracionComprobanteService generacion;

    // CONSTRUCTOR

    // Inyecta los componentes responsables de
    // validar permisos y generar comprobantes.
    public ReintentoComprobanteService(

            ActorCatalogo actor,

            GeneracionComprobanteService generacion) {

        this.actor = actor;

        this.generacion = generacion;
    }

    // REINTENTO ADMINISTRATIVO

    // Comprueba la autorización del administrador
    // antes de iniciar una generación independiente.
    @Transactional(
        propagation = Propagation.NEVER
    )
    public DatosComprobante.ResultadoGeneracion reintentar(
            Long idComprobante) {

        if (idComprobante == null
                || idComprobante <= 0) {

            throw new IllegalArgumentException(
                "El identificador del comprobante no es válido"
            );
        }

        // Verifica que el administrador continúe
        // activo y conserve su rol autorizado.
        actor.administrador(false);

        // El servicio de generación abre su propia
        // transacción y controla los bloqueos.
        return generacion.generar(
            idComprobante
        );
    }
}