package com.panclick.pedidos.service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Service;

import org.springframework.transaction.support
    .TransactionSynchronization;

import org.springframework.transaction.support
    .TransactionSynchronizationManager;

import com.panclick.pedidos.model.TipoCotizacionPedido;

import com.panclick.pedidos.dto.DatosCotizacionPedido
    .ContenidoCotizacion;

import com.panclick.pedidos.dto.DatosCotizacionPedido
    .CotizacionEmitida;

import com.panclick.pedidos.dto.DatosCotizacionPedido
    .ReservaCotizacion;

// Gestiona cotizaciones temporales vinculadas
// a un usuario, sesión y operación comercial.
@Service
public class CotizacionSeguraService {

    // CONSTANTES

    // Tiempo máximo durante el cual puede aceptarse
    // una cotización.
    private static final Duration VIGENCIA =
        Duration.ofMinutes(10);

    // Cantidad de bytes aleatorios utilizados
    // para generar identificadores de 256 bits.
    private static final int BYTES_IDENTIFICADOR = 32;

    // Límites técnicos para proteger la memoria del servidor.
    private static final int MAXIMO_COTIZACIONES = 1000;

    private static final int MAXIMO_POR_SESION = 5;

    // Mensaje genérico que evita revelar la existencia
    // de cotizaciones pertenecientes a otros usuarios.
    private static final String MENSAJE_INVALIDO =
        "La cotización no está disponible. "
        + "Solicite una nueva cotización";

    // DEPENDENCIAS

    private final Clock reloj;

    // Generador criptográficamente seguro.
    private final SecureRandom aleatorio =
        new SecureRandom();

    // ALMACENAMIENTO TEMPORAL

    // Las cotizaciones no contienen entidades JPA.
    // Solamente conservan datos comerciales inmutables.
    private final Map<String, RegistroCotizacion>
        cotizaciones = new HashMap<>();

    // CONSTRUCTOR

    // Inyecta el reloj utilizado para controlar
    // la emisión y expiración de las cotizaciones.
    public CotizacionSeguraService(Clock reloj) {

        this.reloj = reloj;
    }

    // GENERACIÓN DE COTIZACIONES

    // Registra una cotización calculada por el backend
    // y la vincula con la sesión autenticada.
    public synchronized CotizacionEmitida emitir(
            Long idUsuario,
            String idSesion,
            ContenidoCotizacion contenido) {

        validarIdentidad(idUsuario, idSesion);

        validarContenido(idUsuario, contenido);

        Instant ahora = reloj.instant();

        eliminarExpiradas(ahora);

        long cantidadSesion = cotizaciones.values()
            .stream()
            .filter(registro ->
                registro.idUsuario.equals(idUsuario)
                && registro.idSesion.equals(idSesion)
            )
            .count();

        // Limita las cotizaciones simultáneas
        // de una misma sesión.
        if (cantidadSesion >= MAXIMO_POR_SESION) {

            throw new IllegalStateException(
                "Se alcanzó el límite de cotizaciones activas"
            );
        }

        // Evita un crecimiento ilimitado
        // del almacenamiento temporal.
        if (cotizaciones.size() >= MAXIMO_COTIZACIONES) {

            throw new IllegalStateException(
                "El servicio de cotizaciones está ocupado"
            );
        }

        String identificador;

        // Genera un identificador único y no predecible.
        do {

            identificador = generarIdentificador();

        } while (
            cotizaciones.containsKey(identificador)
        );

        Instant expiracion = ahora.plus(VIGENCIA);

        RegistroCotizacion registro =
            new RegistroCotizacion(
                idUsuario,
                idSesion,
                contenido,
                expiracion
            );

        cotizaciones.put(
            identificador,
            registro
        );

        return new CotizacionEmitida(
            identificador,
            ahora,
            expiracion,
            contenido
        );
    }

    // RESERVA DE COTIZACIONES

    // Reserva una cotización para una única operación
    // de confirmación dentro de una transacción activa.
    public ReservaCotizacion reservar(
            String identificador,
            Long idUsuario,
            String idSesion,
            TipoCotizacionPedido tipo,
            Long idPedido) {

        // La reserva debe estar asociada con una
        // transacción real de escritura.
        if (!TransactionSynchronizationManager
                .isActualTransactionActive()
                || !TransactionSynchronizationManager
                    .isSynchronizationActive()
                || TransactionSynchronizationManager
                    .isCurrentTransactionReadOnly()) {

            throw new IllegalStateException(
                "La confirmación requiere una transacción activa"
            );
        }

        ReservaCotizacion reserva;

        synchronized (this) {

            reserva = reservarInternamente(
                identificador,
                idUsuario,
                idSesion,
                tipo,
                idPedido
            );
        }

        try {

            // Coordina el consumo de la cotización
            // con el resultado definitivo de MySQL.
            TransactionSynchronizationManager
                .registerSynchronization(
                    new TransactionSynchronization() {

                        @Override
                        public void afterCompletion(
                                int estado) {

                            finalizarReserva(
                                reserva,
                                estado
                            );
                        }
                    }
                );

        } catch (RuntimeException excepcion) {

            // Si no se puede registrar la sincronización,
            // libera la reserva antes de propagar el error.
            finalizarReserva(
                reserva,
                TransactionSynchronization.STATUS_ROLLED_BACK
            );

            throw excepcion;
        }

        return reserva;
    }

    // Comprueba la identidad y reserva la cotización
    // de forma atómica para evitar confirmaciones simultáneas.
    private ReservaCotizacion reservarInternamente(
            String identificador,
            Long idUsuario,
            String idSesion,
            TipoCotizacionPedido tipo,
            Long idPedido) {

        validarIdentidad(idUsuario, idSesion);

        validarIdentificador(identificador);

        Instant ahora = reloj.instant();

        eliminarExpiradas(ahora);

        RegistroCotizacion registro =
            cotizaciones.get(identificador);

        if (registro == null
                || !registro.idUsuario.equals(idUsuario)
                || !registro.idSesion.equals(idSesion)
                || registro.contenido.tipo() != tipo
                || !Objects.equals(
                    registro.contenido.idPedido(),
                    idPedido
                )
                || registro.identificadorReserva != null
                || !ahora.isBefore(registro.expiracion)) {

            throw new CotizacionPedidoInvalidaException(
                MENSAJE_INVALIDO
            );
        }

        String identificadorReserva =
            generarIdentificador();

        registro.identificadorReserva =
            identificadorReserva;

        return new ReservaCotizacion(
            identificador,
            identificadorReserva,
            registro.contenido
        );
    }

    // INVALIDACIÓN

    // Invalida una cotización reservada cuando cambian
    // las condiciones comerciales o de entrega.
    public synchronized void invalidar(
            ReservaCotizacion reserva) {

        if (reserva == null) {

            throw new IllegalArgumentException(
                "La reserva es obligatoria"
            );
        }

        RegistroCotizacion registro =
            cotizaciones.get(
                reserva.identificadorCotizacion()
            );

        if (registro != null
                && Objects.equals(
                    registro.identificadorReserva,
                    reserva.identificadorReserva()
                )) {

            // La cotización no volverá a estar disponible,
            // aunque la transacción sea revertida.
            cotizaciones.remove(
                reserva.identificadorCotizacion()
            );
        }
    }

    // Invalida las cotizaciones asociadas a una sesión
    // cuando se produce su cierre o revocación.
    public synchronized void invalidarSesion(
            Long idUsuario,
            String idSesion) {

        validarIdentidad(idUsuario, idSesion);

        cotizaciones.entrySet().removeIf(entrada -> {

            RegistroCotizacion registro =
                entrada.getValue();

            return registro.idUsuario.equals(idUsuario)
                && registro.idSesion.equals(idSesion);
        });
    }

    // Invalida todas las cotizaciones de un usuario
    // cuando cambia su contraseña, rol o estado de cuenta.
    public synchronized void invalidarUsuario(
            Long idUsuario) {

        if (idUsuario == null || idUsuario <= 0) {

            throw new IllegalArgumentException(
                "El usuario es inválido"
            );
        }

        cotizaciones.entrySet().removeIf(entrada ->
            entrada.getValue()
                .idUsuario.equals(idUsuario)
        );
    }

    // FINALIZACIÓN TRANSACCIONAL

    // Consume o libera una cotización según
    // el resultado de la transacción de confirmación.
    private synchronized void finalizarReserva(
            ReservaCotizacion reserva,
            int estadoTransaccion) {

        RegistroCotizacion registro =
            cotizaciones.get(
                reserva.identificadorCotizacion()
            );

        if (registro == null
                || !Objects.equals(
                    registro.identificadorReserva,
                    reserva.identificadorReserva()
                )) {

            return;
        }

        // Una confirmación exitosa consume definitivamente
        // la cotización utilizada.
        if (estadoTransaccion ==
                TransactionSynchronization.STATUS_COMMITTED) {

            cotizaciones.remove(
                reserva.identificadorCotizacion()
            );

            return;
        }

        // Una reversión confirmada permite reutilizar
        // la cotización si todavía no ha expirado.
        if (estadoTransaccion ==
                TransactionSynchronization.STATUS_ROLLED_BACK
                && reloj.instant()
                    .isBefore(registro.expiracion)) {

            registro.identificadorReserva = null;

            return;
        }

        // Ante una expiración o resultado desconocido,
        // se elimina la cotización por seguridad.
        cotizaciones.remove(
            reserva.identificadorCotizacion()
        );
    }

    // LIMPIEZA

    // Elimina cotizaciones expiradas que no se encuentran
    // participando en una confirmación transaccional.
    private void eliminarExpiradas(Instant ahora) {

        cotizaciones.entrySet().removeIf(entrada -> {

            RegistroCotizacion registro =
                entrada.getValue();

            return registro.identificadorReserva == null
                && !ahora.isBefore(
                    registro.expiracion
                );
        });
    }

    // GENERACIÓN DE IDENTIFICADORES

    // Genera 256 bits aleatorios y los representa
    // mediante Base64 compatible con URLs.
    private String generarIdentificador() {

        byte[] bytes =
            new byte[BYTES_IDENTIFICADOR];

        aleatorio.nextBytes(bytes);

        return Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(bytes);
    }

    // VALIDACIONES

    // Comprueba que exista una identidad de usuario
    // y una sesión autenticada válida.
    private void validarIdentidad(
            Long idUsuario,
            String idSesion) {

        if (idUsuario == null
                || idUsuario <= 0
                || idSesion == null
                || idSesion.isBlank()) {

            throw new IllegalArgumentException(
                "La identidad de la cotización es inválida"
            );
        }
    }

    // Comprueba el formato del identificador
    // generado por el servidor.
    private void validarIdentificador(
            String identificador) {

        if (identificador == null
                || !identificador.matches(
                    "[A-Za-z0-9_-]{43}"
                )) {

            throw new CotizacionPedidoInvalidaException(
                MENSAJE_INVALIDO
            );
        }
    }

    // Valida la coherencia de la operación comercial
    // antes de almacenar su cotización.
    private void validarContenido(
            Long idUsuario,
            ContenidoCotizacion contenido) {

        if (contenido == null
                || contenido.tipo() == null
                || !Objects.equals(
                    idUsuario,
                    contenido.idUsuario()
                )
                || contenido.entrega() == null
                || contenido.resultadoComercial() == null
                || contenido.cantidades().isEmpty()) {

            throw new IllegalArgumentException(
                "El contenido de la cotización es inválido"
            );
        }

        for (var entrada :
                contenido.cantidades().entrySet()) {

            if (entrada.getKey() <= 0
                    || entrada.getValue() <= 0) {

                throw new IllegalArgumentException(
                    "Las cantidades son inválidas"
                );
            }
        }

        // Una cotización de creación debe estar
        // vinculada a un carrito existente.
        if (contenido.tipo() ==
                TipoCotizacionPedido.CREACION) {

            if (contenido.idCarrito() == null
                    || contenido.idCarrito() <= 0
                    || contenido.idPedido() != null
                    || !contenido
                        .identificadoresDetallesHistoricos()
                        .isEmpty()) {

                throw new IllegalArgumentException(
                    "La cotización de creación es inválida"
                );
            }
        }

        // Una cotización de modificación debe estar
        // vinculada al pedido que se pretende modificar.
        if (contenido.tipo() ==
                TipoCotizacionPedido.MODIFICACION) {

            if (contenido.idPedido() == null
                    || contenido.idPedido() <= 0) {

                throw new IllegalArgumentException(
                    "La cotización de modificación es inválida"
                );
            }
        }
    }

    // REGISTRO INTERNO

    // Conserva la identidad, vigencia y estado temporal
    // de una cotización almacenada en el servidor.
    private static final class RegistroCotizacion {

        private final Long idUsuario;

        private final String idSesion;

        private final ContenidoCotizacion contenido;

        private final Instant expiracion;

        private String identificadorReserva;

        // CONSTRUCTOR

        private RegistroCotizacion(
                Long idUsuario,
                String idSesion,
                ContenidoCotizacion contenido,
                Instant expiracion) {

            this.idUsuario = idUsuario;
            this.idSesion = idSesion;
            this.contenido = contenido;
            this.expiracion = expiracion;
        }
    }
}