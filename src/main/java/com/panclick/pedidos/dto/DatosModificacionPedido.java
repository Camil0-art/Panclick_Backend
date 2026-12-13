package com.panclick.pedidos.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import com.panclick.catalogo.dto.DatosCatalogo.Entrada;

// Define los contratos para solicitar, cotizar,
// aceptar y rechazar modificaciones de pedidos.
//
// DC12: identifica individualmente las líneas históricas.
//
// DC13: separa al responsable que propone la modificación
// del cliente que acepta las nuevas condiciones.
public final class DatosModificacionPedido {

    // Impide crear instancias de la clase contenedora.
    private DatosModificacionPedido() {
    }

    // MODIFICACIÓN DE LÍNEAS EXISTENTES

    // Identifica una línea histórica y establece
    // la cantidad que debe conservarse.
    //
    // Una cantidad de cero representa su retiro completo.
    // Las unidades adicionales se solicitan por separado
    // para aplicar el precio vigente del producto.
    public record LineaExistente(

        @NotNull
        @Positive
        Long idDetallePedido,

        @NotNull
        @PositiveOrZero
        Integer cantidadConservada

    ) implements Entrada {
    }

    // PRODUCTOS ADICIONALES

    // Representa las unidades nuevas que se incorporarán
    // utilizando los precios vigentes del catálogo.
    public record ProductoAdicional(

        @NotNull
        @Positive
        Long idProducto,

        @NotNull
        @Positive
        Integer cantidad

    ) implements Entrada {
    }

    // SOLICITUD DE MODIFICACIÓN

    // El solicitante solamente proporciona cantidades,
    // identificadores y la justificación.
    //
    // Los precios, descuentos, impuestos y totales
    // deben calcularse exclusivamente en el backend.
    public record Solicitud(

        @NotNull
        List<@NotNull @Valid LineaExistente> existentes,

        @NotNull
        List<@NotNull @Valid ProductoAdicional> adicionales,

        @NotBlank
        @Size(max = 500)
        String motivo

    ) implements Entrada {
    }

    // ACEPTACIÓN DEL CLIENTE

    // La aceptación se vincula con una cotización
    // temporal emitida previamente por el servidor.
    public record Aceptacion(

        @NotBlank
        @Size(max = 128)
        String identificadorCotizacion,

        @NotNull
        @AssertTrue
        Boolean aceptaCondiciones

    ) implements Entrada {
    }

    // RECHAZO DE LA PROPUESTA

    // Rechazar una propuesta no debe modificar
    // el pedido, sus pagos ni sus existencias.
    public record Rechazo(

        @NotBlank
        @Size(max = 128)
        String identificadorCotizacion

    ) implements Entrada {
    }

    // ESTADOS TEMPORALES DE UNA PROPUESTA

    public enum EstadoPropuesta {

        PENDIENTE_ACEPTACION,

        ACEPTADA,

        RECHAZADA,

        EXPIRADA,

        INVALIDADA
    }

    // INFORMACIÓN COMERCIAL COTIZADA

    // Presenta las condiciones calculadas por el servidor
    // para que el cliente pueda revisarlas antes de aceptar.
    public record Cotizacion(

        String identificadorCotizacion,

        Long idPedido,

        Long idUsuarioProponente,

        String rolProponente,

        String motivo,

        BigDecimal totalAnterior,

        BigDecimal totalNuevo,

        BigDecimal diferenciaTotal,

        BigDecimal saldoPendiente,

        BigDecimal excedentePorDevolver,

        DatosComercialesPedido.ResultadoComercial comercial,

        Instant fechaExpiracion,

        EstadoPropuesta estado

    ) {
    }

    // RESULTADO DE LA MODIFICACIÓN

    // Representa una modificación aplicada correctamente
    // y registrada dentro del historial del pedido.
    public record Resultado(

        Long idPedido,

        Long idHistorialModificacion,

        BigDecimal totalAnterior,

        BigDecimal totalNuevo,

        BigDecimal saldoPendiente,

        BigDecimal excedentePorDevolver

    ) {
    }
}