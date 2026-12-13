package com.panclick.ventas.service;

import java.io.IOException;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.LockModeType;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.security.access.prepost.PreAuthorize;

import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.ventas.dto.DatosComprobante;

import com.panclick.ventas.exception
    .ArchivoComprobanteNoDisponibleException;

import com.panclick.ventas.model.ComprobanteVenta;
import com.panclick.ventas.model.Venta;

import com.panclick.ventas.repository.ComprobanteVentaRepository;
import com.panclick.ventas.repository.VentaRepository;

// Gestiona la recuperación segura de comprobantes PDF.
//
// Verifica la identidad, propiedad, estado comercial
// e integridad antes de entregar el documento.
@Service
@PreAuthorize(
    "hasAnyRole('ADMINISTRADOR', 'VENDEDOR', 'CLIENTE')"
)
public class DescargaComprobanteService {

    // CONSTANTES

    private static final Logger LOGGER =
        LoggerFactory.getLogger(
            DescargaComprobanteService.class
        );

    // DEPENDENCIAS

    private final ConsultaComprobanteService consultas;

    private final ComprobanteVentaRepository comprobantes;

    private final VentaRepository ventas;

    private final AlmacenamientoComprobanteService almacenamiento;

    private final EntityManager entidades;

    // CONSTRUCTOR

    // Inyecta los componentes de autorización,
    // persistencia y almacenamiento privado.
    public DescargaComprobanteService(

            ConsultaComprobanteService consultas,

            ComprobanteVentaRepository comprobantes,

            VentaRepository ventas,

            AlmacenamientoComprobanteService almacenamiento,

            EntityManager entidades) {

        this.consultas = consultas;

        this.comprobantes = comprobantes;

        this.ventas = ventas;

        this.almacenamiento = almacenamiento;

        this.entidades = entidades;
    }

    // DESCARGA SEGURA

    // Recupera el PDF únicamente después de comprobar
    // los permisos y su huella de integridad SHA-256.
    @Transactional(
        isolation = Isolation.READ_COMMITTED
    )
    public DatosComprobante.Descarga descargar(
            Long idComprobante) {

        // Bloquea al usuario para coordinar la descarga
        // con posibles cambios de rol o desactivaciones.
        ConsultaComprobanteService.Identidad identidad =
            consultas.identificarUsuario(true);

        // Comprueba inicialmente la propiedad
        // antes de bloquear los registros comerciales.
        ComprobanteVenta referencia =
            consultas.buscarAutorizado(

                idComprobante,

                identidad
            );

        Long idVenta =
            referencia.getVenta().getIdVenta();

        // BLOQUEO DE LA VENTA

        // Mantiene el orden de bloqueo utilizado
        // durante la generación de comprobantes.
        Venta venta =
            ventas.buscarPorIdConBloqueo(idVenta)
                .orElseThrow(() ->
                    new EntityNotFoundException(
                        "Comprobante no encontrado"
                    )
                );

        // BLOQUEO DEL COMPROBANTE

        // Coordina la descarga con posibles
        // generaciones o anulaciones simultáneas.
        ComprobanteVenta comprobante =
            comprobantes.buscarPorIdConBloqueo(
                idComprobante
            )
            .orElseThrow(() ->
                new EntityNotFoundException(
                    "Comprobante no encontrado"
                )
            );

        // Actualiza la información después
        // de adquirir los bloqueos correspondientes.
        entidades.refresh(

            venta,

            LockModeType.PESSIMISTIC_WRITE
        );

        entidades.refresh(

            comprobante,

            LockModeType.PESSIMISTIC_WRITE
        );

        // REVALIDACIÓN DE PERMISOS

        consultas.validarPropiedad(

            venta,

            identidad
        );

        // Comprueba el estado comercial actualizado.
        if (!consultas.permiteDescarga(
                comprobante)) {

            throw new IllegalStateException(
                "El comprobante no está disponible "
                + "para descarga"
            );
        }

        // RECUPERACIÓN Y VERIFICACIÓN DEL ARCHIVO

        byte[] contenido;

        try {

            contenido =
                almacenamiento.recuperarVerificado(

                    comprobante.getIdComprobante(),

                    comprobante.getRutaArchivoPdf(),

                    comprobante.getHashArchivoPdf()
                );

        } catch (
            IOException
            | IllegalArgumentException
            | SecurityException excepcion
        ) {

            // Registra únicamente información técnica
            // que no expone rutas ni datos personales.
            LOGGER.error(

                "Fallo de recuperación del comprobante {}. Tipo: {}",

                idComprobante,

                excepcion.getClass().getSimpleName()
            );

            throw new ArchivoComprobanteNoDisponibleException(
                excepcion
            );
        }

        // NOMBRE COMERCIAL DEL DOCUMENTO

        String nombreArchivo =
            construirNombre(
                comprobante.getNumeroComprobante()
            );

        return new DatosComprobante.Descarga(

            nombreArchivo,

            contenido
        );
    }

    // CONSTRUCCIÓN DEL NOMBRE

    // Utiliza exclusivamente el número comercial
    // para construir un nombre seguro de descarga.
    private String construirNombre(
            String numeroComprobante) {

        if (numeroComprobante == null

                || !numeroComprobante.matches(
                    "[A-Za-z0-9-]{1,50}")) {

            throw new IllegalStateException(
                "La numeración del comprobante no es válida"
            );
        }

        return "Panclick-"
            + numeroComprobante
            + ".pdf";
    }
}