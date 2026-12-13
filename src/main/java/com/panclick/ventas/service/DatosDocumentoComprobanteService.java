package com.panclick.ventas.service;

import java.math.BigDecimal;
import com.panclick.configuracion.service.PoliticaTributariaPruebas;
import java.util.List;

import jakarta.persistence.EntityManager;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.configuracion.model.ClasificacionTributaria;

import com.panclick.ventas.dto.DatosDocumentoComprobante;
import com.panclick.ventas.model.ComprobanteVenta;
import com.panclick.ventas.model.DetalleVenta;
import com.panclick.ventas.model.Devolucion;
import com.panclick.ventas.model.EstadoComprobante;
import com.panclick.ventas.model.EstadoDevolucion;
import com.panclick.ventas.model.EstadoRegistroPago;
import com.panclick.ventas.model.EstadoVenta;
import com.panclick.ventas.model.Pago;
import com.panclick.ventas.model.Venta;

// Recupera y valida la información histórica necesaria
// para generar los comprobantes comerciales de Panclick.
//
// Conserva los precios, descuentos e impuestos originales
// de la venta sin consultar los valores actuales del catálogo.
//
// Concilia los pagos confirmados con las devoluciones
// realizadas para determinar el valor neto recibido.
//
// No modifica los registros comerciales ni financieros.
@Service
@Transactional(
    propagation = Propagation.MANDATORY,
    readOnly = true,
    noRollbackFor = DatosComprobanteInconsistentesException.class
)
public class DatosDocumentoComprobanteService {

    // CONSTANTES

    private static final BigDecimal CERO =
        new BigDecimal("0.00");

    // DEPENDENCIAS

    // Permite consultar las entidades históricas
    // almacenadas en la base de datos.
    private final EntityManager entidades;
    private final PoliticaTributariaPruebas politica;

    // CONSTRUCTOR

    // Inyecta el administrador de entidades utilizado
    // para recuperar los registros comerciales.
    public DatosDocumentoComprobanteService(
            EntityManager entidades, PoliticaTributariaPruebas politica) {

        this.entidades = entidades;
        this.politica = politica;
    }

    // CONSTRUCCIÓN DEL DOCUMENTO

    // Obtiene los datos de una venta registrada,
    // incluyendo productos, pagos y devoluciones.
    //
    // Comprueba la consistencia comercial y financiera
    // antes de entregar los datos al generador del PDF.
    public DatosDocumentoComprobante.Documento construir(
            ComprobanteVenta comprobante) {

        validarComprobante(comprobante);

        Venta venta = comprobante.getVenta();

        // Recupera los productos vendidos.
        List<DetalleVenta> detalles =
            consultarDetalles(
                venta.getIdVenta()
            );

        // Recupera únicamente los pagos confirmados.
        List<Pago> pagos =
            consultarPagos(venta);

        // Recupera las devoluciones asociadas
        // al origen financiero de la venta.
        List<Devolucion> devoluciones =
            consultarDevoluciones(venta);

        // Comprueba los importes comerciales históricos.
        validarImportes(
            venta,
            detalles,
            pagos
        );

        // Concilia los pagos y las devoluciones
        // antes de construir el comprobante.
        DatosDocumentoComprobante.ConciliacionFinanciera
            conciliacion =
                conciliarImportes(
                    venta,
                    pagos,
                    devoluciones
                );

        // Identifica las clasificaciones tributarias
        // pendientes de validación.
        boolean tributacionPendiente =
            detalles.stream()
                .anyMatch(detalle ->
                    detalle.getClasificacionTributaria()
                        == ClasificacionTributaria
                            .PENDIENTE_VALIDACION
                )
            || venta.getClasificacionTributariaEntrega()
                == ClasificacionTributaria
                    .PENDIENTE_VALIDACION;

        if (tributacionPendiente && !politica.permitePendiente()) {
            throw new DatosComprobanteInconsistentesException("La tributación requiere validación");
        }

        // Convierte los detalles históricos en objetos
        // independientes de las entidades JPA.
        List<DatosDocumentoComprobante.ProductoVendido>
            productosDocumento =
                detalles.stream()
                    .map(this::convertirProducto)
                    .toList();

        // Convierte los pagos sin incluir referencias
        // bancarias ni evidencias privadas.
        List<DatosDocumentoComprobante.PagoConfirmado>
            pagosDocumento =
                pagos.stream()
                    .map(this::convertirPago)
                    .toList();

        // Incluye únicamente las devoluciones
        // efectivamente realizadas.
        List<DatosDocumentoComprobante.DevolucionRealizada>
            devolucionesDocumento =
                devoluciones.stream()
                    .filter(devolucion ->
                        devolucion.getEstadoActual()
                            == EstadoDevolucion.REALIZADA
                    )
                    .map(this::convertirDevolucion)
                    .toList();

        // Conserva los importes tributarios históricos.
        DatosDocumentoComprobante.Tributacion tributacion =
            new DatosDocumentoComprobante.Tributacion(

                venta.getTotalBaseGravada(),

                venta.getTotalBaseExenta(),

                venta.getTotalBaseExcluida(),

                venta.getTotalImpuestos(),

                tributacionPendiente
            );

        // Construye el documento definitivo utilizando
        // el DTO actualizado de comprobantes.
        return new DatosDocumentoComprobante.Documento(

            comprobante.getIdComprobante(),

            venta.getIdVenta(),

            venta.getPedido() == null
                ? null
                : venta.getPedido().getIdPedido(),

            comprobante.getNumeroComprobante(),

            venta.getTipoVenta(),

            venta.getFechaVenta(),

            productosDocumento,

            pagosDocumento,

            devolucionesDocumento,

            venta.getSubtotalProductos(),

            venta.getTotalDescuentos(),

            venta.getTarifaEntrega(),

            tributacion,

            conciliacion,

            venta.getTotalVenta()
        );
    }

    // CONSULTA DE PRODUCTOS

    // Recupera los detalles originales de la venta
    // mediante un orden estable por identificador.
    private List<DetalleVenta> consultarDetalles(
            Long idVenta) {

        return entidades.createQuery(
            """
            SELECT d
            FROM DetalleVenta d
            WHERE d.venta.idVenta = :idVenta
            ORDER BY d.idDetalleVenta ASC
            """,
            DetalleVenta.class
        )
        .setParameter(
            "idVenta",
            idVenta
        )
        .getResultList();
    }

    // CONSULTA DE PAGOS

    // Recupera únicamente los pagos confirmados
    // correspondientes al origen de la venta.
    //
    // Las ventas por pedidos utilizan los pagos
    // asociados al pedido original.
    //
    // Las ventas presenciales utilizan los pagos
    // asociados directamente a la venta.
    private List<Pago> consultarPagos(
            Venta venta) {

        if (venta.getPedido() != null) {

            return entidades.createQuery(
                """
                SELECT p
                FROM Pago p
                WHERE p.pedido.idPedido = :idPedido
                  AND p.estadoActual = :estado
                ORDER BY p.idPago ASC
                """,
                Pago.class
            )
            .setParameter(
                "idPedido",
                venta.getPedido().getIdPedido()
            )
            .setParameter(
                "estado",
                EstadoRegistroPago.CONFIRMADO
            )
            .getResultList();
        }

        return entidades.createQuery(
            """
            SELECT p
            FROM Pago p
            WHERE p.venta.idVenta = :idVenta
              AND p.estadoActual = :estado
            ORDER BY p.idPago ASC
            """,
            Pago.class
        )
        .setParameter(
            "idVenta",
            venta.getIdVenta()
        )
        .setParameter(
            "estado",
            EstadoRegistroPago.CONFIRMADO
        )
        .getResultList();
    }

    // CONSULTA DE DEVOLUCIONES

    // Recupera las devoluciones correspondientes
    // a los pagos del pedido o de la venta presencial.
    //
    // Incluye las devoluciones pendientes y realizadas
    // para comprobar que no existan obligaciones
    // financieras sin resolver.
    private List<Devolucion> consultarDevoluciones(
            Venta venta) {

        if (venta.getPedido() != null) {

            return entidades.createQuery(
                """
                SELECT d
                FROM Devolucion d
                WHERE d.pagoOriginal.pedido.idPedido = :idPedido
                ORDER BY d.idDevolucion ASC
                """,
                Devolucion.class
            )
            .setParameter(
                "idPedido",
                venta.getPedido().getIdPedido()
            )
            .getResultList();
        }

        return entidades.createQuery(
            """
            SELECT d
            FROM Devolucion d
            WHERE d.pagoOriginal.venta.idVenta = :idVenta
            ORDER BY d.idDevolucion ASC
            """,
            Devolucion.class
        )
        .setParameter(
            "idVenta",
            venta.getIdVenta()
        )
        .getResultList();
    }

    // VALIDACIÓN DEL COMPROBANTE

    // Impide generar documentos de ventas anuladas
    // o comprobantes que ya fueron invalidados.
    private void validarComprobante(
            ComprobanteVenta comprobante) {

        if (comprobante == null
                || comprobante.getIdComprobante() == null
                || comprobante.getVenta() == null) {

            throw new DatosComprobanteInconsistentesException(
                "El comprobante no es válido"
            );
        }

        if (comprobante.getEstadoActual()
                != EstadoComprobante.PENDIENTE_GENERACION) {

            throw new DatosComprobanteInconsistentesException(
                "El comprobante no está pendiente de generación"
            );
        }

        if (comprobante.getVenta().getEstadoActual()
                != EstadoVenta.REGISTRADA) {

            throw new DatosComprobanteInconsistentesException(
                "La venta no se encuentra registrada"
            );
        }
    }

    // VALIDACIÓN DE IMPORTES HISTÓRICOS

    // Comprueba que los detalles coincidan con los
    // importes almacenados en la cabecera de la venta.
    private void validarImportes(
            Venta venta,
            List<DetalleVenta> detalles,
            List<Pago> pagos) {

        if (detalles.isEmpty()) {

            throw new DatosComprobanteInconsistentesException(
                "La venta no contiene productos"
            );
        }

        if (pagos.isEmpty()) {

            throw new DatosComprobanteInconsistentesException(
                "La venta no contiene pagos confirmados"
            );
        }

        // Calcula el subtotal histórico de los productos.
        BigDecimal subtotal =
            detalles.stream()
                .map(DetalleVenta::getSubtotal)
                .reduce(CERO, BigDecimal::add);

        // Calcula los descuentos aplicados.
        BigDecimal descuentos =
            detalles.stream()
                .map(DetalleVenta::getDescuentoAplicado)
                .reduce(CERO, BigDecimal::add);

        // Calcula el total de los detalles vendidos.
        BigDecimal totalDetalles =
            detalles.stream()
                .map(DetalleVenta::getTotalDetalle)
                .reduce(CERO, BigDecimal::add);

        // Calcula los impuestos de los productos
        // y de la entrega, cuando corresponda.
        BigDecimal impuestos =
            detalles.stream()
                .map(DetalleVenta::getValorImpuesto)
                .reduce(CERO, BigDecimal::add)
                .add(venta.getImpuestoEntrega());

        // Incluye la tarifa histórica de entrega.
        BigDecimal total =
            totalDetalles.add(
                venta.getTarifaEntrega()
            );

        // Comprueba los importes del encabezado.
        verificarIgualdad(
            subtotal,
            venta.getSubtotalProductos(),
            "Subtotal de productos"
        );

        verificarIgualdad(
            descuentos,
            venta.getTotalDescuentos(),
            "Total de descuentos"
        );

        verificarIgualdad(
            total,
            venta.getTotalVenta(),
            "Total de la venta"
        );

        verificarIgualdad(
            impuestos,
            venta.getTotalImpuestos(),
            "Total de impuestos"
        );

        // Comprueba que las bases tributarias y los
        // impuestos coincidan con el total comercial.
        // La base pendiente se conserva en las líneas. El encabezado solo suma bases clasificadas.
        BigDecimal basePendiente = detalles.stream()
            .filter(d -> d.getClasificacionTributaria() == ClasificacionTributaria.PENDIENTE_VALIDACION)
            .map(DetalleVenta::getBaseTributaria)
            .reduce(CERO, BigDecimal::add);
        if (venta.getClasificacionTributariaEntrega() == ClasificacionTributaria.PENDIENTE_VALIDACION) {
            basePendiente = basePendiente.add(venta.getBaseTributariaEntrega());
        }
        BigDecimal totalTributario =
            venta.getTotalBaseGravada()
                .add(venta.getTotalBaseExenta())
                .add(venta.getTotalBaseExcluida())
                .add(basePendiente)
                .add(venta.getTotalImpuestos());

        verificarIgualdad(
            totalTributario,
            venta.getTotalVenta(),
            "Desglose tributario de la venta"
        );

        // Comprueba la relación entre subtotal,
        // descuentos, entrega y total comercial.
        BigDecimal totalComercial =
            subtotal.subtract(descuentos)
                .add(venta.getTarifaEntrega());

        verificarIgualdad(
            totalComercial,
            venta.getTotalVenta(),
            "Importe comercial definitivo"
        );
    }

    // CONCILIACIÓN FINANCIERA

    // Calcula los pagos confirmados, las devoluciones
    // realizadas y el dinero neto recibido.
    //
    // Impide generar comprobantes cuando existen
    // devoluciones pendientes o inconsistencias
    // entre los registros financieros.
    private DatosDocumentoComprobante.ConciliacionFinanciera
            conciliarImportes(
                Venta venta,
                List<Pago> pagos,
                List<Devolucion> devoluciones) {

        BigDecimal totalPagos = CERO;

        BigDecimal totalDevoluciones = CERO;

        // Conserva los pagos confirmados por identificador
        // para comprobar el origen de las devoluciones.
        java.util.Map<Long, Pago> pagosConfirmados =
            new java.util.HashMap<>();

        // Acumula las devoluciones de cada pago
        // para impedir que superen su importe original.
        java.util.Map<Long, BigDecimal>
            devolucionesPorPago =
                new java.util.HashMap<>();

        // Valida y acumula los pagos confirmados.
        for (Pago pago : pagos) {

            if (pago.getIdPago() == null
                    || pago.getEstadoActual()
                        != EstadoRegistroPago.CONFIRMADO
                    || pago.getValorPago() == null
                    || pago.getValorPago().signum() <= 0) {

                throw new DatosComprobanteInconsistentesException(
                    "Existe un pago confirmado inválido"
                );
            }

            if (pagosConfirmados.putIfAbsent(
                    pago.getIdPago(),
                    pago) != null) {

                throw new DatosComprobanteInconsistentesException(
                    "Existe un pago duplicado"
                );
            }

            totalPagos =
                totalPagos.add(
                    pago.getValorPago()
                );
        }

        // Valida y acumula las devoluciones.
        var idsDevoluciones = new java.util.HashSet<Long>();
        for (Devolucion devolucion : devoluciones) {
            if (devolucion.getIdDevolucion() == null || !idsDevoluciones.add(devolucion.getIdDevolucion())) {
                throw new DatosComprobanteInconsistentesException("Existe una devolución sin identidad única");
            }
            // Una obligación anulada conserva historial y carece de efecto sobre caja.
            if (devolucion.getEstadoActual() == EstadoDevolucion.ANULADA) {
                continue;
            }

            // Las obligaciones pendientes impiden
            // generar un comprobante definitivo.
            if (devolucion.getEstadoActual()
                    == EstadoDevolucion.PENDIENTE) {

                throw new DatosComprobanteInconsistentesException(
                    "Existen devoluciones pendientes"
                );
            }

            // Únicamente las devoluciones realizadas
            // representan dinero efectivamente devuelto.
            if (devolucion.getEstadoActual()
                    != EstadoDevolucion.REALIZADA) {

                throw new DatosComprobanteInconsistentesException(
                    "Existe un estado de devolución inválido"
                );
            }

            if (devolucion.getPagoOriginal() == null
                    || devolucion.getPagoOriginal().getIdPago() == null) {

                throw new DatosComprobanteInconsistentesException(
                    "La devolución no tiene un pago asociado"
                );
            }

            Long idPago =
                devolucion.getPagoOriginal().getIdPago();

            Pago pagoOriginal =
                pagosConfirmados.get(idPago);

            // Comprueba que la devolución corresponda
            // a un pago confirmado de esta operación.
            if (pagoOriginal == null) {

                throw new DatosComprobanteInconsistentesException(
                    "La devolución no corresponde "
                    + "a un pago confirmado de la operación"
                );
            }

            BigDecimal valorDevolucion =
                devolucion.getValorDevolucion();

            if (valorDevolucion == null
                    || valorDevolucion.signum() <= 0) {

                throw new DatosComprobanteInconsistentesException(
                    "Existe una devolución "
                    + "con un importe inválido"
                );
            }

            // Acumula las devoluciones del pago original.
            BigDecimal acumulado =
                devolucionesPorPago.merge(
                    idPago,
                    valorDevolucion,
                    BigDecimal::add
                );

            // Impide devolver más dinero del recibido
            // mediante un mismo pago.
            if (acumulado.compareTo(
                    pagoOriginal.getValorPago()) > 0) {

                throw new DatosComprobanteInconsistentesException(
                    "Las devoluciones superan "
                    + "el valor del pago original"
                );
            }

            totalDevoluciones =
                totalDevoluciones.add(
                    valorDevolucion
                );
        }

        // Comprueba que el total devuelto no supere
        // el dinero confirmado durante la operación.
        if (totalDevoluciones.compareTo(
                totalPagos) > 0) {

            throw new DatosComprobanteInconsistentesException(
                "Las devoluciones superan "
                + "los pagos confirmados"
            );
        }

        // Determina el dinero efectivamente recibido
        // después de descontar las devoluciones.
        BigDecimal valorNeto =
            totalPagos.subtract(
                totalDevoluciones
            );

        // El importe neto debe coincidir exactamente
        // con el valor definitivo de la venta.
        verificarIgualdad(
            valorNeto,
            venta.getTotalVenta(),
            "Valor neto recibido"
        );

        // Devuelve los importes financieros conciliados.
        return new DatosDocumentoComprobante
            .ConciliacionFinanciera(

                totalPagos,

                totalDevoluciones,

                valorNeto
            );
    }

    // CONVERSIÓN DE PRODUCTOS

    // Transforma cada detalle histórico en los datos
    // que utilizará el generador del documento.
    private DatosDocumentoComprobante.ProductoVendido
            convertirProducto(
                DetalleVenta detalle) {

        return new DatosDocumentoComprobante.ProductoVendido(

            detalle.getNombreProducto(),

            detalle.getNombreCategoria(),

            detalle.getCantidadDeProductos(),

            detalle.getPrecioUnitario(),

            detalle.getSubtotal(),

            detalle.getDescuentoAplicado(),

            detalle.getClasificacionTributaria(),

            detalle.getPorcentajeImpuesto(),

            detalle.getBaseTributaria(),

            detalle.getValorImpuesto(),

            detalle.getTotalDetalle()
        );
    }

    // CONVERSIÓN DE PAGOS

    // Conserva los valores comerciales sin incluir
    // referencias electrónicas ni evidencias privadas.
    private DatosDocumentoComprobante.PagoConfirmado
            convertirPago(
                Pago pago) {

        return new DatosDocumentoComprobante.PagoConfirmado(

            pago.getNombreMetodoPago(),

            pago.getTipoMetodoPago(),

            pago.getValorPago(),

            pago.getValorEfectivoEntregado(),

            pago.getValorCambioEntregado()
        );
    }

    // CONVERSIÓN DE DEVOLUCIONES

    // Conserva únicamente el importe efectivamente
    // devuelto al cliente.
    //
    // No expone referencias bancarias, evidencias
    // ni información personal de los responsables.
    private DatosDocumentoComprobante.DevolucionRealizada
            convertirDevolucion(
                Devolucion devolucion) {

        return new DatosDocumentoComprobante
            .DevolucionRealizada(

                devolucion.getValorDevolucion()
            );
    }

    // COMPARACIÓN DE IMPORTES

    // Compara valores monetarios independientemente
    // de la cantidad de decimales de BigDecimal.
    private void verificarIgualdad(
            BigDecimal valor,
            BigDecimal esperado,
            String concepto) {

        if (valor == null
                || esperado == null
                || valor.compareTo(esperado) != 0) {

            throw new DatosComprobanteInconsistentesException(
                concepto
                + " presenta inconsistencias"
            );
        }
    }
}
