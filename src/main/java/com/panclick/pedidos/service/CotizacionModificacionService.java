package com.panclick.pedidos.service;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.panclick.pedidos.dto.DatosModificacionPedido.*;
import com.panclick.pedidos.dto.DatosComercialesPedido.ResultadoComercial;

// Administra las cotizaciones temporales correspondientes
// a modificaciones de pedidos.
//
// DC07: utiliza identificadores seguros, vigencia limitada
// y control transaccional de aceptación.
//
// DC13: distingue al usuario que propone la modificación
// del cliente autorizado para aceptarla.
@Service
public class CotizacionModificacionService {

    // CONSTANTES

    private static final Duration VIGENCIA =
        Duration.ofMinutes(10);

    private static final int MAXIMO_PROPUESTAS = 1000;

    private static final int MAXIMO_POR_PEDIDO = 5;

    private static final String MENSAJE_INVALIDO =
        "La propuesta no está disponible. "
        + "Solicite una nueva cotización";

    // DEPENDENCIAS

    private final Clock reloj;

    private final SecureRandom aleatorio =
        new SecureRandom();

    // ALMACENAMIENTO TEMPORAL

    // Conserva las propuestas en memoria sin almacenar
    // entidades JPA ni modificar la base de datos.
    private final Map<String, RegistroPropuesta> propuestas =
        new HashMap<>();

    // CONSTRUCTOR

    public CotizacionModificacionService(Clock reloj) {

        this.reloj = reloj;
    }

    // CONTENIDO DE LA PROPUESTA

    // Conserva las condiciones originales calculadas
    // por el servidor y la identidad de sus participantes.
    public record Contenido(

        Long idPedido,

        Long idCliente,

        Long idProponente,

        String rolProponente,

        Solicitud solicitud,

        String huellaPedido,

        BigDecimal totalAnterior,

        BigDecimal saldoPendiente,

        BigDecimal excedentePorDevolver,

        ResultadoComercial comercial

    ) {
    }

    // RESERVA TRANSACCIONAL

    // Representa una propuesta reservada exclusivamente
    // para una operación de aceptación.
    public record Reserva(

        String identificador,

        String identificadorReserva,

        Contenido contenido

    ) {
    }

    // EMISIÓN DE PROPUESTAS

    // Registra una propuesta calculada por el backend.
    // No modifica inventario, pedidos ni pagos.
    public synchronized Cotizacion emitir(
            Contenido contenido,
            String idSesionProponente) {

        validarContenido(contenido);

        validarSesion(idSesionProponente);

        eliminarExpiradas();

        if (propuestas.size() >= MAXIMO_PROPUESTAS) {

            throw new IllegalStateException(
                "Se alcanzó el límite de propuestas activas"
            );
        }

        long cantidadPedido = propuestas.values()
            .stream()
            .filter(registro ->
                registro.contenido.idPedido()
                    .equals(contenido.idPedido())
            )
            .count();

        if (cantidadPedido >= MAXIMO_POR_PEDIDO) {

            throw new IllegalStateException(
                "El pedido alcanzó el límite "
                + "de propuestas activas"
            );
        }

        // Copia las colecciones de entrada para evitar
        // modificaciones posteriores de la solicitud.
        Solicitud solicitudSegura = new Solicitud(

            List.copyOf(
                contenido.solicitud().existentes()
            ),

            List.copyOf(
                contenido.solicitud().adicionales()
            ),

            contenido.solicitud().motivo()
        );

        Contenido contenidoSeguro = new Contenido(

            contenido.idPedido(),

            contenido.idCliente(),

            contenido.idProponente(),

            contenido.rolProponente(),

            solicitudSegura,

            contenido.huellaPedido(),

            contenido.totalAnterior(),

            contenido.saldoPendiente(),

            contenido.excedentePorDevolver(),

            contenido.comercial()
        );

        String identificador;

        do {

            identificador = generarIdentificador();

        } while (propuestas.containsKey(identificador));

        Instant expiracion =
            reloj.instant().plus(VIGENCIA);

        RegistroPropuesta registro =
            new RegistroPropuesta(
                contenidoSeguro,
                idSesionProponente,
                expiracion
            );

        // Si el cliente creó directamente la propuesta,
        // queda vinculada con su sesión actual.
        if ("CLIENTE".equals(
                contenidoSeguro.rolProponente())) {

            registro.idSesionCliente =
                idSesionProponente;
        }

        propuestas.put(
            identificador,
            registro
        );

        return construirCotizacion(
            identificador,
            registro
        );
    }

    // CONSULTA DE PROPUESTAS

    // Permite al cliente consultar las propuestas
    // correspondientes exclusivamente a su pedido.
    //
    // Las propuestas creadas por el personal se vinculan
    // con la sesión del cliente cuando este las consulta.
    public synchronized List<Cotizacion> consultar(
            Long idPedido,
            Long idCliente,
            String idSesionCliente) {

        validarSesion(idSesionCliente);

        eliminarExpiradas();

        return propuestas.entrySet()
            .stream()

            .filter(entrada -> {

                RegistroPropuesta registro =
                    entrada.getValue();

                return Objects.equals(
                            registro.contenido.idPedido(),
                            idPedido
                        )

                    && Objects.equals(
                            registro.contenido.idCliente(),
                            idCliente
                        )

                    && registro.identificadorReserva == null

                    && (registro.idSesionCliente == null
                        || registro.idSesionCliente.equals(
                            idSesionCliente
                        ));
            })

            .map(entrada -> {

                RegistroPropuesta registro =
                    entrada.getValue();

                registro.idSesionCliente =
                    idSesionCliente;

                return construirCotizacion(
                    entrada.getKey(),
                    registro
                );
            })

            .toList();
    }

    // RESERVA PARA ACEPTACIÓN

    // Reserva una propuesta dentro de la transacción
    // encargada de modificar el pedido.
    //
    // La propuesta solamente se consume definitivamente
    // cuando la transacción finaliza correctamente.
    public Reserva reservar(
            String identificador,
            Long idPedido,
            Long idCliente,
            String idSesionCliente) {

        if (!TransactionSynchronizationManager
                .isActualTransactionActive()

                || !TransactionSynchronizationManager
                    .isSynchronizationActive()

                || TransactionSynchronizationManager
                    .isCurrentTransactionReadOnly()) {

            throw new IllegalStateException(
                "La aceptación requiere "
                + "una transacción de escritura"
            );
        }

        Reserva reserva = reservarInternamente(

            identificador,

            idPedido,

            idCliente,

            idSesionCliente
        );

        try {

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

            finalizarReserva(

                reserva,

                TransactionSynchronization
                    .STATUS_ROLLED_BACK
            );

            throw excepcion;
        }

        return reserva;
    }

    // RESERVA INTERNA

    // Ejecuta la validación y reserva de manera atómica
    // para impedir aceptaciones simultáneas.
    private synchronized Reserva reservarInternamente(
            String identificador,
            Long idPedido,
            Long idCliente,
            String idSesionCliente) {

        RegistroPropuesta registro =
            recuperarAutorizada(

                identificador,

                idPedido,

                idCliente,

                idSesionCliente
            );

        if (registro.identificadorReserva != null) {

            throw new CotizacionPedidoInvalidaException(
                MENSAJE_INVALIDO
            );
        }

        String identificadorReserva =
            generarIdentificador();

        registro.identificadorReserva =
            identificadorReserva;

        return new Reserva(

            identificador,

            identificadorReserva,

            registro.contenido
        );
    }

    // RECHAZO DE PROPUESTAS

    // Elimina una propuesta rechazada sin alterar
    // las condiciones originales del pedido.
    public synchronized void rechazar(
            String identificador,
            Long idPedido,
            Long idCliente,
            String idSesionCliente) {

        RegistroPropuesta registro =
            recuperarAutorizada(

                identificador,

                idPedido,

                idCliente,

                idSesionCliente
            );

        if (registro.identificadorReserva != null) {

            throw new CotizacionPedidoInvalidaException(
                MENSAJE_INVALIDO
            );
        }

        propuestas.remove(identificador);
    }

    // INVALIDACIÓN DE PROPUESTAS

    // Invalida una propuesta cuando las condiciones
    // originales ya no coinciden con las actuales.
    public synchronized void invalidar(
            Reserva reserva) {

        if (reserva == null) {
            return;
        }

        RegistroPropuesta registro =
            propuestas.get(
                reserva.identificador()
            );

        if (registro != null

                && Objects.equals(

                    registro.identificadorReserva,

                    reserva.identificadorReserva()
                )) {

            propuestas.remove(
                reserva.identificador()
            );
        }
    }

    // INVALIDACIÓN POR PEDIDO

    // Elimina propuestas anteriores cuando el pedido
    // cambia de manera definitiva.
    public synchronized void invalidarPedido(
            Long idPedido) {

        propuestas.entrySet().removeIf(entrada ->

            Objects.equals(

                entrada.getValue()
                    .contenido.idPedido(),

                idPedido
            )
        );
    }

    // INVALIDACIÓN POR USUARIO

    // Permite integrar la revocación de propuestas
    // con cambios de contraseña, rol o estado de cuenta.
    public synchronized void invalidarUsuario(
            Long idUsuario) {

        propuestas.entrySet().removeIf(entrada -> {

            Contenido contenido =
                entrada.getValue().contenido;

            return Objects.equals(
                        contenido.idCliente(),
                        idUsuario
                    )

                || Objects.equals(
                        contenido.idProponente(),
                        idUsuario
                    );
        });
    }

    // INVALIDACIÓN POR SESIÓN

    // Elimina las propuestas vinculadas con sesiones
    // que han sido cerradas o revocadas.
    public synchronized void invalidarSesion(
            Long idUsuario,
            String idSesion) {

        propuestas.entrySet().removeIf(entrada -> {

            RegistroPropuesta registro =
                entrada.getValue();

            boolean sesionProponente =

                Objects.equals(

                    registro.contenido.idProponente(),

                    idUsuario
                )

                && Objects.equals(

                    registro.idSesionProponente,

                    idSesion
                );

            boolean sesionCliente =

                Objects.equals(

                    registro.contenido.idCliente(),

                    idUsuario
                )

                && Objects.equals(

                    registro.idSesionCliente,

                    idSesion
                );

            return sesionProponente || sesionCliente;
        });
    }

    // FINALIZACIÓN TRANSACCIONAL

    // Consume la propuesta después de una confirmación
    // exitosa o libera su reserva si ocurre un rollback.
    private synchronized void finalizarReserva(
            Reserva reserva,
            int estado) {

        RegistroPropuesta registro =
            propuestas.get(
                reserva.identificador()
            );

        if (registro == null

                || !Objects.equals(

                    registro.identificadorReserva,

                    reserva.identificadorReserva()
                )) {

            return;
        }

        if (estado ==
                TransactionSynchronization
                    .STATUS_COMMITTED) {

            // Una modificación confirmada invalida
            // las demás propuestas del mismo pedido.
            invalidarPedido(
                registro.contenido.idPedido()
            );

            return;
        }

        if (estado ==
                TransactionSynchronization
                    .STATUS_ROLLED_BACK

                && reloj.instant()
                    .isBefore(registro.expiracion)) {

            registro.identificadorReserva = null;

            return;
        }

        propuestas.remove(
            reserva.identificador()
        );
    }

    // RECUPERACIÓN AUTORIZADA

    // Comprueba que la propuesta pertenezca al pedido,
    // al cliente y a la sesión correspondiente.
    private RegistroPropuesta recuperarAutorizada(
            String identificador,
            Long idPedido,
            Long idCliente,
            String idSesionCliente) {

        validarSesion(idSesionCliente);

        eliminarExpiradas();

        if (identificador == null

                || !identificador.matches(
                    "[A-Za-z0-9_-]{43}"
                )) {

            throw new CotizacionPedidoInvalidaException(
                MENSAJE_INVALIDO
            );
        }

        RegistroPropuesta registro =
            propuestas.get(identificador);

        if (registro == null

                || !Objects.equals(

                    registro.contenido.idPedido(),

                    idPedido
                )

                || !Objects.equals(

                    registro.contenido.idCliente(),

                    idCliente
                )

                || !Objects.equals(

                    registro.idSesionCliente,

                    idSesionCliente
                )

                || !reloj.instant()
                    .isBefore(registro.expiracion)) {

            throw new CotizacionPedidoInvalidaException(
                MENSAJE_INVALIDO
            );
        }

        return registro;
    }

    // CONSTRUCCIÓN DE RESPUESTAS

    // Transforma la información interna en el contrato
    // que será enviado al frontend.
    private Cotizacion construirCotizacion(
            String identificador,
            RegistroPropuesta registro) {

        Contenido contenido =
            registro.contenido;

        BigDecimal totalNuevo =
            contenido.comercial().totalOperacion();

        return new Cotizacion(

            identificador,

            contenido.idPedido(),

            contenido.idProponente(),

            contenido.rolProponente(),

            contenido.solicitud().motivo(),

            contenido.totalAnterior(),

            totalNuevo,

            totalNuevo.subtract(
                contenido.totalAnterior()
            ),

            contenido.saldoPendiente(),

            contenido.excedentePorDevolver(),

            contenido.comercial(),

            registro.expiracion,

            EstadoPropuesta.PENDIENTE_ACEPTACION
        );
    }

    // VALIDACIONES

    private void validarContenido(
            Contenido contenido) {

        if (contenido == null

                || contenido.idPedido() == null

                || contenido.idPedido() <= 0

                || contenido.idCliente() == null

                || contenido.idCliente() <= 0

                || contenido.idProponente() == null

                || contenido.idProponente() <= 0

                || contenido.rolProponente() == null

                || contenido.solicitud() == null

                || contenido.solicitud()
                    .existentes() == null

                || contenido.solicitud()
                    .adicionales() == null

                || contenido.solicitud()
                    .motivo() == null

                || contenido.solicitud()
                    .motivo().isBlank()

                || contenido.solicitud()
                    .motivo().length() > 500

                || contenido.huellaPedido() == null

                || contenido.huellaPedido().isBlank()

                || contenido.totalAnterior() == null

                || contenido.totalAnterior().signum() <= 0

                || contenido.saldoPendiente() == null

                || contenido.saldoPendiente().signum() < 0

                || contenido.excedentePorDevolver() == null

                || contenido.excedentePorDevolver()
                    .signum() < 0

                || contenido.comercial() == null

                || contenido.comercial()
                    .totalOperacion() == null

                || contenido.comercial()
                    .totalOperacion().signum() <= 0) {

            throw new IllegalArgumentException(
                "El contenido de la propuesta es inválido"
            );
        }

        String rol = contenido.rolProponente();

        if (!List.of(

                "ADMINISTRADOR",

                "VENDEDOR",

                "CLIENTE"

            ).contains(rol)) {

            throw new IllegalArgumentException(
                "El rol del proponente no es válido"
            );
        }

        if ("CLIENTE".equals(rol)

                && !Objects.equals(

                    contenido.idCliente(),

                    contenido.idProponente()
                )) {

            throw new IllegalArgumentException(
                "El cliente solamente puede "
                + "proponer cambios sobre sus pedidos"
            );
        }
    }

    // Comprueba que exista una sesión autenticada.
    private void validarSesion(
            String idSesion) {

        if (idSesion == null
                || idSesion.isBlank()) {

            throw new IllegalArgumentException(
                "La sesión es obligatoria"
            );
        }
    }

    // LIMPIEZA DE PROPUESTAS

    // Elimina propuestas expiradas que no participan
    // actualmente en una transacción.
    private void eliminarExpiradas() {

        Instant ahora = reloj.instant();

        propuestas.entrySet().removeIf(entrada -> {

            RegistroPropuesta registro =
                entrada.getValue();

            return registro.identificadorReserva == null

                && !ahora.isBefore(
                    registro.expiracion
                );
        });
    }

    // GENERACIÓN DE IDENTIFICADORES

    // Genera identificadores aleatorios de 256 bits
    // mediante un generador criptográficamente seguro.
    private String generarIdentificador() {

        byte[] bytes = new byte[32];

        aleatorio.nextBytes(bytes);

        return Base64.getUrlEncoder()

            .withoutPadding()

            .encodeToString(bytes);
    }

    // REGISTRO INTERNO

    // Conserva las condiciones y participantes
    // asociados con una propuesta temporal.
    private static final class RegistroPropuesta {

        private final Contenido contenido;

        private final String idSesionProponente;

        private final Instant expiracion;

        private String idSesionCliente;

        private String identificadorReserva;

        // CONSTRUCTOR

        private RegistroPropuesta(
                Contenido contenido,
                String idSesionProponente,
                Instant expiracion) {

            this.contenido = contenido;

            this.idSesionProponente =
                idSesionProponente;

            this.expiracion = expiracion;
        }
    }
}