package com.panclick.pedidos.service;

import java.util.HashMap;
import java.util.Map;

import jakarta.persistence.EntityManager;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.carrito.model.Carrito;
import com.panclick.carrito.model.EstadoCarrito;

import com.panclick.catalogo.model.Categoria;
import com.panclick.catalogo.model.Producto;
import com.panclick.catalogo.model.Promocion;
import com.panclick.catalogo.model.TipoPromocion;
import com.panclick.catalogo.model.MovimientoInventario;
import com.panclick.catalogo.model.TipoMovimientoInventario;

import com.panclick.configuracion.model.ConfiguracionTributaria;
import com.panclick.configuracion.service.EntregaService.EntregaValidada;

import com.panclick.pedidos.dto.DatosComercialesPedido.*;
import com.panclick.pedidos.model.*;

import com.panclick.usuarios.model.Usuario;

import com.panclick.ventas.model.EstadoPago;
import com.panclick.ventas.model.MetodoPago;

// Persiste los pedidos confirmados junto con sus detalles,
// promociones, movimientos de inventario e historial inicial.
//
// Conserva la identidad histórica de las categorías,
// los precios y las condiciones tributarias de cada línea.
@Service
public class PersistenciaPedidoService {

    // DEPENDENCIAS

    private final EntityManager entidades;

    // CONSTRUCTOR

    // Inyecta el contexto que comparte la transacción de confirmación.
    public PersistenciaPedidoService(EntityManager entidades) {
        this.entidades = entidades;
    }

    // REGISTRO DE PEDIDOS

    // Persiste el pedido dentro de una transacción existente.
    // No debe ejecutarse sin las validaciones y bloqueos previos.
    @Transactional(propagation = Propagation.MANDATORY)
    public Pedido registrar(
            Usuario cliente,
            Carrito carrito,
            MetodoPago metodoPago,
            EntregaValidada entrega,
            ResultadoComercial comercial) {

        if (cliente == null
                || carrito == null
                || entrega == null
                || comercial == null
                || metodoPago == null) {

            throw new IllegalArgumentException(
                "La información del pedido está incompleta"
            );
        }

        if (!cliente.getIdUsuario().equals(
                carrito.getUsuario().getIdUsuario())
                || carrito.getEstadoActual()
                    != EstadoCarrito.ACTIVO) {

            throw new IllegalStateException(
                "El carrito no está disponible para confirmar"
            );
        }

        // Construye y registra el encabezado del pedido.
        Pedido pedido = construirPedido(
            cliente,
            carrito,
            metodoPago,
            entrega,
            comercial
        );

        entidades.persist(pedido);

        // Registra las líneas y conserva su relación
        // con los identificadores internos del motor comercial.
        Map<Long, DetallePedido> detalles =
            registrarDetalles(
                pedido,
                comercial
            );

        // Registra las promociones y cada grupo beneficiado.
        registrarPromociones(
            pedido,
            comercial,
            detalles
        );

        // Descuenta las unidades y registra su trazabilidad.
        registrarSalidasInventario(
            pedido,
            cliente,
            comercial
        );

        // Registra el primer estado del pedido.
        registrarHistorialInicial(
            pedido,
            cliente
        );

        // El carrito conserva sus detalles históricos,
        // pero deja de estar disponible como carrito activo.
        carrito.setEstadoActual(
            EstadoCarrito.CONVERTIDO
        );

        // Fuerza la ejecución de las operaciones SQL
        // para detectar restricciones antes de finalizar.
        entidades.flush();

        return pedido;
    }

    // CONSTRUCCIÓN DEL ENCABEZADO

    // Copia las condiciones comerciales y de entrega
    // al encabezado histórico del pedido.
    private Pedido construirPedido(
            Usuario cliente,
            Carrito carrito,
            MetodoPago metodoPago,
            EntregaValidada entrega,
            ResultadoComercial comercial) {

        Pedido pedido = new Pedido();

        pedido.setUsuario(cliente);

        pedido.setCarrito(carrito);

        pedido.setMetodoPagoSeleccionado(metodoPago);

        pedido.setEstadoActual(
            EstadoPedido.PENDIENTE
        );

        // Seleccionar un método no significa
        // que exista un pago confirmado.
        pedido.setEstadoPago(
            EstadoPago.PENDIENTE
        );

        pedido.setConfiguracionEntrega(
            entrega.configuracion()
        );

        pedido.setFranjaEntrega(
            entrega.franja()
        );

        pedido.setModalidadEntrega(
            entrega.configuracion().getModalidadEntrega()
        );

        pedido.setFechaEntrega(
            entrega.fechaEntrega()
        );

        pedido.setHoraInicioEntrega(
            entrega.franja().getHoraInicio()
        );

        pedido.setHoraFinEntrega(
            entrega.franja().getHoraFin()
        );

        // Conserva los datos del receptor validados.
        var receptor = entrega.receptor();

        pedido.setNombreReceptor(
            receptor.nombreReceptor()
        );

        pedido.setTelefonoReceptor(
            receptor.telefonoReceptor()
        );

        pedido.setMunicipio(
            receptor.municipio()
        );

        pedido.setBarrio(
            receptor.barrio()
        );

        pedido.setDireccion(
            receptor.direccion()
        );

        pedido.setReferenciasEntrega(
            receptor.referenciasEntrega()
        );

        // Conserva los importes comerciales históricos.
        pedido.setSubtotalProductos(
            comercial.subtotalProductos()
        );

        pedido.setTotalDescuentos(
            comercial.totalDescuentos()
        );

        pedido.setTarifaEntrega(
            comercial.tarifaEntrega()
        );

        pedido.setTotalPedido(
            comercial.totalOperacion()
        );

        // Registra el desglose tributario consolidado.
        var totales = comercial.totalesTributarios();

        pedido.setTotalBaseGravada(
            totales.totalBaseGravada()
        );

        pedido.setTotalBaseExenta(
            totales.totalBaseExenta()
        );

        pedido.setTotalBaseExcluida(
            totales.totalBaseExcluida()
        );

        pedido.setTotalImpuestos(
            totales.totalImpuestos()
        );

        // Conserva la configuración tributaria
        // correspondiente a la tarifa de entrega.
        var tributacion = comercial.tributacionEntrega();

        if (tributacion.idConfiguracionTributaria() != null) {

            pedido.setConfiguracionTributariaEntrega(
                entidades.getReference(
                    ConfiguracionTributaria.class,
                    tributacion.idConfiguracionTributaria()
                )
            );
        }

        pedido.setClasificacionTributariaEntrega(
            tributacion.clasificacion()
        );

        pedido.setPorcentajeImpuestoEntrega(
            tributacion.porcentajeImpuesto()
        );

        pedido.setBaseTributariaEntrega(
            tributacion.baseTributaria()
        );

        pedido.setImpuestoEntrega(
            tributacion.valorImpuesto()
        );

        return pedido;
    }

    // REGISTRO DE DETALLES

    // Guarda cada línea comercial conservando su categoría,
    // precios, cantidades, descuentos y condiciones tributarias.
    private Map<Long, DetallePedido> registrarDetalles(
            Pedido pedido,
            ResultadoComercial comercial) {

        Map<Long, DetallePedido> detalles =
            new HashMap<>();

        for (LineaCalculada calculada :
                comercial.lineas()) {

            LineaBase linea = calculada.linea();

            var tributacion = calculada.tributacion();

            DetallePedido detalle = new DetallePedido();

            detalle.setPedido(pedido);

            detalle.setProducto(
                entidades.getReference(
                    Producto.class,
                    linea.idProducto()
                )
            );

            // Conserva la categoría histórica de la línea.
            // No consulta nuevamente la categoría actual del producto.
            detalle.setCategoria(
                entidades.getReference(
                    Categoria.class,
                    linea.idCategoria()
                )
            );

            detalle.setConfiguracionTributaria(
                entidades.getReference(
                    ConfiguracionTributaria.class,
                    linea.idConfiguracionTributaria()
                )
            );

            detalle.setNombreProducto(
                linea.nombreProducto()
            );

            // Conserva el nombre histórico de la categoría,
            // incluso si posteriormente cambia en el catálogo.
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

            detalle.setTotalDetalle(
                calculada.totalDetalle()
            );

            detalle.setClasificacionTributaria(
                tributacion.clasificacion()
            );

            detalle.setPorcentajeImpuesto(
                tributacion.porcentajeImpuesto()
            );

            detalle.setBaseTributaria(
                tributacion.baseTributaria()
            );

            detalle.setValorImpuesto(
                tributacion.valorImpuesto()
            );

            // Los detalles nuevos nacen vigentes según
            // la inicialización definida en DetallePedido.
            // No tienen fecha ni motivo de invalidación.
            entidades.persist(detalle);

            if (detalles.put(
                    linea.idLinea(),
                    detalle
                ) != null) {

                throw new IllegalStateException(
                    "Existe una línea comercial duplicada"
                );
            }
        }

        return detalles;
    }

    // REGISTRO DE PROMOCIONES

    // Conserva las condiciones históricas de cada
    // promoción aplicada durante la confirmación.
    private void registrarPromociones(
            Pedido pedido,
            ResultadoComercial comercial,
            Map<Long, DetallePedido> detalles) {

        for (PromocionCalculada calculada :
                comercial.promociones()) {

            PromocionAplicadaPedido aplicada =
                new PromocionAplicadaPedido();

            aplicada.setPedido(pedido);

            aplicada.setPromocion(
                entidades.getReference(
                    Promocion.class,
                    calculada.idPromocion()
                )
            );

            aplicada.setNombrePromocion(
                calculada.nombrePromocion()
            );

            aplicada.setTipoPromocion(
                TipoPromocion.PRECIO_POR_CANTIDAD
            );

            aplicada.setPrioridadAplicada(
                calculada.prioridad()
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

            aplicada.setCantidadGrupos(
                calculada.cantidadGrupos()
            );

            aplicada.setCantidadUnidadesBeneficiadas(
                calculada.cantidadUnidadesBeneficiadas()
            );

            aplicada.setSubtotalSinPromocion(
                calculada.subtotalSinPromocion()
            );

            aplicada.setDescuentoTotal(
                calculada.descuentoTotal()
            );

            aplicada.setTotalConPromocion(
                calculada.totalConPromocion()
            );

            // La entidad nace vigente y MySQL asigna
            // la fecha de aplicación.
            entidades.persist(aplicada);

            // Registra individualmente cada grupo
            // y las líneas que participaron en él.
            registrarGrupos(
                aplicada,
                calculada,
                detalles
            );
        }
    }

    // Registra los grupos promocionales de una modificación
    // usando los mismos contratos y validaciones del pedido inicial.
    @Transactional(propagation = Propagation.MANDATORY)
    public void registrarPromocionesCalculadas(
            Pedido pedido,
            ResultadoComercial comercial,
            Map<Long, DetallePedido> detalles) {

        if (pedido == null || comercial == null || detalles == null) {
            throw new IllegalArgumentException(
                "Los datos de las promociones son obligatorios"
            );
        }

        registrarPromociones(pedido, comercial, detalles);
    }

    // Registra las unidades beneficiadas dentro
    // de cada grupo promocional individual.
    private void registrarGrupos(
            PromocionAplicadaPedido aplicada,
            PromocionCalculada calculada,
            Map<Long, DetallePedido> detalles) {

        for (GrupoPromocional grupo :
                calculada.grupos()) {

            for (AsignacionGrupo asignacion :
                    grupo.asignaciones()) {

                DetallePedido detallePedido =
                    detalles.get(
                        asignacion.idLinea()
                    );

                if (detallePedido == null) {

                    throw new IllegalStateException(
                        "No existe el detalle beneficiado"
                    );
                }

                DetallePromocionAplicadaPedido detalle =
                    new DetallePromocionAplicadaPedido();

                detalle.setPromocionAplicada(
                    aplicada
                );

                detalle.setDetallePedido(
                    detallePedido
                );

                detalle.setNumeroGrupo(
                    grupo.numeroGrupo()
                );

                detalle.setCantidadUnidades(
                    asignacion.cantidadUnidades()
                );

                detalle.setPrecioUnitarioOriginal(
                    asignacion.precioUnitarioOriginal()
                );

                detalle.setSubtotalOriginal(
                    asignacion.subtotalOriginal()
                );

                detalle.setDescuentoAsignado(
                    asignacion.descuentoAsignado()
                );

                detalle.setTotalConDescuento(
                    asignacion.totalConDescuento()
                );

                entidades.persist(detalle);
            }
        }
    }

    // MOVIMIENTOS DE INVENTARIO

    // Descuenta las unidades confirmadas y registra
    // un movimiento de inventario por producto.
    private void registrarSalidasInventario(
            Pedido pedido,
            Usuario cliente,
            ResultadoComercial comercial) {

        Map<Long, Integer> cantidades =
            new java.util.TreeMap<>();

        for (LineaCalculada calculada :
                comercial.lineas()) {

            LineaBase linea = calculada.linea();

            // Este método solamente registra pedidos nuevos.
            // Las modificaciones tendrán su propia lógica.
            if (linea.origenPrecio()
                    != OrigenPrecio.VIGENTE) {

                throw new IllegalStateException(
                    "El pedido nuevo contiene líneas históricas"
                );
            }

            cantidades.merge(
                linea.idProducto(),
                linea.cantidad(),
                Math::addExact
            );
        }

        for (var entrada : cantidades.entrySet()) {

            Producto producto = entidades.find(
                Producto.class,
                entrada.getKey()
            );

            if (producto == null) {

                throw new IllegalStateException(
                    "El producto no existe"
                );
            }

            int cantidad = entrada.getValue();

            int anterior =
                producto.getCantidadDisponible();

            if (anterior < cantidad) {

                throw new IllegalStateException(
                    "El inventario disponible es insuficiente"
                );
            }

            int resultante = anterior - cantidad;

            producto.setCantidadDisponible(
                resultante
            );

            MovimientoInventario movimiento =
                new MovimientoInventario();

            movimiento.setProducto(producto);

            movimiento.setPedido(pedido);

            movimiento.setUsuarioResponsable(
                cliente
            );

            movimiento.setTipoMovimiento(
                TipoMovimientoInventario.SALIDA_PEDIDO
            );

            movimiento.setCantidad(cantidad);

            movimiento.setCantidadAnterior(
                anterior
            );

            movimiento.setCantidadResultante(
                resultante
            );

            movimiento.setMotivo(
                "Salida por confirmación del pedido"
            );

            entidades.persist(movimiento);
        }
    }

    // HISTORIAL INICIAL

    // Registra la creación del pedido en estado pendiente.
    private void registrarHistorialInicial(
            Pedido pedido,
            Usuario cliente) {

        HistorialEstadoPedido historial =
            new HistorialEstadoPedido();

        historial.setPedido(pedido);

        historial.setUsuarioResponsable(
            cliente
        );

        historial.setEstadoAnterior(null);

        historial.setEstadoNuevo(
            EstadoPedido.PENDIENTE
        );

        historial.setTipoCambio(
            TipoCambioEstadoPedido.REGISTRO_INICIAL
        );

        historial.setRolResponsable(
            RolResponsablePedido.CLIENTE
        );

        // MySQL registra fecha_cambio al insertar el historial.
        entidades.persist(historial);
    }
}
