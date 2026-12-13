package com.panclick.ventas.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import com.panclick.catalogo.dto.DatosCatalogo.Entrada;
import com.panclick.pedidos.dto.DatosComercialesPedido.ResultadoComercial;

// Agrupa los datos utilizados para cotizar y registrar
// las ventas presenciales de Panclick.
public final class DatosVentaPresencial {

    // CONSTRUCTOR

    // Impide crear instancias de la clase contenedora.
    private DatosVentaPresencial() {
    }

    // SELECCIÓN DE PRODUCTOS

    // Identifica los productos y las cantidades solicitadas.
    // Los precios se obtienen directamente de la base de datos.
    public record ProductoSeleccionado(

        @NotNull
        @Positive
        Long idProducto,

        @NotNull
        @Positive
        BigDecimal cantidad

    ) implements Entrada {
    }

    // SOLICITUD DE COTIZACIÓN

    // Contiene los productos que serán cotizados
    // antes de registrar la venta presencial.
    public record SolicitudCotizacion(

        @NotEmpty
        List<@NotNull @Valid ProductoSeleccionado> productos

    ) implements Entrada {
    }

    // PAGOS RECIBIDOS

    // Representa un pago recibido durante la venta.
    // Permite diferenciar el efectivo de los pagos electrónicos.
    public record PagoRecibido(

        @NotNull
        @Positive
        Long idMetodoPago,

        @NotNull
        @Positive
        BigDecimal valorPago,

        @PositiveOrZero
        BigDecimal valorEfectivoEntregado,

        @PositiveOrZero
        BigDecimal valorCambioEntregado,

        @Size(max = 150)
        String referenciaTransaccion,

        @NotNull
        @AssertTrue
        Boolean confirmaRecepcion

    ) implements Entrada {
    }

    // SOLICITUD DE REGISTRO

    // Contiene los productos y pagos necesarios
    // para registrar una venta presencial.
    public record SolicitudRegistro(

        @Positive
        Long idCliente,

        @NotEmpty
        List<@NotNull @Valid ProductoSeleccionado> productos,

        @NotNull
        @Positive
        BigDecimal totalAceptado,

        @NotEmpty
        List<@NotNull @Valid PagoRecibido> pagos

    ) implements Entrada {
    }

    // RESULTADO DE COTIZACIÓN

    // Presenta las condiciones comerciales calculadas
    // por el backend antes de registrar la venta.
    public record Cotizacion(

        ResultadoComercial resultadoComercial

    ) {
    }

    // RESULTADO DEL REGISTRO

    // Devuelve los datos principales de una venta
    // registrada correctamente.
    public record VentaRegistrada(

        Long idVenta,

        Long idCliente,

        Long idResponsable,

        BigDecimal subtotalProductos,

        BigDecimal totalDescuentos,

        BigDecimal totalImpuestos,

        BigDecimal totalVenta,

        BigDecimal totalPagado,

        LocalDateTime fechaVenta

    ) {
    }
}