package com.panclick.ventas.service;

import java.util.Optional;

import jakarta.persistence.EntityNotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.ventas.model.ComprobanteVenta;
import com.panclick.ventas.model.EstadoComprobante;
import com.panclick.ventas.model.EstadoVenta;
import com.panclick.ventas.model.Venta;

import com.panclick.ventas.repository.ComprobanteVentaRepository;
import com.panclick.ventas.repository.VentaRepository;

// Gestiona el registro inicial de los comprobantes
// comerciales asociados con las ventas.
//
// El registro del comprobante forma parte de la
// transacción comercial, pero la generación del PDF
// se ejecutará mediante un procedimiento independiente.
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class RegistroComprobanteService {

    // DEPENDENCIAS

    private final VentaRepository ventas;

    private final ComprobanteVentaRepository comprobantes;

    private final NumeracionComprobanteService numeracion;

    // CONSTRUCTOR

    // Inyecta los componentes necesarios para
    // registrar comprobantes comerciales únicos.
    public RegistroComprobanteService(
            VentaRepository ventas,
            ComprobanteVentaRepository comprobantes,
            NumeracionComprobanteService numeracion) {

        this.ventas = ventas;
        this.comprobantes = comprobantes;
        this.numeracion = numeracion;
    }

    // REGISTRO DEL COMPROBANTE

    // Crea el comprobante correspondiente a una venta
    // registrada o recupera el que ya existe.
    //
    // Debe ejecutarse dentro de la transacción
    // que coordina el registro comercial.
    public ComprobanteVenta registrar(Venta venta) {

        validarIdentificador(venta);

        // Bloquea la venta para impedir la creación
        // simultánea de varios comprobantes.
        Venta ventaBloqueada =
            ventas.buscarPorIdConBloqueo(
                venta.getIdVenta()
            )
            .orElseThrow(() ->
                new EntityNotFoundException(
                    "Venta no encontrada"
                )
            );

        validarVenta(ventaBloqueada);

        Optional<ComprobanteVenta> existente =
            comprobantes.findByVenta_IdVenta(
                ventaBloqueada.getIdVenta()
            );

        // Reutiliza el comprobante previamente
        // registrado sin modificar su numeración.
        if (existente.isPresent()) {

            ComprobanteVenta comprobante =
                existente.get();

            if (comprobante.getEstadoActual()
                    == EstadoComprobante.ANULADO) {

                throw new IllegalStateException(
                    "La venta registrada tiene "
                    + "un comprobante anulado"
                );
            }

            return comprobante;
        }

        String numero = numeracion.generar(
            ventaBloqueada.getIdVenta()
        );

        // Verifica que el número comercial
        // no pertenezca a otra operación.
        if (comprobantes.existsByNumeroComprobante(
                numero)) {

            throw new IllegalStateException(
                "El número de comprobante "
                + "ya se encuentra registrado"
            );
        }

        ComprobanteVenta comprobante =
            new ComprobanteVenta();

        // RELACIÓN COMERCIAL

        comprobante.setVenta(
            ventaBloqueada
        );

        comprobante.setNumeroComprobante(
            numero
        );

        comprobante.setEstadoActual(
            EstadoComprobante.PENDIENTE_GENERACION
        );

        // INFORMACIÓN DEL PDF

        // El archivo todavía no existe, por lo
        // que no se registra una ruta ni una huella.
        comprobante.setRutaArchivoPdf(null);

        comprobante.setHashArchivoPdf(null);

        // CONTROL DE INTENTOS

        comprobante.setCantidadIntentos(0);

        comprobante.setFechaUltimoIntento(null);

        comprobante.setUltimoErrorGeneracion(null);

        comprobante.setFechaGeneracion(null);

        // INFORMACIÓN DE ANULACIÓN

        comprobante.setUsuarioQueAnula(null);

        comprobante.setFechaAnulacion(null);

        comprobante.setMotivoAnulacion(null);

        // Persiste el comprobante y permite que MySQL
        // compruebe sus restricciones de integridad.
        return comprobantes.saveAndFlush(
            comprobante
        );
    }

    // VALIDACIÓN DEL IDENTIFICADOR

    // Comprueba que la venta haya sido persistida
    // antes de registrar su comprobante.
    private void validarIdentificador(Venta venta) {

        if (venta == null
                || venta.getIdVenta() == null
                || venta.getIdVenta() <= 0) {

            throw new IllegalArgumentException(
                "La venta debe estar registrada "
                + "antes de crear el comprobante"
            );
        }
    }

    // VALIDACIÓN COMERCIAL

    // Impide generar nuevos comprobantes para
    // ventas anuladas o comercialmente inválidas.
    private void validarVenta(Venta venta) {

        if (venta.getEstadoActual()
                != EstadoVenta.REGISTRADA) {

            throw new IllegalStateException(
                "Solo las ventas registradas "
                + "pueden generar comprobantes"
            );
        }

        if (venta.getTotalVenta() == null
                || venta.getTotalVenta().signum() <= 0) {

            throw new IllegalStateException(
                "El total de la venta no es válido"
            );
        }

        if (venta.getFechaVenta() == null) {

            throw new IllegalStateException(
                "La venta no tiene una fecha registrada"
            );
        }
    }
}