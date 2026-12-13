package com.panclick.ventas.service;

import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.configuracion.service.ReglasConfiguracion;
import com.panclick.usuarios.model.Usuario;

import com.panclick.ventas.model.EstadoVenta;
import com.panclick.ventas.model.HistorialEstadoVenta;
import com.panclick.ventas.model.RolResponsableComercial;
import com.panclick.ventas.model.TipoCambioEstadoVenta;
import com.panclick.ventas.model.Venta;

import com.panclick.ventas.repository.HistorialEstadoVentaRepository;

// Centraliza el registro histórico de las operaciones
// realizadas sobre las ventas de Panclick.
//
// Cada historial debe persistirse dentro de la misma
// transacción que modifica la venta correspondiente.
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class HistorialVentaService {

    // DEPENDENCIAS

    private final HistorialEstadoVentaRepository historiales;

    // CONSTRUCTOR

    // Inyecta el repositorio utilizado para conservar
    // la trazabilidad de los estados de las ventas.
    public HistorialVentaService(
            HistorialEstadoVentaRepository historiales) {

        this.historiales = historiales;
    }

    // REGISTRO INICIAL

    // Conserva el historial correspondiente
    // a la creación de una nueva venta.
    public void registrarInicial(
            Venta venta,
            Usuario responsable) {

        validarVenta(venta, EstadoVenta.REGISTRADA);

        if (venta.getVentaAnterior() != null) {

            throw new IllegalStateException(
                "La venta corresponde a una sustitución"
            );
        }

        guardar(
            venta,
            responsable,
            null,
            null,
            EstadoVenta.REGISTRADA,
            TipoCambioEstadoVenta.REGISTRO_INICIAL,
            null,
            null
        );
    }

    // REGISTRO DE SUSTITUCIÓN

    // Conserva la relación histórica entre una venta
    // anulada y la nueva venta que la sustituye.
    public void registrarSustitucion(
            Venta venta,
            Venta ventaAnterior,
            Usuario responsable,
            String motivo) {

        validarVenta(venta, EstadoVenta.REGISTRADA);

        validarVenta(ventaAnterior, EstadoVenta.ANULADA);

        if (venta.getVentaAnterior() == null
                || !Objects.equals(
                    venta.getVentaAnterior().getIdVenta(),
                    ventaAnterior.getIdVenta())) {

            throw new IllegalStateException(
                "La venta anterior no corresponde "
                + "a la sustitución registrada"
            );
        }

        if (Objects.equals(
                venta.getIdVenta(),
                ventaAnterior.getIdVenta())) {

            throw new IllegalStateException(
                "Una venta no puede sustituirse a sí misma"
            );
        }

        String justificacion = ReglasConfiguracion.texto(
            motivo,
            1,
            500,
            "Motivo de sustitución"
        );

        guardar(
            venta,
            responsable,
            ventaAnterior,
            null,
            EstadoVenta.REGISTRADA,
            TipoCambioEstadoVenta.REGISTRO_SUSTITUCION,
            justificacion,
            null
        );
    }

    // REGISTRO DE ANULACIÓN

    // Conserva el historial de una venta anulada.
    // La operación comercial de anulación se realizará
    // desde el servicio correspondiente.
    public void registrarAnulacion(
            Venta venta,
            Usuario responsable,
            String motivo) {

        validarVenta(venta, EstadoVenta.ANULADA);

        RolResponsableComercial rol =
            obtenerRol(responsable);

        if (rol != RolResponsableComercial.ADMINISTRADOR) {

            throw new IllegalStateException(
                "Solo el administrador puede anular ventas"
            );
        }

        String justificacion = ReglasConfiguracion.texto(
            motivo,
            1,
            500,
            "Motivo de anulación"
        );

        guardar(
            venta,
            responsable,
            null,
            EstadoVenta.REGISTRADA,
            EstadoVenta.ANULADA,
            TipoCambioEstadoVenta.ANULACION,
            justificacion,
            null
        );
    }

    // PERSISTENCIA DEL HISTORIAL

    // Almacena los estados, el responsable y la
    // justificación correspondiente a cada operación.
    private void guardar(
            Venta venta,
            Usuario responsable,
            Venta ventaAnterior,
            EstadoVenta estadoAnterior,
            EstadoVenta estadoNuevo,
            TipoCambioEstadoVenta tipoCambio,
            String motivo,
            String observaciones) {

        HistorialEstadoVenta historial =
            new HistorialEstadoVenta();

        historial.setVenta(venta);

        historial.setUsuarioResponsable(responsable);

        historial.setVentaAnterior(ventaAnterior);

        historial.setEstadoAnterior(estadoAnterior);

        historial.setEstadoNuevo(estadoNuevo);

        historial.setTipoCambio(tipoCambio);

        historial.setRolResponsable(
            obtenerRol(responsable)
        );

        historial.setMotivo(motivo);

        historial.setObservacionesInternas(
            observaciones
        );

        historiales.saveAndFlush(historial);
    }

    // VALIDACIÓN DE VENTAS

    // Comprueba que la venta exista y se encuentre
    // en el estado esperado para registrar su historial.
    private void validarVenta(
            Venta venta,
            EstadoVenta estadoEsperado) {

        if (venta == null
                || venta.getIdVenta() == null
                || venta.getEstadoActual() != estadoEsperado) {

            throw new IllegalStateException(
                "La venta no tiene el estado requerido"
            );
        }
    }

    // VALIDACIÓN DEL RESPONSABLE

    // Conserva el rol comercial que tenía el usuario
    // al momento de realizar la operación.
    private RolResponsableComercial obtenerRol(
            Usuario responsable) {

        if (responsable == null
                || responsable.getIdUsuario() == null
                || responsable.getRol() == null) {

            throw new IllegalArgumentException(
                "El responsable de la venta es obligatorio"
            );
        }

        return switch (responsable.getRol().getNombre()) {

            case "ADMINISTRADOR" ->
                RolResponsableComercial.ADMINISTRADOR;

            case "VENDEDOR" ->
                RolResponsableComercial.VENDEDOR;

            default -> throw new IllegalStateException(
                "El usuario no tiene un rol comercial válido"
            );
        };
    }
}