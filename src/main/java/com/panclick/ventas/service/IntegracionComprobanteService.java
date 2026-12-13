package com.panclick.ventas.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.panclick.ventas.model.ComprobanteVenta;
import com.panclick.ventas.model.EstadoComprobante;
import com.panclick.ventas.model.Venta;

// Integra el registro comercial de las ventas
// con la generación automática de comprobantes.
//
// Conserva la independencia entre la transacción
// comercial y la generación del archivo PDF.
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class IntegracionComprobanteService {

    // CONSTANTES

    private static final Logger LOGGER =
        LoggerFactory.getLogger(
            IntegracionComprobanteService.class
        );

    // DEPENDENCIAS

    private final RegistroComprobanteService registro;

    private final GeneracionComprobanteService generacion;

    // CONSTRUCTOR

    // Inyecta los servicios existentes encargados
    // del registro y la generación de comprobantes.
    public IntegracionComprobanteService(
            RegistroComprobanteService registro,
            GeneracionComprobanteService generacion) {

        this.registro = registro;
        this.generacion = generacion;
    }

    // INTEGRACIÓN COMERCIAL

    // Registra el comprobante dentro de la misma
    // transacción que registra la venta.
    //
    // La generación del PDF solamente se ejecuta
    // después de confirmar dicha transacción.
    public ComprobanteVenta registrarYProgramar(
            Venta venta) {

        verificarTransaccion();

        // Crea el comprobante pendiente o recupera
        // el comprobante previamente registrado.
        ComprobanteVenta comprobante =
            registro.registrar(venta);

        // Programa la generación únicamente cuando
        // el documento todavía está pendiente.
        if (comprobante.getEstadoActual()
                == EstadoComprobante.PENDIENTE_GENERACION) {

            programarGeneracion(
                comprobante.getIdComprobante()
            );
        }

        return comprobante;
    }

    // VALIDACIÓN TRANSACCIONAL

    // Impide registrar comprobantes fuera de una
    // transacción comercial activa de escritura.
    private void verificarTransaccion() {

        if (!TransactionSynchronizationManager
                .isActualTransactionActive()

                || !TransactionSynchronizationManager
                    .isSynchronizationActive()

                || TransactionSynchronizationManager
                    .isCurrentTransactionReadOnly()) {

            throw new IllegalStateException(
                "El comprobante requiere una "
                + "transacción comercial activa"
            );
        }
    }

    // GENERACIÓN POSTERIOR AL COMMIT

    // Registra una acción que Spring ejecutará
    // únicamente después de confirmar la transacción.
    //
    // Conserva solamente el identificador para
    // evitar reutilizar entidades de una transacción
    // que ya ha finalizado.
    private void programarGeneracion(
            Long idComprobante) {

        if (idComprobante == null
                || idComprobante <= 0) {

            throw new IllegalArgumentException(
                "El identificador del comprobante "
                + "no es válido"
            );
        }

        TransactionSynchronizationManager
            .registerSynchronization(

                new TransactionSynchronization() {

                    @Override
                    public void afterCommit() {

                        generarComprobante(
                            idComprobante
                        );
                    }
                }
            );
    }

    // EJECUCIÓN INDEPENDIENTE

    // Utiliza el servicio existente, que ejecuta
    // la generación mediante REQUIRES_NEW.
    //
    // Un error posterior al COMMIT no debe
    // presentarse como un fallo del registro
    // comercial que ya fue confirmado.
    private void generarComprobante(
            Long idComprobante) {

        try {

            var resultado =
                generacion.generar(
                    idComprobante
                );

            if (resultado.generado()) {

                LOGGER.info(
                    "Comprobante {} generado correctamente",
                    idComprobante
                );

            } else {

                LOGGER.warn(
                    "Comprobante {} pendiente de generación",
                    idComprobante
                );
            }

        } catch (RuntimeException excepcion) {

            // No modifica ni elimina la venta.
            //
            // El comprobante permanece disponible
            // para revisión y reintento administrativo.
            LOGGER.warn(
                "No fue posible completar la generación "
                + "del comprobante {}. Tipo de error: {}",
                idComprobante,
                excepcion.getClass().getSimpleName()
            );
        }
    }
}