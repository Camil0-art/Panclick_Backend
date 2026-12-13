package com.panclick.ventas.service;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.pedidos.model.Pedido;
import com.panclick.pedidos.model.EstadoPedido;

import com.panclick.ventas.dto.DatosPago;
import com.panclick.ventas.model.Pago;
import com.panclick.ventas.model.EstadoPago;
import com.panclick.ventas.model.EstadoRegistroPago;
import com.panclick.ventas.model.EstadoDevolucion;
import com.panclick.ventas.repository.PagoRepository;
import com.panclick.ventas.repository.DevolucionRepository;

// Centraliza los cálculos financieros de los pedidos.
// Permite conocer los pagos, devoluciones, saldos
// pendientes y excedentes económicos.
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class SaldoPedidoService {

    // DEPENDENCIAS

    private final PagoRepository pagos;
    private final DevolucionRepository devoluciones;

    private static final BigDecimal CERO =
        new BigDecimal("0.00");

    // CONSTRUCTOR

    // Inyecta los repositorios necesarios para consultar
    // los movimientos financieros de un pedido.
    public SaldoPedidoService(
            PagoRepository pagos,
            DevolucionRepository devoluciones) {

        this.pagos = pagos;
        this.devoluciones = devoluciones;
    }

    // CÁLCULO DEL SALDO

    // Calcula la situación financiera actual del pedido.
    // Debe ejecutarse dentro de una transacción existente.
    public DatosPago.Saldo calcular(Pedido pedido) {

        if (pedido == null || pedido.getIdPedido() == null) {
            throw new IllegalArgumentException(
                "El pedido no es válido"
            );
        }

        Long idPedido = pedido.getIdPedido();

        BigDecimal totalPedido = pedido.getTotalPedido();

        if (totalPedido == null || totalPedido.signum() <= 0) {
            throw new IllegalStateException(
                "El pedido no tiene un total válido"
            );
        }

        // Consulta los registros de pago del pedido.
        List<Pago> registros =
            pagos.findByPedido_IdPedido(idPedido);

        // Los pagos pendientes todavía no representan
        // dinero efectivamente confirmado.
        BigDecimal pagosPendientes = sumarPagos(
            registros,
            EstadoRegistroPago.PENDIENTE_CONFIRMACION
        );

        // Únicamente los pagos confirmados forman parte
        // del dinero recibido por el negocio.
        BigDecimal pagosConfirmados = sumarPagos(
            registros,
            EstadoRegistroPago.CONFIRMADO
        );

        // Consulta las devoluciones efectivamente realizadas.
        BigDecimal devolucionesRealizadas = normalizar(
            devoluciones.sumarPorPedidoYEstado(
                idPedido,
                EstadoDevolucion.REALIZADA
            )
        );

        // Consulta las obligaciones de devolución pendientes.
        BigDecimal devolucionesPendientes = normalizar(
            devoluciones.sumarPorPedidoYEstado(
                idPedido,
                EstadoDevolucion.PENDIENTE
            )
        );

        // Calcula el dinero que permanece en el negocio.
        BigDecimal valorNetoRecibido =
            pagosConfirmados.subtract(
                devolucionesRealizadas
            );

        // Impide aceptar inconsistencias financieras.
        if (valorNetoRecibido.signum() < 0) {
            throw new IllegalStateException(
                "Las devoluciones superan los pagos confirmados"
            );
        }

        if (devolucionesPendientes.compareTo(
                valorNetoRecibido) > 0) {

            throw new IllegalStateException(
                "Las devoluciones pendientes superan "
                + "el dinero disponible"
            );
        }

        boolean cancelado =
            pedido.getEstadoActual() == EstadoPedido.CANCELADO;

        // Un pedido cancelado no genera una obligación
        // de pago adicional para el cliente.
        BigDecimal saldoPendiente = cancelado
            ? CERO
            : totalPedido.subtract(valorNetoRecibido)
                .max(CERO);

        // En pedidos cancelados debe devolverse
        // todo el dinero que todavía conserva el negocio.
        BigDecimal excedentePorDevolver = cancelado
            ? valorNetoRecibido
            : valorNetoRecibido.subtract(totalPedido)
                .max(CERO);

        EstadoPago estadoPago = determinarEstado(
            cancelado,
            totalPedido,
            pagosConfirmados,
            valorNetoRecibido,
            devolucionesPendientes
        );

        return new DatosPago.Saldo(
            idPedido,
            totalPedido,
            pagosPendientes,
            pagosConfirmados,
            devolucionesRealizadas,
            devolucionesPendientes,
            valorNetoRecibido,
            saldoPendiente,
            excedentePorDevolver,
            estadoPago
        );
    }

    // ACTUALIZACIÓN DEL ESTADO FINANCIERO

    // Actualiza el estado de pago de un pedido administrado
    // por JPA dentro de una transacción de escritura.
    //
    // El servicio que invoca este método debe haber
    // obtenido previamente el bloqueo exclusivo del pedido.
    public DatosPago.Saldo actualizarEstado(Pedido pedido) {

        DatosPago.Saldo saldo = calcular(pedido);

        pedido.setEstadoPago(saldo.estadoPago());

        return saldo;
    }

    // VALIDACIÓN PARA INICIAR PREPARACIÓN

    // Comprueba que existe dinero efectivamente recibido.
    public boolean tieneAbonoConfirmado(Pedido pedido) {

        DatosPago.Saldo saldo = calcular(pedido);

        return saldo.valorNetoRecibido().signum() > 0;
    }

    // VALIDACIÓN PARA COMPLETAR LA ENTREGA

    // Comprueba que el pedido está completamente pagado
    // y no tiene obligaciones económicas pendientes.
    public boolean permiteEntrega(Pedido pedido) {

        DatosPago.Saldo saldo = calcular(pedido);

        return pedido.getEstadoActual() != EstadoPedido.CANCELADO
            && saldo.estadoPago() == EstadoPago.PAGADO
            && saldo.saldoPendiente().signum() == 0
            && saldo.excedentePorDevolver().signum() == 0
            && saldo.totalDevolucionesPendientes().signum() == 0;
    }

    // DETERMINACIÓN DEL ESTADO DE PAGO

    // Clasifica el pedido según su situación económica.
    private EstadoPago determinarEstado(
            boolean cancelado,
            BigDecimal totalPedido,
            BigDecimal pagosConfirmados,
            BigDecimal valorNetoRecibido,
            BigDecimal devolucionesPendientes) {

        if (cancelado) {

            // Todavía existe dinero que debe devolverse.
            if (valorNetoRecibido.signum() > 0
                    || devolucionesPendientes.signum() > 0) {

                return EstadoPago.DEVOLUCION_PENDIENTE;
            }

            // El dinero recibido fue devuelto completamente.
            if (pagosConfirmados.signum() > 0) {
                return EstadoPago.DEVUELTO;
            }

            // El pedido fue cancelado sin recibir dinero.
            return EstadoPago.CANCELADO;
        }

        // Existen obligaciones pendientes o dinero excedente.
        if (devolucionesPendientes.signum() > 0
                || valorNetoRecibido.compareTo(totalPedido) > 0) {

            return EstadoPago.DEVOLUCION_PENDIENTE;
        }

        // Todavía no existe dinero confirmado disponible.
        if (valorNetoRecibido.signum() == 0) {
            return EstadoPago.PENDIENTE;
        }

        // El cliente ha cubierto solamente una parte.
        if (valorNetoRecibido.compareTo(totalPedido) < 0) {
            return EstadoPago.PARCIAL;
        }

        // El dinero recibido cubre completamente el pedido.
        return EstadoPago.PAGADO;
    }

    // MÉTODOS AUXILIARES

    // Suma exclusivamente los pagos del estado indicado.
    private BigDecimal sumarPagos(
            List<Pago> registros,
            EstadoRegistroPago estado) {

        return registros.stream()
            .filter(pago -> pago.getEstadoActual() == estado)
            .map(Pago::getValorPago)
            .reduce(CERO, BigDecimal::add);
    }

    // Normaliza los resultados de las consultas agregadas.
    private BigDecimal normalizar(BigDecimal valor) {

        return valor == null ? CERO : valor;
    }
}