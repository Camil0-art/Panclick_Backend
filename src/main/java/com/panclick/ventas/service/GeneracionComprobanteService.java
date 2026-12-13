package com.panclick.ventas.service;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.panclick.ventas.dto.DatosComprobante;
import com.panclick.ventas.dto.DatosDocumentoComprobante;

import com.panclick.ventas.model.ComprobanteVenta;
import com.panclick.ventas.model.EstadoComprobante;
import com.panclick.ventas.model.EstadoVenta;
import com.panclick.ventas.model.Venta;

import com.panclick.ventas.repository.ComprobanteVentaRepository;
import com.panclick.ventas.repository.VentaRepository;

// Coordina la generación y los reintentos
// de los comprobantes comerciales de Panclick.
//
// La generación se ejecuta después de confirmar
// la transacción que registró la venta.
//
// Conserva los registros comerciales cuando ocurre
// un error controlado durante la generación del PDF.
@Service
public class GeneracionComprobanteService {

    // CONSTANTES

    private static final Logger LOGGER =
        LoggerFactory.getLogger(
            GeneracionComprobanteService.class
        );

    private static final ZoneId ZONA_HORARIA =
        ZoneId.of("America/Bogota");

    // DEPENDENCIAS

    private final ComprobanteVentaRepository comprobantes;

    private final VentaRepository ventas;

    private final DatosDocumentoComprobanteService datosDocumento;

    private final GeneradorPdfComprobanteService generadorPdf;

    private final AlmacenamientoComprobanteService almacenamiento;

    private final Clock reloj;

    // Permite actualizar las entidades después
    // de adquirir los bloqueos correspondientes.
    @PersistenceContext
    private EntityManager entidades;

    // CONSTRUCTOR

    // Inyecta los servicios necesarios para recuperar,
    // conciliar, generar y almacenar los comprobantes.
    public GeneracionComprobanteService(
            ComprobanteVentaRepository comprobantes,
            VentaRepository ventas,
            DatosDocumentoComprobanteService datosDocumento,
            GeneradorPdfComprobanteService generadorPdf,
            AlmacenamientoComprobanteService almacenamiento,
            Clock reloj) {

        this.comprobantes = comprobantes;
        this.ventas = ventas;
        this.datosDocumento = datosDocumento;
        this.generadorPdf = generadorPdf;
        this.almacenamiento = almacenamiento;
        this.reloj = reloj;
    }

    // GENERACIÓN DEL COMPROBANTE

    // Ejecuta un intento independiente de generación.
    //
    // Debe invocarse mediante el bean administrado
    // por Spring y después de confirmar la venta.
    //
    // La autorización del usuario se realiza antes
    // de invocar este servicio interno.
    @Transactional(
        propagation = Propagation.REQUIRES_NEW,
        isolation = Isolation.READ_COMMITTED
    )
    public DatosComprobante.ResultadoGeneracion generar(
            Long idComprobante) {

        validarIdentificador(idComprobante);

        verificarSincronizacion();

        ComprobanteVenta referencia =
            comprobantes.findById(idComprobante)
                .orElseThrow(() ->
                    new EntityNotFoundException(
                        "Comprobante no encontrado"
                    )
                );

        Long idVenta =
            referencia.getVenta().getIdVenta();

        // Mantiene el orden de bloqueo comercial:
        // primero la venta y después el comprobante.
        Venta venta =
            ventas.buscarPorIdConBloqueo(idVenta)
                .orElseThrow(() ->
                    new EntityNotFoundException(
                        "Venta no encontrada"
                    )
                );

        ComprobanteVenta comprobante =
            comprobantes.buscarPorIdConBloqueo(
                idComprobante
            )
            .orElseThrow(() ->
                new EntityNotFoundException(
                    "Comprobante no encontrado"
                )
            );

        // Recupera el estado actualizado después
        // de adquirir los bloqueos exclusivos.
        actualizarEntidades(
            venta,
            comprobante
        );

        validarEstado(
            venta,
            comprobante
        );

        // Evita generar archivos duplicados cuando
        // otro proceso ya completó la operación.
        if (comprobante.getEstadoActual()
                == EstadoComprobante.GENERADO) {

            return construirResultado(comprobante);
        }

        // Incrementa el contador de intentos.
        registrarIntento(comprobante);

        DatosDocumentoComprobante.Documento documento;

        // CONCILIACIÓN COMERCIAL Y FINANCIERA

        try {

            documento =
                datosDocumento.construir(comprobante);

        } catch (DatosComprobanteInconsistentesException excepcion) {

            registrarError(
                comprobante,
                "No fue posible conciliar los datos "
                + "comerciales y financieros.",
                excepcion
            );

            comprobantes.saveAndFlush(comprobante);

            return construirResultado(comprobante);
        }

        // GENERACIÓN Y ALMACENAMIENTO

        AlmacenamientoComprobanteService.ArchivoAlmacenado
            archivo;

        byte[] pdf;
        try {

            pdf =
                generadorPdf.generar(documento);

            if (pdf == null || pdf.length == 0) {

                throw new IllegalArgumentException(
                    "El PDF generado está vacío"
                );
            }

        } catch (IOException | IllegalArgumentException fallo) {
            registrarError(comprobante, "No fue posible generar el PDF.", fallo);
            comprobantes.saveAndFlush(comprobante);
            return construirResultado(comprobante);
        }

        try {
            // Almacena el PDF y calcula su SHA-256.
            archivo = almacenamiento.guardar(
                idComprobante,
                pdf
            );

        } catch (
            IOException
            | IllegalArgumentException | SecurityException excepcion
        ) {

            registrarError(
                comprobante,
                "No fue posible almacenar el PDF.",
                excepcion
            );

            comprobantes.saveAndFlush(comprobante);

            return construirResultado(comprobante);
        }

        // Coordina la limpieza del archivo cuando
        // la transacción de MySQL se revierte.
        registrarSincronizacion(
            idComprobante,
            archivo
        );

        // CONFIRMACIÓN DE LA GENERACIÓN

        comprobante.setRutaArchivoPdf(
            archivo.rutaRelativa()
        );

        comprobante.setHashArchivoPdf(
            archivo.hashSha256()
        );

        comprobante.setFechaGeneracion(
            fechaActual()
        );

        comprobante.setUltimoErrorGeneracion(null);

        comprobante.setEstadoActual(
            EstadoComprobante.GENERADO
        );

        // Comprueba las restricciones de integridad
        // antes de confirmar la operación.
        comprobantes.saveAndFlush(comprobante);

        return construirResultado(comprobante);
    }

    // ACTUALIZACIÓN DE ENTIDADES

    // Evita utilizar información cargada antes
    // de adquirir los bloqueos exclusivos.
    private void actualizarEntidades(
            Venta venta,
            ComprobanteVenta comprobante) {

        entidades.refresh(
            venta,
            LockModeType.PESSIMISTIC_WRITE
        );

        entidades.refresh(
            comprobante,
            LockModeType.PESSIMISTIC_WRITE
        );
    }

    // VALIDACIÓN DEL ESTADO

    // Impide generar documentos anulados o
    // asociados con ventas que ya no son válidas.
    private void validarEstado(
            Venta venta,
            ComprobanteVenta comprobante) {

        if (venta.getEstadoActual()
                != EstadoVenta.REGISTRADA) {

            throw new IllegalStateException(
                "La venta no se encuentra registrada"
            );
        }

        if (comprobante.getEstadoActual()
                == EstadoComprobante.ANULADO) {

            throw new IllegalStateException(
                "El comprobante se encuentra anulado"
            );
        }

        if (comprobante.getEstadoActual()
                != EstadoComprobante.PENDIENTE_GENERACION

                && comprobante.getEstadoActual()
                    != EstadoComprobante.GENERADO) {

            throw new IllegalStateException(
                "El estado del comprobante no permite "
                + "realizar esta operación"
            );
        }
    }

    // REGISTRO DEL INTENTO

    // Incrementa el contador sin modificar
    // la numeración comercial del comprobante.
    private void registrarIntento(
            ComprobanteVenta comprobante) {

        Integer intentos =
            comprobante.getCantidadIntentos();

        if (intentos == null
                || intentos < 0
                || intentos == Integer.MAX_VALUE) {

            throw new IllegalStateException(
                "El contador de intentos no es válido"
            );
        }

        LocalDateTime ahora = fechaActual();

        if (comprobante.getFechaDeCreacion() == null

                || ahora.isBefore(
                    comprobante.getFechaDeCreacion())) {

            throw new IllegalStateException(
                "La fecha del intento no es válida"
            );
        }

        if (comprobante.getFechaUltimoIntento() != null

                && ahora.isBefore(
                    comprobante.getFechaUltimoIntento())) {

            throw new IllegalStateException(
                "La fecha del intento es anterior "
                + "al último intento registrado"
            );
        }

        comprobante.setCantidadIntentos(
            intentos + 1
        );

        comprobante.setFechaUltimoIntento(ahora);

        comprobante.setUltimoErrorGeneracion(null);
    }

    // REGISTRO DE ERRORES

    // Conserva un mensaje controlado sin exponer
    // rutas privadas, credenciales o datos personales.
    private void registrarError(
            ComprobanteVenta comprobante,
            String mensaje,
            Exception excepcion) {

        comprobante.setEstadoActual(
            EstadoComprobante.PENDIENTE_GENERACION
        );

        comprobante.setRutaArchivoPdf(null);

        comprobante.setHashArchivoPdf(null);

        comprobante.setFechaGeneracion(null);

        comprobante.setUltimoErrorGeneracion(
            mensaje
            + " Se requiere un nuevo intento autorizado."
        );

        LOGGER.warn(
            "Fallo de generación del comprobante {}. Tipo: {}",
            comprobante.getIdComprobante(),
            excepcion.getClass().getSimpleName()
        );
    }

    // VALIDACIÓN TRANSACCIONAL

    // Comprueba que exista una transacción de escritura
    // antes de crear archivos físicos.
    private void verificarSincronizacion() {

        if (!TransactionSynchronizationManager
                .isActualTransactionActive()

                || !TransactionSynchronizationManager
                    .isSynchronizationActive()

                || TransactionSynchronizationManager
                    .isCurrentTransactionReadOnly()) {

            throw new IllegalStateException(
                "La generación requiere una "
                + "transacción de escritura activa"
            );
        }
    }

    // SINCRONIZACIÓN TRANSACCIONAL

    // Coordina el archivo físico con el resultado
    // de la transacción de base de datos.
    private void registrarSincronizacion(
            Long idComprobante,
            AlmacenamientoComprobanteService.ArchivoAlmacenado
                archivo) {

        verificarSincronizacion();

        TransactionSynchronizationManager
            .registerSynchronization(

                new TransactionSynchronization() {

                    // Se ejecuta cuando la transacción
                    // termina de confirmarse o revertirse.
                    @Override
                    public void afterCompletion(int estado) {

                        if (estado == STATUS_ROLLED_BACK) {

                            limpiarArchivo(
                                idComprobante,
                                archivo
                            );

                        } else if (estado == STATUS_UNKNOWN) {

                            // Conserva el archivo cuando
                            // no se conoce el resultado
                            // definitivo de la transacción.
                            LOGGER.error(
                                "Resultado transaccional "
                                + "desconocido para el "
                                + "comprobante {}. "
                                + "Se requiere conciliación.",
                                idComprobante
                            );
                        }
                    }
                }
            );
    }

    // LIMPIEZA POSTERIOR A LA REVERSIÓN

    // Elimina el PDF únicamente cuando MySQL
    // confirmó la reversión de la transacción.
    private void limpiarArchivo(
            Long idComprobante,
            AlmacenamientoComprobanteService.ArchivoAlmacenado
                archivo) {

        try {

            almacenamiento.eliminarNoConfirmado(
                idComprobante,
                archivo
            );

        } catch (
            IOException
            | RuntimeException excepcion
        ) {

            LOGGER.error(
                "No fue posible limpiar el archivo "
                + "no confirmado del comprobante {}. Tipo: {}",
                idComprobante,
                excepcion.getClass().getSimpleName()
            );
        }
    }

    // CONSTRUCCIÓN DEL RESULTADO

    // Devuelve el estado del comprobante sin
    // revelar la ubicación interna del archivo.
    private DatosComprobante.ResultadoGeneracion
            construirResultado(
                ComprobanteVenta comprobante) {

        return new DatosComprobante.ResultadoGeneracion(

            comprobante.getIdComprobante(),

            comprobante.getNumeroComprobante(),

            comprobante.getEstadoActual(),

            comprobante.getCantidadIntentos(),

            comprobante.getFechaGeneracion(),

            comprobante.getEstadoActual()
                == EstadoComprobante.GENERADO
        );
    }

    // FECHA Y HORA

    // Utiliza la zona horaria comercial de Colombia
    // y la precisión de segundos de MySQL.
    private LocalDateTime fechaActual() {

        return LocalDateTime.ofInstant(
            reloj.instant(),
            ZONA_HORARIA
        ).truncatedTo(ChronoUnit.SECONDS);
    }

    // VALIDACIÓN DEL IDENTIFICADOR

    private void validarIdentificador(
            Long idComprobante) {

        if (idComprobante == null
                || idComprobante <= 0) {

            throw new IllegalArgumentException(
                "El identificador del comprobante no es válido"
            );
        }
    }
}
