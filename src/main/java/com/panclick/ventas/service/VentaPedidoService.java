package com.panclick.ventas.service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.panclick.catalogo.model.Categoria;
import com.panclick.catalogo.service.ActorCatalogo;

import com.panclick.configuracion.model.ClasificacionTributaria;
import com.panclick.configuracion.service.ReglasConfiguracion;
import com.panclick.configuracion.service.PoliticaTributariaPruebas;

import com.panclick.pedidos.model.Pedido;
import com.panclick.pedidos.model.DetallePedido;
import com.panclick.pedidos.model.EstadoPedido;
import com.panclick.pedidos.model.PromocionAplicadaPedido;
import com.panclick.pedidos.model.DetallePromocionAplicadaPedido;

import com.panclick.pedidos.repository.PedidoRepository;
import com.panclick.pedidos.repository.DetallePedidoRepository;

import com.panclick.usuarios.model.Usuario;

import com.panclick.ventas.dto.DatosPago;
import com.panclick.ventas.model.*;
import com.panclick.ventas.repository.*;

// Genera las ventas correspondientes a pedidos entregados.
//
// Conserva los valores históricos del pedido sin volver
// a calcular precios, promociones, impuestos o inventario.
//
// DT04: utiliza únicamente los detalles vigentes.
//
// DC15: conserva la identidad y el nombre histórico
// de la categoría registrada en cada detalle del pedido.
//
// Integra el registro automático de comprobantes comerciales
// y programa la generación del PDF después del COMMIT.
@Service
@PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR')")
@Transactional(propagation = Propagation.MANDATORY)
public class VentaPedidoService {

    // DEPENDENCIAS

    private final ActorCatalogo actores;
    private final PedidoRepository pedidos;
    private final DetallePedidoRepository detallesPedido;

    private final VentaRepository ventas;
    private final DetalleVentaRepository detallesVenta;

    private final PromocionAplicadaVentaRepository promocionesVenta;

    private final DetallePromocionAplicadaVentaRepository
        detallesPromocionVenta;

    private final IncidenciaPagoRepository incidencias;
    private final SaldoPedidoService saldos;
    private final HistorialVentaService historiales;

    // Coordina el registro automático del comprobante
    // y su generación después de confirmar la transacción.
    private final IntegracionComprobanteService comprobantes;

    private final EntityManager entidades;
    private final PoliticaTributariaPruebas politica;

    // CONSTANTES

    private static final BigDecimal CERO =
        new BigDecimal("0.00");

    // CONSTRUCTOR

    // Inyecta los componentes necesarios para generar
    // una venta completa a partir de un pedido entregado,
    // incluyendo su correspondiente comprobante comercial.
    public VentaPedidoService(
            ActorCatalogo actores,
            PedidoRepository pedidos,
            DetallePedidoRepository detallesPedido,
            VentaRepository ventas,
            DetalleVentaRepository detallesVenta,
            PromocionAplicadaVentaRepository promocionesVenta,
            DetallePromocionAplicadaVentaRepository
                detallesPromocionVenta,
            IncidenciaPagoRepository incidencias,
            SaldoPedidoService saldos,
            HistorialVentaService historiales,
            IntegracionComprobanteService comprobantes,
            EntityManager entidades,
            PoliticaTributariaPruebas politica) {

        this.actores = actores;
        this.pedidos = pedidos;
        this.detallesPedido = detallesPedido;

        this.ventas = ventas;
        this.detallesVenta = detallesVenta;

        this.promocionesVenta = promocionesVenta;

        this.detallesPromocionVenta =
            detallesPromocionVenta;

        this.incidencias = incidencias;
        this.saldos = saldos;
        this.historiales = historiales;
        this.comprobantes = comprobantes;
        this.entidades = entidades;
        this.politica = politica;
    }

    // GENERACIÓN AUTOMÁTICA DE VENTAS

    // Registra una venta inicial correspondiente
    // a un pedido entregado correctamente.
    public Venta generar(Long idPedido) {

        return generarInternamente(
            idPedido,
            null,
            null
        );
    }

    // GENERACIÓN DE VENTAS SUSTITUTIVAS

    // Registra una nueva venta cuando un pedido
    // previamente entregado vuelve a entregarse
    // después de una corrección administrativa.
    public Venta generarSustitucion(
            Long idPedido,
            Long idVentaAnterior,
            String motivo) {

        Long idAnterior =
            ReglasConfiguracion.identificador(
                idVentaAnterior,
                "Venta anterior"
            );

        String justificacion =
            ReglasConfiguracion.texto(
                motivo,
                1,
                500,
                "Motivo de sustitución"
            );

        return generarInternamente(
            idPedido,
            idAnterior,
            justificacion
        );
    }

    // PROCESO TRANSACCIONAL

    // Coordina la creación del encabezado, los detalles,
    // las promociones, el historial y el comprobante.
    //
    // Todas las operaciones de persistencia forman parte
    // de la misma transacción comercial.
    //
    // La generación física del PDF se programa después
    // del COMMIT para no revertir una venta válida
    // debido a un error de generación del archivo.
    private Venta generarInternamente(
            Long idPedido,
            Long idVentaAnterior,
            String motivo) {

        verificarTransaccion();

        Usuario responsable =
            actores.participantePedidos(true);

        Pedido pedido = bloquearPedido(idPedido);

        verificarAcceso(responsable, pedido);

        verificarEntrega(pedido);

        verificarSituacionFinanciera(pedido);

        // Impide generar dos ventas registradas
        // para un mismo pedido.
        List<Venta> ventasAnteriores =
            consultarVentasDelPedido(pedido);

        boolean existeRegistrada =
            ventasAnteriores.stream()
                .anyMatch(venta ->
                    venta.getEstadoActual()
                        == EstadoVenta.REGISTRADA
                );

        if (existeRegistrada) {

            throw new IllegalStateException(
                "El pedido ya tiene una venta registrada"
            );
        }

        Venta ventaAnterior = validarSustitucion(
            ventasAnteriores,
            idVentaAnterior
        );

        // DT04: recupera únicamente los detalles vigentes.
        // Los detalles invalidados permanecen almacenados
        // como evidencia histórica de las modificaciones.
        List<DetallePedido> detalles =
            detallesPedido
                .findByPedido_IdPedidoAndEstaVigenteTrueOrderByIdDetallePedidoAsc(
                    pedido.getIdPedido()
                );

        List<PromocionAplicadaPedido> promociones =
            consultarPromocionesVigentes(pedido);

        // Comprueba los importes antes de generar
        // cualquier registro comercial.
        validarImportesHistoricos(
            pedido,
            detalles,
            promociones
        );

        Venta venta = crearEncabezado(
            pedido,
            responsable,
            ventaAnterior
        );

        venta = ventas.saveAndFlush(venta);

        // Relaciona cada detalle histórico vigente
        // del pedido con el nuevo detalle de la venta.
        Map<Long, DetalleVenta> correspondencias =
            copiarDetalles(
                venta,
                detalles
            );

        copiarPromociones(
            venta,
            promociones,
            correspondencias
        );

        // Conserva la trazabilidad de la creación.
        if (ventaAnterior == null) {

            historiales.registrarInicial(
                venta,
                responsable
            );

        } else {

            historiales.registrarSustitucion(
                venta,
                ventaAnterior,
                responsable,
                motivo
            );
        }

        // Sincroniza los registros comerciales pendientes
        // antes de registrar el comprobante.
        entidades.flush();

        // Registra el comprobante dentro de la misma
        // transacción comercial de la venta.
        //
        // La generación del PDF se programa para después
        // de confirmar correctamente el COMMIT.
        //
        // Se aplica tanto a ventas iniciales
        // como a ventas sustitutivas.
        comprobantes.registrarYProgramar(venta);

        return venta;
    }

    // CREACIÓN DEL ENCABEZADO

    // Copia los importes históricos del pedido.
    // No consulta precios ni impuestos actuales.
    private Venta crearEncabezado(
            Pedido pedido,
            Usuario responsable,
            Venta ventaAnterior) {

        Venta venta = new Venta();

        venta.setPedido(pedido);

        venta.setUsuarioCliente(
            pedido.getUsuario()
        );

        venta.setUsuarioResponsable(responsable);

        venta.setVentaAnterior(ventaAnterior);

        venta.setTipoVenta(TipoVenta.EN_LINEA);

        venta.setEstadoActual(
            EstadoVenta.REGISTRADA
        );

        venta.setSubtotalProductos(
            pedido.getSubtotalProductos()
        );

        venta.setTotalDescuentos(
            pedido.getTotalDescuentos()
        );

        venta.setTarifaEntrega(
            pedido.getTarifaEntrega()
        );

        venta.setTotalBaseGravada(
            pedido.getTotalBaseGravada()
        );

        venta.setTotalBaseExenta(
            pedido.getTotalBaseExenta()
        );

        venta.setTotalBaseExcluida(
            pedido.getTotalBaseExcluida()
        );

        venta.setTotalImpuestos(
            pedido.getTotalImpuestos()
        );

        venta.setConfiguracionTributariaEntrega(
            pedido.getConfiguracionTributariaEntrega()
        );

        venta.setClasificacionTributariaEntrega(
            pedido.getClasificacionTributariaEntrega()
        );

        venta.setPorcentajeImpuestoEntrega(
            pedido.getPorcentajeImpuestoEntrega()
        );

        venta.setBaseTributariaEntrega(
            pedido.getBaseTributariaEntrega()
        );

        venta.setImpuestoEntrega(
            pedido.getImpuestoEntrega()
        );

        venta.setTotalVenta(
            pedido.getTotalPedido()
        );

        // La fecha comercial corresponde al momento
        // real en que se completó la entrega.
        venta.setFechaVenta(
            pedido.getFechaEntregaReal()
        );

        return venta;
    }

    // COPIA DE DETALLES HISTÓRICOS

    // Conserva cada línea vigente del pedido por separado.
    // Un mismo producto puede tener diferentes precios
    // históricos dentro de una misma operación.
    private Map<Long, DetalleVenta> copiarDetalles(
            Venta venta,
            List<DetallePedido> detalles) {

        Map<Long, DetalleVenta> correspondencias =
            new HashMap<>();

        for (DetallePedido origen : detalles) {

            // Impide incorporar líneas invalidadas
            // a una nueva venta.
            verificarDetalleVigente(origen);

            Categoria categoria =
                recuperarCategoriaHistorica(origen);

            DetalleVenta destino = new DetalleVenta();

            destino.setVenta(venta);

            destino.setDetallePedido(origen);

            destino.setProducto(
                origen.getProducto()
            );

            // DC15: utiliza la categoría histórica del pedido,
            // no la categoría actual del producto.
            destino.setCategoria(categoria);

            destino.setConfiguracionTributaria(
                origen.getConfiguracionTributaria()
            );

            destino.setNombreProducto(
                origen.getNombreProducto()
            );

            // Conserva el nombre histórico incluso si
            // la categoría fue renombrada posteriormente.
            destino.setNombreCategoria(
                origen.getNombreCategoria()
            );

            destino.setCantidadDeProductos(
                origen.getCantidadDeProductos()
            );

            destino.setPrecioUnitario(
                origen.getPrecioUnitario()
            );

            destino.setSubtotal(
                origen.getSubtotal()
            );

            destino.setDescuentoAplicado(
                origen.getDescuentoAplicado()
            );

            destino.setClasificacionTributaria(
                origen.getClasificacionTributaria()
            );

            destino.setPorcentajeImpuesto(
                origen.getPorcentajeImpuesto()
            );

            destino.setBaseTributaria(
                origen.getBaseTributaria()
            );

            destino.setValorImpuesto(
                origen.getValorImpuesto()
            );

            destino.setTotalDetalle(
                origen.getTotalDetalle()
            );

            destino =
                detallesVenta.saveAndFlush(destino);

            correspondencias.put(
                origen.getIdDetallePedido(),
                destino
            );
        }

        return correspondencias;
    }

    // VALIDACIÓN DE DETALLES VIGENTES

    // DT04: impide utilizar detalles invalidados
    // durante la generación de una venta.
    private void verificarDetalleVigente(
            DetallePedido detalle) {

        if (detalle == null
                || detalle.getIdDetallePedido() == null
                || !Boolean.TRUE.equals(
                    detalle.getEstaVigente())) {

            throw new IllegalStateException(
                "La venta requiere detalles vigentes del pedido"
            );
        }
    }

    // RECUPERACIÓN DE CATEGORÍAS HISTÓRICAS

    // DC15: recupera directamente la categoría registrada
    // en el detalle histórico del pedido.
    //
    // No utiliza la categoría actual del producto ni exige
    // que el nombre actual coincida con el nombre histórico.
    //
    // Si falta la identidad histórica, bloquea la operación
    // para evitar asignar una categoría incorrecta.
    private Categoria recuperarCategoriaHistorica(
            DetallePedido detalle) {

        Categoria categoria =
            detalle.getCategoria();

        if (categoria == null
                || categoria.getIdCategoria() == null
                || detalle.getNombreCategoria() == null
                || detalle.getNombreCategoria().isBlank()) {

            throw new IllegalStateException(
                "La categoría histórica del producto "
                + "requiere verificación"
            );
        }

        return categoria;
    }

    // COPIA DE PROMOCIONES

    // Conserva las promociones efectivamente aplicadas
    // al pedido, aunque hayan vencido posteriormente.
    private void copiarPromociones(
            Venta venta,
            List<PromocionAplicadaPedido> promociones,
            Map<Long, DetalleVenta> correspondencias) {

        Map<Long, BigDecimal> descuentosPorDetalle =
            new HashMap<>();

        Map<Long, Long> unidadesPorDetalle =
            new HashMap<>();

        for (PromocionAplicadaPedido origen : promociones) {

            PromocionAplicadaVenta destino =
                new PromocionAplicadaVenta();

            destino.setVenta(venta);

            destino.setPromocion(
                origen.getPromocion()
            );

            destino.setPromocionAplicadaPedido(origen);

            destino.setNombrePromocion(
                origen.getNombrePromocion()
            );

            destino.setTipoPromocion(
                origen.getTipoPromocion()
            );

            destino.setCantidadRequerida(
                origen.getCantidadRequerida()
            );

            destino.setPrecioUnitarioOriginal(
                origen.getPrecioUnitarioOriginal()
            );

            destino.setPrecioPromocional(
                origen.getPrecioPromocional()
            );

            destino.setPrioridadAplicada(
                origen.getPrioridadAplicada()
            );

            destino.setCantidadGrupos(
                origen.getCantidadGrupos()
            );

            destino.setCantidadUnidadesBeneficiadas(
                origen.getCantidadUnidadesBeneficiadas()
            );

            destino.setSubtotalSinPromocion(
                origen.getSubtotalSinPromocion()
            );

            destino.setTotalConPromocion(
                origen.getTotalConPromocion()
            );

            destino.setDescuentoTotal(
                origen.getDescuentoTotal()
            );

            destino =
                promocionesVenta.saveAndFlush(destino);

            copiarGruposPromocionales(
                origen,
                destino,
                correspondencias,
                descuentosPorDetalle,
                unidadesPorDetalle
            );
        }

        // Comprueba que los descuentos asignados
        // coincidan con los descuentos de cada línea.
        for (DetalleVenta detalle :
                correspondencias.values()) {

            Long idDetalle =
                detalle.getIdDetalleVenta();

            BigDecimal descuento =
                descuentosPorDetalle.getOrDefault(
                    idDetalle,
                    CERO
                );

            verificarIgualdad(
                descuento,
                detalle.getDescuentoAplicado(),
                "Descuento histórico del detalle"
            );

            long unidades =
                unidadesPorDetalle.getOrDefault(
                    idDetalle,
                    0L
                );

            if (unidades >
                    detalle.getCantidadDeProductos()) {

                throw new IllegalStateException(
                    "Las promociones utilizan más unidades "
                    + "de las incluidas en el detalle"
                );
            }
        }
    }

    // COPIA DE GRUPOS PROMOCIONALES

    // Conserva el número individual de cada grupo
    // y las unidades que participaron en él.
    private void copiarGruposPromocionales(
            PromocionAplicadaPedido origen,
            PromocionAplicadaVenta destino,
            Map<Long, DetalleVenta> correspondencias,
            Map<Long, BigDecimal> descuentosPorDetalle,
            Map<Long, Long> unidadesPorDetalle) {

        List<DetallePromocionAplicadaPedido> grupos =
            consultarGrupos(origen);

        if (grupos.isEmpty()) {

            throw new IllegalStateException(
                "La promoción no tiene grupos históricos"
            );
        }

        Map<Integer, Long> cantidadesPorGrupo =
            new HashMap<>();

        Map<Integer, BigDecimal> totalesPorGrupo =
            new HashMap<>();

        BigDecimal descuentoAcumulado = CERO;

        for (DetallePromocionAplicadaPedido grupo : grupos) {

            // Una promoción vigente no puede utilizar
            // una línea invalidada del pedido.
            verificarDetalleVigente(
                grupo.getDetallePedido()
            );

            Long idDetallePedido =
                grupo.getDetallePedido()
                    .getIdDetallePedido();

            DetalleVenta detalle =
                correspondencias.get(idDetallePedido);

            if (detalle == null) {

                throw new IllegalStateException(
                    "La promoción referencia un detalle "
                    + "que no pertenece a la venta"
                );
            }

            Integer numeroGrupo =
                grupo.getNumeroGrupo();

            if (numeroGrupo == null
                    || numeroGrupo < 1
                    || numeroGrupo >
                        origen.getCantidadGrupos()) {

                throw new IllegalStateException(
                    "La numeración del grupo no es válida"
                );
            }

            verificarIgualdad(
                grupo.getPrecioUnitarioOriginal(),
                detalle.getPrecioUnitario(),
                "Precio histórico promocional"
            );

            verificarIgualdad(
                grupo.getPrecioUnitarioOriginal(),
                origen.getPrecioUnitarioOriginal(),
                "Precio original del grupo"
            );

            DetallePromocionAplicadaVenta nuevo =
                new DetallePromocionAplicadaVenta();

            nuevo.setPromocionAplicadaVenta(destino);

            nuevo.setDetalleVenta(detalle);

            nuevo.setNumeroGrupo(numeroGrupo);

            nuevo.setCantidadUnidades(
                grupo.getCantidadUnidades()
            );

            nuevo.setPrecioUnitarioOriginal(
                grupo.getPrecioUnitarioOriginal()
            );

            nuevo.setSubtotalOriginal(
                grupo.getSubtotalOriginal()
            );

            nuevo.setDescuentoAsignado(
                grupo.getDescuentoAsignado()
            );

            nuevo.setTotalConDescuento(
                grupo.getTotalConDescuento()
            );

            detallesPromocionVenta.save(nuevo);

            cantidadesPorGrupo.merge(
                numeroGrupo,
                grupo.getCantidadUnidades().longValue(),
                Long::sum
            );

            totalesPorGrupo.merge(
                numeroGrupo,
                grupo.getTotalConDescuento(),
                BigDecimal::add
            );

            descuentosPorDetalle.merge(
                detalle.getIdDetalleVenta(),
                grupo.getDescuentoAsignado(),
                BigDecimal::add
            );

            unidadesPorDetalle.merge(
                detalle.getIdDetalleVenta(),
                grupo.getCantidadUnidades().longValue(),
                Long::sum
            );

            descuentoAcumulado =
                descuentoAcumulado.add(
                    grupo.getDescuentoAsignado()
                );
        }

        // Comprueba que todos los grupos esperados
        // estén presentes en el historial.
        if (cantidadesPorGrupo.size()
                != origen.getCantidadGrupos()) {

            throw new IllegalStateException(
                "La cantidad de grupos no coincide"
            );
        }

        for (Map.Entry<Integer, Long> grupo :
                cantidadesPorGrupo.entrySet()) {

            if (grupo.getValue().longValue()
                    != origen.getCantidadRequerida()
                        .longValue()) {

                throw new IllegalStateException(
                    "La cantidad de unidades del grupo "
                    + "no coincide con la promoción"
                );
            }

            verificarIgualdad(
                totalesPorGrupo.get(grupo.getKey()),
                origen.getPrecioPromocional(),
                "Total del grupo promocional"
            );
        }

        verificarIgualdad(
            descuentoAcumulado,
            origen.getDescuentoTotal(),
            "Descuento total de la promoción"
        );
    }

    // VALIDACIÓN DE IMPORTES HISTÓRICOS

    // Comprueba que los detalles vigentes, descuentos
    // y bases tributarias coincidan con el encabezado
    // actualizado del pedido.
    private void validarImportesHistoricos(
            Pedido pedido,
            List<DetallePedido> detalles,
            List<PromocionAplicadaPedido> promociones) {

        if (detalles.isEmpty()) {

            throw new IllegalStateException(
                "El pedido no tiene productos vigentes"
            );
        }

        BigDecimal subtotal = CERO;
        BigDecimal descuentos = CERO;
        BigDecimal impuestos = CERO;
        BigDecimal bases = CERO;

        BigDecimal basePendiente =
            pedido.getClasificacionTributariaEntrega()
                == ClasificacionTributaria.PENDIENTE_VALIDACION
                    ? pedido.getBaseTributariaEntrega()
                    : CERO;

        BigDecimal totalDetalles = CERO;

        for (DetallePedido detalle : detalles) {

            verificarDetalleVigente(detalle);

            // Verifica la existencia de la categoría histórica
            // antes de persistir el encabezado de la venta.
            recuperarCategoriaHistorica(detalle);

            verificarClasificacionTributaria(
                detalle.getClasificacionTributaria()
            );

            verificarIgualdad(
                detalle.getPrecioUnitario().multiply(
                    BigDecimal.valueOf(
                        detalle.getCantidadDeProductos()
                    )
                ),
                detalle.getSubtotal(),
                "Subtotal del detalle"
            );

            verificarIgualdad(
                detalle.getSubtotal().subtract(
                    detalle.getDescuentoAplicado()
                ),
                detalle.getTotalDetalle(),
                "Total del detalle"
            );

            verificarIgualdad(
                detalle.getBaseTributaria().add(
                    detalle.getValorImpuesto()
                ),
                detalle.getTotalDetalle(),
                "Desglose tributario del detalle"
            );

            subtotal = subtotal.add(
                detalle.getSubtotal()
            );

            descuentos = descuentos.add(
                detalle.getDescuentoAplicado()
            );

            impuestos = impuestos.add(
                detalle.getValorImpuesto()
            );

            // Conserva el tratamiento tributario
            // autorizado para el entorno de pruebas.
            if (detalle.getClasificacionTributaria()
                    == ClasificacionTributaria.PENDIENTE_VALIDACION) {

                basePendiente = basePendiente.add(
                    detalle.getBaseTributaria()
                );
            }

            bases = bases.add(
                detalle.getBaseTributaria()
            );

            totalDetalles = totalDetalles.add(
                detalle.getTotalDetalle()
            );
        }

        BigDecimal descuentosPromocionales =
            promociones.stream()
                .map(
                    PromocionAplicadaPedido::getDescuentoTotal
                )
                .reduce(CERO, BigDecimal::add);

        verificarIgualdad(
            subtotal,
            pedido.getSubtotalProductos(),
            "Subtotal histórico del pedido"
        );

        verificarIgualdad(
            descuentos,
            pedido.getTotalDescuentos(),
            "Descuentos históricos del pedido"
        );

        verificarIgualdad(
            descuentosPromocionales,
            descuentos,
            "Descuentos promocionales"
        );

        if (pedido.getTarifaEntrega().signum() > 0) {

            verificarClasificacionTributaria(
                pedido.getClasificacionTributariaEntrega()
            );
        }

        verificarIgualdad(
            pedido.getBaseTributariaEntrega().add(
                pedido.getImpuestoEntrega()
            ),
            pedido.getTarifaEntrega(),
            "Desglose tributario de entrega"
        );

        verificarIgualdad(
            impuestos.add(pedido.getImpuestoEntrega()),
            pedido.getTotalImpuestos(),
            "Impuestos históricos del pedido"
        );

        BigDecimal basesEncabezado =
            pedido.getTotalBaseGravada()
                .add(pedido.getTotalBaseExenta())
                .add(pedido.getTotalBaseExcluida())
                .add(basePendiente);

        verificarIgualdad(
            bases.add(pedido.getBaseTributariaEntrega()),
            basesEncabezado,
            "Bases tributarias históricas"
        );

        verificarIgualdad(
            totalDetalles.add(pedido.getTarifaEntrega()),
            pedido.getTotalPedido(),
            "Total histórico del pedido"
        );

        verificarIgualdad(
            basesEncabezado.add(
                pedido.getTotalImpuestos()
            ),
            pedido.getTotalPedido(),
            "Total tributario del pedido"
        );
    }

    // VALIDACIÓN TRIBUTARIA

    // Impide generar ventas reales con configuraciones
    // tributarias que todavía no han sido validadas.
    private void verificarClasificacionTributaria(
            ClasificacionTributaria clasificacion) {

        if (clasificacion == null) {

            throw new IllegalStateException(
                "La clasificación tributaria es obligatoria"
            );
        }

        if (clasificacion ==
                ClasificacionTributaria.PENDIENTE_VALIDACION) {

            if (!politica.permitePendiente()) {

                throw new IllegalStateException(
                    "La clasificación tributaria "
                    + "requiere validación"
                );
            }
        }
    }

    // VALIDACIÓN FINANCIERA

    // Exige el pago completo y la ausencia
    // de devoluciones pendientes.
    private void verificarSituacionFinanciera(
            Pedido pedido) {

        DatosPago.Saldo saldo =
            saldos.calcular(pedido);

        verificarIgualdad(
            saldo.valorNetoRecibido(),
            pedido.getTotalPedido(),
            "Pago completo del pedido"
        );

        if (saldo.totalDevolucionesPendientes()
                .signum() != 0) {

            throw new IllegalStateException(
                "El pedido tiene devoluciones pendientes"
            );
        }

        if (pedido.getEstadoPago() != EstadoPago.PAGADO) {

            throw new IllegalStateException(
                "El estado financiero del pedido "
                + "no corresponde a un pago completo"
            );
        }

        if (incidencias.existsByPedidoConIncidenciaActiva(
                pedido.getIdPedido())) {

            throw new IllegalStateException(
                "El pedido tiene una incidencia financiera activa"
            );
        }
    }

    // VALIDACIÓN DE ENTREGA

    // Comprueba que el pedido se encuentre entregado
    // y tenga registrada su fecha real de entrega.
    private void verificarEntrega(Pedido pedido) {

        if (pedido.getEstadoActual()
                != EstadoPedido.ENTREGADO
                || pedido.getFechaEntregaReal() == null) {

            throw new IllegalStateException(
                "El pedido debe encontrarse entregado"
            );
        }
    }

    // VALIDACIÓN DE SUSTITUCIONES

    // Impide crear una nueva venta sin conservar
    // la relación con la venta anulada correspondiente.
    private Venta validarSustitucion(
            List<Venta> anteriores,
            Long idVentaAnterior) {

        if (idVentaAnterior == null) {

            if (!anteriores.isEmpty()) {

                throw new IllegalStateException(
                    "El pedido requiere una venta sustitutiva"
                );
            }

            return null;
        }

        Venta anterior = anteriores.stream()
            .filter(venta ->
                Objects.equals(
                    venta.getIdVenta(),
                    idVentaAnterior
                )
            )
            .findFirst()
            .orElseThrow(() ->
                new EntityNotFoundException(
                    "Venta anterior no encontrada"
                )
            );

        if (anterior.getEstadoActual()
                != EstadoVenta.ANULADA) {

            throw new IllegalStateException(
                "La venta anterior debe estar anulada"
            );
        }

        boolean yaSustituida = anteriores.stream()
            .anyMatch(venta ->
                venta.getVentaAnterior() != null
                    && Objects.equals(
                        venta.getVentaAnterior().getIdVenta(),
                        idVentaAnterior
                    )
            );

        if (yaSustituida) {

            throw new IllegalStateException(
                "La venta anterior ya tiene una sustitución"
            );
        }

        return anterior;
    }

    // CONSULTAS INTERNAS

    // Recupera las ventas históricas del pedido.
    private List<Venta> consultarVentasDelPedido(
            Pedido pedido) {

        return entidades.createQuery(
            """
            SELECT v
            FROM Venta v
            WHERE v.pedido.idPedido = :idPedido
            ORDER BY v.idVenta ASC
            """,
            Venta.class
        )
        .setParameter(
            "idPedido",
            pedido.getIdPedido()
        )
        .getResultList();
    }

    // Recupera únicamente las promociones que continúan
    // vigentes dentro del historial del pedido.
    //
    // No se consulta la vigencia comercial actual
    // de la promoción original del catálogo.
    private List<PromocionAplicadaPedido>
            consultarPromocionesVigentes(Pedido pedido) {

        return entidades.createQuery(
            """
            SELECT p
            FROM PromocionAplicadaPedido p
            WHERE p.pedido.idPedido = :idPedido
              AND p.estaVigente = true
            ORDER BY p.idPromocionAplicada ASC
            """,
            PromocionAplicadaPedido.class
        )
        .setParameter(
            "idPedido",
            pedido.getIdPedido()
        )
        .getResultList();
    }

    // Recupera los grupos individuales de una
    // promoción histórica aplicada al pedido.
    private List<DetallePromocionAplicadaPedido>
            consultarGrupos(
                PromocionAplicadaPedido promocion) {

        return entidades.createQuery(
            """
            SELECT d
            FROM DetallePromocionAplicadaPedido d
            WHERE d.promocionAplicada = :promocion
            ORDER BY d.numeroGrupo ASC,
                     d.idDetallePromocionAplicada ASC
            """,
            DetallePromocionAplicadaPedido.class
        )
        .setParameter(
            "promocion",
            promocion
        )
        .getResultList();
    }

    // BLOQUEO DEL PEDIDO

    // Impide generar ventas concurrentes
    // sobre el mismo pedido.
    private Pedido bloquearPedido(Long idPedido) {

        Long id = ReglasConfiguracion.identificador(
            idPedido,
            "Pedido"
        );

        return pedidos.buscarPorIdConBloqueo(id)
            .orElseThrow(() ->
                new EntityNotFoundException(
                    "Pedido no encontrado"
                )
            );
    }

    // CONTROL DE ACCESO

    // El administrador puede gestionar cualquier pedido.
    // El vendedor únicamente los pedidos asignados.
    private void verificarAcceso(
            Usuario responsable,
            Pedido pedido) {

        String rol =
            responsable.getRol().getNombre();

        if ("ADMINISTRADOR".equals(rol)) {

            return;
        }

        if ("VENDEDOR".equals(rol)
                && pedido.getUsuarioResponsable() != null
                && Objects.equals(
                    pedido.getUsuarioResponsable()
                        .getIdUsuario(),
                    responsable.getIdUsuario()
                )) {

            return;
        }

        throw new AccessDeniedException(
            "Acceso denegado"
        );
    }

    // VALIDACIÓN TRANSACCIONAL

    // Exige una transacción activa de escritura
    // con aislamiento READ_COMMITTED.
    private void verificarTransaccion() {

        Integer aislamiento =
            TransactionSynchronizationManager
                .getCurrentTransactionIsolationLevel();

        if (!TransactionSynchronizationManager
                    .isActualTransactionActive()

                || TransactionSynchronizationManager
                    .isCurrentTransactionReadOnly()

                || !Objects.equals(
                    aislamiento,
                    java.sql.Connection
                        .TRANSACTION_READ_COMMITTED
                )) {

            throw new IllegalStateException(
                "La generación de ventas requiere una "
                + "transacción de escritura READ_COMMITTED"
            );
        }
    }

    // COMPARACIÓN DE IMPORTES

    // Compara valores monetarios sin depender
    // de la cantidad de decimales de BigDecimal.
    private void verificarIgualdad(
            BigDecimal valor,
            BigDecimal esperado,
            String concepto) {

        if (valor == null
                || esperado == null
                || valor.compareTo(esperado) != 0) {

            throw new IllegalStateException(
                concepto + " no coincide"
            );
        }
    }
}