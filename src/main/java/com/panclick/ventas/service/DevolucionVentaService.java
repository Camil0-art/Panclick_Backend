package com.panclick.ventas.service;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.configuracion.service.ReglasConfiguracion;
import com.panclick.usuarios.model.Usuario;

import com.panclick.ventas.model.*;
import com.panclick.ventas.repository.*;

// Gestiona las obligaciones económicas generadas
// por la anulación de ventas presenciales.
//
// Conserva los pagos originales y evita generar
// obligaciones de devolución duplicadas.
//
// DT04: utiliza el enum RolResponsableDevolucion
// para registrar el responsable de cada obligación.
@Service
@PreAuthorize("hasRole('ADMINISTRADOR')")
@Transactional(propagation = Propagation.MANDATORY)
public class DevolucionVentaService {

    // CONSTANTES

    private static final BigDecimal CERO =
        new BigDecimal("0.00");

    // DEPENDENCIAS

    private final PagoRepository pagos;

    private final DevolucionRepository devoluciones;

    private final HistorialEstadoDevolucionRepository
        historiales;

    // CONSTRUCTOR

    // Inyecta los repositorios financieros necesarios
    // para conservar las obligaciones y su historial.
    public DevolucionVentaService(
            PagoRepository pagos,
            DevolucionRepository devoluciones,
            HistorialEstadoDevolucionRepository historiales) {

        this.pagos = pagos;
        this.devoluciones = devoluciones;
        this.historiales = historiales;
    }

    // REGISTRO DE OBLIGACIONES

    // Genera las devoluciones pendientes correspondientes
    // al dinero confirmado que todavía no ha sido devuelto.
    //
    // El servicio coordinador debe mantener bloqueada
    // la venta durante toda la transacción.
    public BigDecimal generarPorAnulacion(
            Venta venta,
            Usuario responsable,
            String motivo) {

        validarOperacion(
            venta,
            responsable
        );

        String justificacion =
            ReglasConfiguracion.texto(
                motivo,
                1,
                500,
                "Motivo de devolución"
            );

        List<Pago> registros =
            pagos.findByVenta_IdVenta(
                venta.getIdVenta()
            );

        // Una venta presencial registrada debe contar
        // con pagos confirmados y completos.
        if (registros.stream().anyMatch(
                pago -> pago.getEstadoActual()
                    == EstadoRegistroPago.PENDIENTE_CONFIRMACION)) {

            throw new IllegalStateException(
                "La venta contiene pagos pendientes "
                + "de confirmación"
            );
        }

        List<Pago> confirmados =
            registros.stream()
                .filter(pago ->
                    pago.getEstadoActual()
                        == EstadoRegistroPago.CONFIRMADO
                )
                .sorted(
                    Comparator.comparing(
                        Pago::getIdPago
                    )
                )
                .toList();

        BigDecimal totalConfirmado =
            confirmados.stream()
                .map(Pago::getValorPago)
                .reduce(CERO, BigDecimal::add);

        // Comprueba que los pagos originales coincidan
        // con el importe histórico de la venta.
        if (totalConfirmado.compareTo(
                venta.getTotalVenta()) != 0) {

            throw new IllegalStateException(
                "Los pagos confirmados no coinciden "
                + "con el total histórico de la venta"
            );
        }

        List<Devolucion> existentes =
            devoluciones
                .findByVenta_IdVentaOrderByFechaRegistroDesc(
                    venta.getIdVenta()
                );

        // Comprueba que las devoluciones vigentes
        // estén respaldadas por pagos de esta venta.
        validarDevolucionesExistentes(
            existentes,
            confirmados
        );

        BigDecimal totalGenerado = CERO;

        for (Pago pago : confirmados) {

            // Calcula el importe previamente comprometido
            // por devoluciones pendientes o realizadas.
            BigDecimal comprometido =
                existentes.stream()
                    .filter(devolucion ->
                        devolucion.getEstadoActual()
                            != EstadoDevolucion.ANULADA
                    )
                    .filter(devolucion ->
                        Objects.equals(
                            devolucion.getPagoOriginal()
                                .getIdPago(),
                            pago.getIdPago()
                        )
                    )
                    .map(Devolucion::getValorDevolucion)
                    .reduce(CERO, BigDecimal::add);

            BigDecimal disponible =
                pago.getValorPago()
                    .subtract(comprometido);

            // Impide generar obligaciones superiores
            // al dinero recibido en el pago original.
            if (disponible.signum() < 0) {

                throw new IllegalStateException(
                    "Las devoluciones superan "
                    + "el valor del pago original"
                );
            }

            // Si todo el dinero ya está comprometido,
            // no genera una nueva obligación.
            if (disponible.signum() == 0) {

                continue;
            }

            registrarObligacion(
                venta,
                pago,
                responsable,
                disponible,
                justificacion
            );

            totalGenerado =
                totalGenerado.add(disponible);
        }

        return totalGenerado;
    }

    // VALIDACIÓN DE DEVOLUCIONES EXISTENTES

    // Evita generar obligaciones duplicadas o utilizar
    // devoluciones que no correspondan a la venta.
    private void validarDevolucionesExistentes(
            List<Devolucion> existentes,
            List<Pago> confirmados) {

        for (Devolucion devolucion : existentes) {

            if (devolucion.getEstadoActual()
                    == EstadoDevolucion.ANULADA) {

                continue;
            }

            if (devolucion.getPagoOriginal() == null) {

                throw new IllegalStateException(
                    "Existe una devolución sin "
                    + "pago original asociado"
                );
            }

            boolean corresponde =
                confirmados.stream()
                    .anyMatch(pago ->
                        Objects.equals(
                            pago.getIdPago(),
                            devolucion.getPagoOriginal()
                                .getIdPago()
                        )
                    );

            if (!corresponde) {

                throw new IllegalStateException(
                    "Existe una devolución asociada "
                    + "a un pago no confirmado"
                );
            }
        }
    }

    // CREACIÓN DE LA OBLIGACIÓN

    // Conserva el pago original y registra únicamente
    // el dinero que todavía debe devolverse.
    private void registrarObligacion(
            Venta venta,
            Pago pago,
            Usuario responsable,
            BigDecimal valor,
            String motivo) {

        Devolucion devolucion =
            new Devolucion();

        // La obligación pertenece a una venta presencial
        // y no directamente a un pedido.
        devolucion.setPedido(null);

        devolucion.setVenta(venta);

        devolucion.setPagoOriginal(pago);

        devolucion.setUsuarioQueRegistra(
            responsable
        );

        devolucion.setEstadoActual(
            EstadoDevolucion.PENDIENTE
        );

        devolucion.setOrigenDevolucion(
            OrigenDevolucion.ANULACION_COMERCIAL_VENTA
        );

        devolucion.setValorDevolucion(valor);

        devolucion.setMotivo(motivo);

        // El método de devolución y su evidencia
        // se registrarán cuando el dinero sea devuelto.
        devolucion = devoluciones.saveAndFlush(
            devolucion
        );

        registrarHistorial(
            devolucion,
            responsable,
            motivo
        );
    }

    // HISTORIAL DE DEVOLUCIONES

    // Registra la creación de la obligación económica
    // sin alterar los pagos confirmados.
    private void registrarHistorial(
            Devolucion devolucion,
            Usuario responsable,
            String motivo) {

        HistorialEstadoDevolucion historial =
            new HistorialEstadoDevolucion();

        historial.setDevolucion(devolucion);

        historial.setUsuarioResponsable(
            responsable
        );

        historial.setEstadoAnterior(null);

        historial.setEstadoNuevo(
            EstadoDevolucion.PENDIENTE
        );

        historial.setTipoCambio(
            TipoCambioEstadoDevolucion.REGISTRO_INICIAL
        );

        // DT04: utiliza el enum específico de devoluciones.
        //
        // La anulación de ventas presenciales continúa
        // siendo exclusiva del administrador.
        historial.setRolResponsable(
            RolResponsableDevolucion.ADMINISTRADOR
        );

        historial.setValorDevolucion(
            devolucion.getValorDevolucion()
        );

        historial.setMotivo(motivo);

        historiales.save(historial);
    }

    // CONSULTA DE IMPORTES

    // Recupera el valor total de las devoluciones
    // pendientes correspondientes a la venta.
    public BigDecimal totalPendiente(
            Long idVenta) {

        return sumar(
            idVenta,
            EstadoDevolucion.PENDIENTE
        );
    }

    // Recupera únicamente el dinero cuya devolución
    // ya fue confirmada.
    public BigDecimal totalRealizado(
            Long idVenta) {

        return sumar(
            idVenta,
            EstadoDevolucion.REALIZADA
        );
    }

    // Suma las devoluciones según su estado.
    private BigDecimal sumar(
            Long idVenta,
            EstadoDevolucion estado) {

        return devoluciones
            .findByVenta_IdVentaOrderByFechaRegistroDesc(
                idVenta
            )
            .stream()
            .filter(devolucion ->
                devolucion.getEstadoActual() == estado
            )
            .map(Devolucion::getValorDevolucion)
            .reduce(CERO, BigDecimal::add);
    }

    // VALIDACIÓN COMERCIAL

    // Impide utilizar este procedimiento para ventas
    // en línea, cuyos pagos pertenecen al pedido.
    private void validarOperacion(
            Venta venta,
            Usuario responsable) {

        if (venta == null
                || venta.getIdVenta() == null
                || venta.getTipoVenta()
                    != TipoVenta.PRESENCIAL
                || venta.getPedido() != null
                || venta.getEstadoActual()
                    != EstadoVenta.ANULADA) {

            throw new IllegalStateException(
                "La devolución requiere una "
                + "venta presencial anulada"
            );
        }

        if (responsable == null
                || responsable.getRol() == null
                || !"ADMINISTRADOR".equals(
                    responsable.getRol().getNombre())) {

            throw new IllegalStateException(
                "El responsable de la anulación "
                + "debe ser un administrador"
            );
        }
    }
}