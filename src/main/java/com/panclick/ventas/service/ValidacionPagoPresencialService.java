package com.panclick.ventas.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.LockModeType;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.configuracion.service.ReglasConfiguracion;

import com.panclick.ventas.dto.DatosVentaPresencial;
import com.panclick.ventas.model.MetodoPago;
import com.panclick.ventas.model.TipoMetodoPago;

// Valida los pagos recibidos durante una venta presencial.
//
// Comprueba los métodos disponibles, los importes,
// las referencias electrónicas y el cambio entregado.
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class ValidacionPagoPresencialService {

    // DEPENDENCIAS

    private final EntityManager entidades;

    private static final BigDecimal CERO =
        new BigDecimal("0.00");

    // CONSTRUCTOR

    // Inyecta el administrador de entidades utilizado
    // para consultar y bloquear los métodos de pago.
    public ValidacionPagoPresencialService(
            EntityManager entidades) {

        this.entidades = entidades;
    }

    // VALIDACIÓN GENERAL

    // Comprueba que los pagos cubran exactamente
    // el importe calculado para la venta.
    public List<PagoValidado> validar(
            List<DatosVentaPresencial.PagoRecibido> solicitudes,
            BigDecimal totalVenta) {

        BigDecimal total = ReglasConfiguracion.importe(
            totalVenta,
            false,
            "Total de la venta"
        );

        if (solicitudes == null || solicitudes.isEmpty()) {

            throw new IllegalArgumentException(
                "Debe registrar al menos un pago"
            );
        }

        Map<Long, MetodoPago> metodos =
            bloquearMetodos(solicitudes);

        List<PagoValidado> resultado =
            new ArrayList<>();

        Set<ReferenciaPago> referencias =
            new HashSet<>();

        BigDecimal totalPagado = CERO;

        for (var solicitud : solicitudes) {

            if (!Boolean.TRUE.equals(
                    solicitud.confirmaRecepcion())) {

                throw new IllegalArgumentException(
                    "Debe confirmar la recepción del pago"
                );
            }

            MetodoPago metodo =
                metodos.get(solicitud.idMetodoPago());

            PagoValidado pago =
                validarPago(solicitud, metodo);

            // Evita repetir una referencia electrónica
            // del mismo método dentro de la operación.
            if (pago.referenciaTransaccion() != null) {

                ReferenciaPago referencia =
                    new ReferenciaPago(
                        metodo.getIdMetodoPago(),
                        pago.referenciaTransaccion()
                    );

                if (!referencias.add(referencia)) {

                    throw new IllegalArgumentException(
                        "Existe una referencia de pago duplicada"
                    );
                }
            }

            totalPagado =
                totalPagado.add(pago.valorPago());

            resultado.add(pago);
        }

        // La venta presencial requiere pago completo.
        if (totalPagado.compareTo(total) != 0) {

            throw new IllegalArgumentException(
                "Los pagos deben cubrir exactamente "
                + "el total de la venta"
            );
        }

        return List.copyOf(resultado);
    }

    // BLOQUEO DE MÉTODOS

    // Bloquea los métodos en orden ascendente para
    // reducir conflictos entre operaciones simultáneas.
    private Map<Long, MetodoPago> bloquearMetodos(
            List<DatosVentaPresencial.PagoRecibido> solicitudes) {

        Map<Long, MetodoPago> metodos =
            new TreeMap<>();

        for (var solicitud : solicitudes) {

            if (solicitud == null) {

                throw new IllegalArgumentException(
                    "Los datos del pago son obligatorios"
                );
            }

            Long id = ReglasConfiguracion.identificador(
                solicitud.idMetodoPago(),
                "Método de pago"
            );

            metodos.putIfAbsent(id, null);
        }

        for (Long id : metodos.keySet()) {

            MetodoPago metodo = entidades.find(
                MetodoPago.class,
                id,
                LockModeType.PESSIMISTIC_READ
            );

            if (metodo == null) {

                throw new EntityNotFoundException(
                    "Método de pago no encontrado"
                );
            }

            entidades.refresh(
                metodo,
                LockModeType.PESSIMISTIC_READ
            );

            if (!Boolean.TRUE.equals(
                    metodo.getEstaActivo())
                    || !Boolean.TRUE.equals(
                        metodo.getDisponiblePresencial())) {

                throw new IllegalStateException(
                    "El método de pago no está disponible "
                    + "para ventas presenciales"
                );
            }

            metodos.put(id, metodo);
        }

        return metodos;
    }

    // VALIDACIÓN INDIVIDUAL

    // Aplica las reglas correspondientes al tipo
    // de método utilizado durante el pago.
    private PagoValidado validarPago(
            DatosVentaPresencial.PagoRecibido solicitud,
            MetodoPago metodo) {

        BigDecimal valor = ReglasConfiguracion.importe(
            solicitud.valorPago(),
            false,
            "Valor del pago"
        );

        if (metodo.getTipoMetodo() == TipoMetodoPago.EFECTIVO) {

            return validarEfectivo(
                solicitud,
                metodo,
                valor
            );
        }

        if (metodo.getTipoMetodo() == TipoMetodoPago.ELECTRONICO) {

            return validarElectronico(
                solicitud,
                metodo,
                valor
            );
        }

        throw new IllegalStateException(
            "Tipo de método de pago no reconocido"
        );
    }

    // PAGOS EN EFECTIVO

    // Verifica el dinero recibido y comprueba
    // que las vueltas correspondan al importe correcto.
    private PagoValidado validarEfectivo(
            DatosVentaPresencial.PagoRecibido solicitud,
            MetodoPago metodo,
            BigDecimal valor) {

        BigDecimal efectivo =
            ReglasConfiguracion.importe(
                solicitud.valorEfectivoEntregado(),
                false,
                "Efectivo entregado"
            );

        BigDecimal cambio =
            ReglasConfiguracion.importe(
                solicitud.valorCambioEntregado(),
                true,
                "Cambio entregado"
            );

        if (efectivo.compareTo(valor) < 0) {

            throw new IllegalArgumentException(
                "El efectivo entregado es insuficiente"
            );
        }

        BigDecimal cambioEsperado =
            efectivo.subtract(valor);

        if (cambio.compareTo(cambioEsperado) != 0) {

            throw new IllegalArgumentException(
                "El cambio entregado no es correcto"
            );
        }

        if (solicitud.referenciaTransaccion() != null
                && !solicitud.referenciaTransaccion().isBlank()) {

            throw new IllegalArgumentException(
                "El efectivo no requiere referencia electrónica"
            );
        }

        return new PagoValidado(
            metodo,
            valor,
            efectivo,
            cambio,
            null
        );
    }

    // PAGOS ELECTRÓNICOS

    // Comprueba que exista una referencia y evita
    // registrar valores de efectivo en pagos electrónicos.
    private PagoValidado validarElectronico(
            DatosVentaPresencial.PagoRecibido solicitud,
            MetodoPago metodo,
            BigDecimal valor) {

        if (solicitud.valorEfectivoEntregado() != null
                || solicitud.valorCambioEntregado() != null) {

            throw new IllegalArgumentException(
                "Un pago electrónico no admite "
                + "efectivo ni cambio"
            );
        }

        String referencia =
            ReglasConfiguracion.texto(
                solicitud.referenciaTransaccion(),
                1,
                150,
                "Referencia de transacción"
            );

        return new PagoValidado(
            metodo,
            valor,
            null,
            null,
            referencia
        );
    }

    // RESULTADO INTERNO

    // Conserva los valores financieros comprobados
    // para su posterior almacenamiento.
    public record PagoValidado(

        MetodoPago metodoPago,

        BigDecimal valorPago,

        BigDecimal valorEfectivoEntregado,

        BigDecimal valorCambioEntregado,

        String referenciaTransaccion

    ) {
    }

    // Identifica referencias electrónicas repetidas.
    private record ReferenciaPago(

        Long idMetodoPago,

        String referencia

    ) {
    }
}