package com.panclick.ventas.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.LockModeType;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.catalogo.model.Categoria;
import com.panclick.catalogo.model.Producto;
import com.panclick.catalogo.model.Promocion;
import com.panclick.catalogo.model.TipoPromocion;
import com.panclick.catalogo.service.ActorCatalogo;

import com.panclick.configuracion.model.ConfiguracionTributaria;
import com.panclick.configuracion.service.ReglasConfiguracion;

import com.panclick.pedidos.dto.DatosComercialesPedido.*;
import com.panclick.pedidos.service.BloqueoComercialPedidoService;
import com.panclick.pedidos.service.CalculoComercialPedidoService;

import com.panclick.usuarios.model.Usuario;

import com.panclick.ventas.dto.DatosVentaPresencial;
import com.panclick.ventas.model.*;
import com.panclick.ventas.repository.*;

// Coordina el registro de las ventas presenciales.
//
// Reutiliza los servicios comerciales, tributarios,
// financieros y de inventario existentes en Panclick.
//
// Conserva la identidad histórica de las categorías
// y las condiciones comerciales de los productos vendidos.
//
// Integra el registro automático de comprobantes
// y programa su generación después del COMMIT.
@Service
@PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR')")
@Transactional(readOnly = true)
public class VentaPresencialService {

    // CONSTANTES

    private static final BigDecimal CERO =
        new BigDecimal("0.00");

    private static final ZoneId ZONA_COLOMBIA =
        ZoneId.of("America/Bogota");

    // DEPENDENCIAS

    private final ActorCatalogo actores;

    private final BloqueoComercialPedidoService bloqueos;

    private final CalculoComercialPedidoService calculoComercial;

    private final ValidacionPagoPresencialService validacionPagos;

    private final PagoVentaPresencialService pagos;

    private final InventarioVentaService inventario;

    private final HistorialVentaService historiales;

    // Coordina el registro y la generación automática
    // de los comprobantes comerciales.
    private final IntegracionComprobanteService comprobantes;

    private final VentaRepository ventas;

    private final DetalleVentaRepository detalles;

    private final PromocionAplicadaVentaRepository promociones;

    private final DetallePromocionAplicadaVentaRepository
        detallesPromociones;

    private final EntityManager entidades;

    private final Clock reloj;

    // CONSTRUCTOR

    // Inyecta los servicios y repositorios necesarios
    // para completar una venta presencial.
    public VentaPresencialService(
            ActorCatalogo actores,
            BloqueoComercialPedidoService bloqueos,
            CalculoComercialPedidoService calculoComercial,
            ValidacionPagoPresencialService validacionPagos,
            PagoVentaPresencialService pagos,
            InventarioVentaService inventario,
            HistorialVentaService historiales,
            IntegracionComprobanteService comprobantes,
            VentaRepository ventas,
            DetalleVentaRepository detalles,
            PromocionAplicadaVentaRepository promociones,
            DetallePromocionAplicadaVentaRepository
                detallesPromociones,
            EntityManager entidades,
            Clock reloj) {

        this.actores = actores;
        this.bloqueos = bloqueos;
        this.calculoComercial = calculoComercial;
        this.validacionPagos = validacionPagos;
        this.pagos = pagos;
        this.inventario = inventario;
        this.historiales = historiales;
        this.comprobantes = comprobantes;
        this.ventas = ventas;
        this.detalles = detalles;
        this.promociones = promociones;
        this.detallesPromociones = detallesPromociones;
        this.entidades = entidades;
        this.reloj = reloj;
    }

    // COTIZACIÓN DE VENTAS

    // Calcula los precios, descuentos e impuestos
    // sin registrar ventas ni modificar existencias.
    public DatosVentaPresencial.Cotizacion cotizar(
            DatosVentaPresencial.SolicitudCotizacion solicitud) {

        verificarResponsable(
            actores.participantePedidos(false)
        );

        if (solicitud == null) {

            throw new IllegalArgumentException(
                "Los datos de cotización son obligatorios"
            );
        }

        Map<Long, Integer> cantidades =
            construirCantidades(
                solicitud.productos()
            );

        ResultadoComercial resultado =
            calcular(cantidades);

        return new DatosVentaPresencial.Cotizacion(
            resultado
        );
    }

    // REGISTRO TRANSACCIONAL

    // Registra la venta, sus productos, promociones,
    // pagos, movimientos de inventario, historial
    // y comprobante comercial.
    //
    // Si alguna operación de persistencia falla,
    // se revierten los cambios de la transacción.
    //
    // El PDF se genera después del COMMIT para evitar
    // que un error de archivo revierta una venta válida.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DatosVentaPresencial.VentaRegistrada registrar(
            DatosVentaPresencial.SolicitudRegistro solicitud) {

        if (solicitud == null) {

            throw new IllegalArgumentException(
                "Los datos de la venta son obligatorios"
            );
        }

        Usuario responsable =
            actores.participantePedidos(true);

        verificarResponsable(responsable);

        Map<Long, Integer> cantidades =
            construirCantidades(
                solicitud.productos()
            );

        Usuario cliente =
            recuperarCliente(
                solicitud.idCliente()
            );

        // Protege las condiciones comerciales contra
        // modificaciones simultáneas del catálogo.
        bloqueos.bloquearCatalogo();

        // Recalcula los importes utilizando los datos
        // persistidos y no los enviados por el frontend.
        ResultadoComercial resultado =
            calcular(cantidades);

        verificarTotalAceptado(
            solicitud.totalAceptado(),
            resultado.totalOperacion()
        );

        // Comprueba los pagos antes de generar
        // cualquier registro de venta.
        validacionPagos.validar(
            solicitud.pagos(),
            resultado.totalOperacion()
        );

        // Registra el encabezado comercial.
        Venta venta = crearVenta(
            responsable,
            cliente,
            resultado
        );

        venta = ventas.saveAndFlush(venta);

        // Conserva la correspondencia entre las líneas
        // comerciales y los detalles persistidos.
        Map<Long, DetalleVenta> correspondencias =
            registrarDetalles(
                venta,
                resultado.lineas()
            );

        registrarPromociones(
            venta,
            resultado.promociones(),
            correspondencias
        );

        // Registra los pagos y sus confirmaciones.
        BigDecimal totalPagado =
            pagos.registrar(
                venta,
                solicitud.pagos()
            );

        // Descuenta las unidades vendidas y registra
        // los movimientos correspondientes.
        inventario.descontar(
            venta,
            cantidades
        );

        // Conserva el historial inicial de la venta.
        historiales.registrarInicial(
            venta,
            responsable
        );

        // Sincroniza los registros comerciales pendientes
        // antes de registrar el comprobante.
        entidades.flush();

        // Registra el comprobante dentro de la misma
        // transacción comercial y programa la generación
        // del PDF después de confirmar el COMMIT.
        comprobantes.registrarYProgramar(venta);

        // Devuelve los datos comerciales de la venta.
        return construirRespuesta(
            venta,
            totalPagado
        );
    }

    // CÁLCULO COMERCIAL

    // Reutiliza el motor comercial de los pedidos.
    // Las ventas presenciales no tienen tarifa de entrega.
    private ResultadoComercial calcular(
            Map<Long, Integer> cantidades) {

        List<LineaBase> lineas =
            calculoComercial.construirLineasNuevas(
                cantidades
            );

        return calculoComercial.calcular(
            lineas,
            CERO,
            null
        );
    }

    // CONSTRUCCIÓN DE CANTIDADES

    // Valida los identificadores y convierte las
    // cantidades recibidas en unidades enteras.
    private Map<Long, Integer> construirCantidades(
            List<DatosVentaPresencial.ProductoSeleccionado>
                solicitudes) {

        if (solicitudes == null || solicitudes.isEmpty()) {

            throw new IllegalArgumentException(
                "Debe seleccionar al menos un producto"
            );
        }

        Map<Long, Integer> cantidades =
            new TreeMap<>();

        for (var solicitud : solicitudes) {

            if (solicitud == null) {

                throw new IllegalArgumentException(
                    "Los datos del producto son obligatorios"
                );
            }

            Long idProducto =
                ReglasConfiguracion.identificador(
                    solicitud.idProducto(),
                    "Producto"
                );

            int cantidad =
                convertirCantidad(
                    solicitud.cantidad()
                );

            // Impide recibir varias líneas independientes
            // para el mismo producto en una venta nueva.
            if (cantidades.putIfAbsent(
                    idProducto,
                    cantidad) != null) {

                throw new IllegalArgumentException(
                    "No se permiten productos duplicados"
                );
            }
        }

        return cantidades;
    }

    // VALIDACIÓN DE UNIDADES

    // Rechaza cantidades decimales, negativas,
    // iguales a cero o superiores al límite de Integer.
    private int convertirCantidad(
            BigDecimal cantidad) {

        if (cantidad == null) {

            throw new IllegalArgumentException(
                "La cantidad es obligatoria"
            );
        }

        try {

            int unidades =
                cantidad.intValueExact();

            if (unidades <= 0) {

                throw new IllegalArgumentException(
                    "La cantidad debe ser mayor que cero"
                );
            }

            return unidades;

        } catch (ArithmeticException excepcion) {

            throw new IllegalArgumentException(
                "La cantidad debe ser un número "
                + "entero positivo válido"
            );
        }
    }

    // VALIDACIÓN DEL TOTAL

    // Comprueba que el total aceptado coincida
    // con el importe recalculado por el backend.
    private void verificarTotalAceptado(
            BigDecimal totalAceptado,
            BigDecimal totalCalculado) {

        BigDecimal aceptado =
            ReglasConfiguracion.importe(
                totalAceptado,
                false,
                "Total aceptado"
            );

        if (aceptado.compareTo(totalCalculado) != 0) {

            throw new IllegalStateException(
                "Las condiciones comerciales cambiaron. "
                + "Debe consultar nuevamente la cotización"
            );
        }
    }

    // CREACIÓN DEL ENCABEZADO

    // Conserva los importes definitivos calculados
    // durante la operación presencial.
    private Venta crearVenta(
            Usuario responsable,
            Usuario cliente,
            ResultadoComercial resultado) {

        Venta venta = new Venta();

        venta.setPedido(null);

        venta.setUsuarioCliente(cliente);

        venta.setUsuarioResponsable(
            responsable
        );

        venta.setVentaAnterior(null);

        venta.setTipoVenta(
            TipoVenta.PRESENCIAL
        );

        venta.setEstadoActual(
            EstadoVenta.REGISTRADA
        );

        venta.setSubtotalProductos(
            resultado.subtotalProductos()
        );

        venta.setTotalDescuentos(
            resultado.totalDescuentos()
        );

        // Las ventas presenciales no tienen domicilio
        // ni tarifa asociada a una entrega.
        venta.setTarifaEntrega(CERO);

        venta.setTotalBaseGravada(
            resultado.totalesTributarios()
                .totalBaseGravada()
        );

        venta.setTotalBaseExenta(
            resultado.totalesTributarios()
                .totalBaseExenta()
        );

        venta.setTotalBaseExcluida(
            resultado.totalesTributarios()
                .totalBaseExcluida()
        );

        venta.setTotalImpuestos(
            resultado.totalesTributarios()
                .totalImpuestos()
        );

        venta.setConfiguracionTributariaEntrega(null);

        venta.setClasificacionTributariaEntrega(null);

        venta.setPorcentajeImpuestoEntrega(null);

        venta.setBaseTributariaEntrega(CERO);

        venta.setImpuestoEntrega(CERO);

        venta.setTotalVenta(
            resultado.totalOperacion()
        );

        venta.setFechaVenta(
            ahora()
        );

        return venta;
    }

    // REGISTRO DE DETALLES

    // Conserva los productos vendidos, sus categorías,
    // cantidades, precios, descuentos e información tributaria.
    private Map<Long, DetalleVenta> registrarDetalles(
            Venta venta,
            List<LineaCalculada> lineas) {

        Map<Long, DetalleVenta> correspondencias =
            new HashMap<>();

        for (LineaCalculada calculada : lineas) {

            LineaBase linea =
                calculada.linea();

            var desglose =
                calculada.tributacion();

            Producto producto =
                entidades.find(
                    Producto.class,
                    linea.idProducto()
                );

            if (producto == null) {

                throw new EntityNotFoundException(
                    "Producto no encontrado"
                );
            }

            ConfiguracionTributaria tributaria =
                entidades.find(
                    ConfiguracionTributaria.class,
                    linea.idConfiguracionTributaria()
                );

            if (tributaria == null) {

                throw new EntityNotFoundException(
                    "Configuración tributaria no encontrada"
                );
            }

            DetalleVenta detalle =
                new DetalleVenta();

            detalle.setVenta(venta);

            // Las ventas presenciales no proceden
            // de un detalle de pedido.
            detalle.setDetallePedido(null);

            detalle.setProducto(producto);

            // Conserva la identidad de la categoría registrada
            // en la línea comercial calculada por el backend.
            // No recupera nuevamente la categoría del producto.
            detalle.setCategoria(
                entidades.getReference(
                    Categoria.class,
                    linea.idCategoria()
                )
            );

            detalle.setConfiguracionTributaria(
                tributaria
            );

            detalle.setNombreProducto(
                linea.nombreProducto()
            );

            // Conserva el nombre histórico de la categoría
            // independientemente de sus cambios posteriores.
            detalle.setNombreCategoria(
                linea.nombreCategoria()
            );

            detalle.setCantidadDeProductos(
                linea.cantidad()
            );

            detalle.setPrecioUnitario(
                linea.precioUnitario()
            );

            detalle.setSubtotal(
                calculada.subtotal()
            );

            detalle.setDescuentoAplicado(
                calculada.descuentoAplicado()
            );

            detalle.setClasificacionTributaria(
                desglose.clasificacion()
            );

            detalle.setPorcentajeImpuesto(
                desglose.porcentajeImpuesto()
            );

            detalle.setBaseTributaria(
                desglose.baseTributaria()
            );

            detalle.setValorImpuesto(
                desglose.valorImpuesto()
            );

            detalle.setTotalDetalle(
                calculada.totalDetalle()
            );

            detalle =
                detalles.saveAndFlush(detalle);

            if (correspondencias.putIfAbsent(
                    linea.idLinea(),
                    detalle) != null) {

                throw new IllegalStateException(
                    "Existe una línea comercial duplicada"
                );
            }
        }

        return correspondencias;
    }

    // REGISTRO DE PROMOCIONES

    // Conserva las promociones aplicadas a la venta,
    // independientemente de sus modificaciones futuras.
    private void registrarPromociones(
            Venta venta,
            List<PromocionCalculada> calculadas,
            Map<Long, DetalleVenta> correspondencias) {

        for (PromocionCalculada calculada : calculadas) {

            Promocion promocion =
                entidades.find(
                    Promocion.class,
                    calculada.idPromocion()
                );

            if (promocion == null) {

                throw new EntityNotFoundException(
                    "Promoción no encontrada"
                );
            }

            PromocionAplicadaVenta aplicada =
                new PromocionAplicadaVenta();

            aplicada.setVenta(venta);

            aplicada.setPromocion(promocion);

            // Una promoción presencial no procede
            // de una promoción aplicada a un pedido.
            aplicada.setPromocionAplicadaPedido(null);

            aplicada.setNombrePromocion(
                calculada.nombrePromocion()
            );

            aplicada.setTipoPromocion(
                TipoPromocion.PRECIO_POR_CANTIDAD
            );

            aplicada.setCantidadRequerida(
                calculada.cantidadRequerida()
            );

            aplicada.setPrecioUnitarioOriginal(
                calculada.precioUnitarioOriginal()
            );

            aplicada.setPrecioPromocional(
                calculada.precioPromocional()
            );

            aplicada.setPrioridadAplicada(
                calculada.prioridad()
            );

            aplicada.setCantidadGrupos(
                calculada.cantidadGrupos()
            );

            aplicada.setCantidadUnidadesBeneficiadas(
                calculada.cantidadUnidadesBeneficiadas()
            );

            aplicada.setSubtotalSinPromocion(
                calculada.subtotalSinPromocion()
            );

            aplicada.setTotalConPromocion(
                calculada.totalConPromocion()
            );

            aplicada.setDescuentoTotal(
                calculada.descuentoTotal()
            );

            aplicada =
                promociones.saveAndFlush(aplicada);

            registrarGrupos(
                aplicada,
                calculada.grupos(),
                correspondencias
            );
        }
    }

    // REGISTRO DE GRUPOS PROMOCIONALES

    // Conserva individualmente los grupos y las
    // unidades beneficiadas por cada promoción.
    private void registrarGrupos(
            PromocionAplicadaVenta aplicada,
            List<GrupoPromocional> grupos,
            Map<Long, DetalleVenta> correspondencias) {

        for (GrupoPromocional grupo : grupos) {

            for (AsignacionGrupo asignacion :
                    grupo.asignaciones()) {

                DetalleVenta detalle =
                    correspondencias.get(
                        asignacion.idLinea()
                    );

                if (detalle == null) {

                    throw new IllegalStateException(
                        "El grupo promocional referencia "
                        + "un detalle inexistente"
                    );
                }

                if (!detalle.getProducto()
                        .getIdProducto()
                        .equals(asignacion.idProducto())) {

                    throw new IllegalStateException(
                        "El producto del grupo promocional "
                        + "no coincide con el detalle"
                    );
                }

                DetallePromocionAplicadaVenta registro =
                    new DetallePromocionAplicadaVenta();

                registro.setPromocionAplicadaVenta(
                    aplicada
                );

                registro.setDetalleVenta(detalle);

                registro.setNumeroGrupo(
                    grupo.numeroGrupo()
                );

                registro.setCantidadUnidades(
                    asignacion.cantidadUnidades()
                );

                registro.setPrecioUnitarioOriginal(
                    asignacion.precioUnitarioOriginal()
                );

                registro.setSubtotalOriginal(
                    asignacion.subtotalOriginal()
                );

                registro.setDescuentoAsignado(
                    asignacion.descuentoAsignado()
                );

                registro.setTotalConDescuento(
                    asignacion.totalConDescuento()
                );

                detallesPromociones.save(registro);
            }
        }

        entidades.flush();
    }

    // RECUPERACIÓN DEL CLIENTE

    // Permite registrar ventas sin asociar un cliente.
    // Si se proporciona un identificador, comprueba
    // que corresponda a una cuenta de cliente válida.
    private Usuario recuperarCliente(
            Long idCliente) {

        if (idCliente == null) {

            return null;
        }

        ReglasConfiguracion.identificador(
            idCliente,
            "Cliente"
        );

        Usuario cliente =
            entidades.find(
                Usuario.class,
                idCliente,
                LockModeType.PESSIMISTIC_READ
            );

        if (cliente == null) {

            throw new EntityNotFoundException(
                "Cliente no encontrado"
            );
        }

        entidades.refresh(
            cliente,
            LockModeType.PESSIMISTIC_READ
        );

        if (cliente.getRol() == null
                || !"CLIENTE".equals(
                    cliente.getRol().getNombre())

                || !Boolean.TRUE.equals(
                    cliente.getEstaActivo())

                || !Boolean.TRUE.equals(
                    cliente.getCorreoVerificado())) {

            throw new IllegalArgumentException(
                "El usuario no corresponde "
                + "a un cliente habilitado"
            );
        }

        return cliente;
    }

    // VALIDACIÓN DEL RESPONSABLE

    // Comprueba que el usuario autenticado
    // tenga autorización para realizar ventas.
    private void verificarResponsable(
            Usuario responsable) {

        if (responsable == null
                || responsable.getRol() == null) {

            throw new IllegalStateException(
                "El responsable de la venta no es válido"
            );
        }

        String rol =
            responsable.getRol().getNombre();

        if (!"ADMINISTRADOR".equals(rol)
                && !"VENDEDOR".equals(rol)) {

            throw new org.springframework.security.access
                .AccessDeniedException(
                    "Acceso denegado"
                );
        }
    }

    // RESPUESTA DE LA OPERACIÓN

    // Devuelve los datos principales de la venta
    // sin exponer directamente las entidades JPA.
    private DatosVentaPresencial.VentaRegistrada
            construirRespuesta(
                Venta venta,
                BigDecimal totalPagado) {

        Long idCliente =
            venta.getUsuarioCliente() == null
                ? null
                : venta.getUsuarioCliente()
                    .getIdUsuario();

        return new DatosVentaPresencial.VentaRegistrada(
            venta.getIdVenta(),
            idCliente,
            venta.getUsuarioResponsable()
                .getIdUsuario(),
            venta.getSubtotalProductos(),
            venta.getTotalDescuentos(),
            venta.getTotalImpuestos(),
            venta.getTotalVenta(),
            totalPagado,
            venta.getFechaVenta()
        );
    }

    // FECHA Y HORA

    // Utiliza el reloj centralizado de la aplicación
    // y la zona horaria correspondiente a Colombia.
    private LocalDateTime ahora() {

        return LocalDateTime.ofInstant(
            reloj.instant(),
            ZONA_COLOMBIA
        ).withNano(0);
    }
}