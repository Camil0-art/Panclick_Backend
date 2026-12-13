package com.panclick.pedidos.service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.catalogo.service.ActorCatalogo;
import com.panclick.configuracion.model.ConfiguracionTributaria;
import com.panclick.pedidos.dto.DatosComercialesPedido.*;
import com.panclick.pedidos.dto.DatosModificacionPedido.*;
import com.panclick.pedidos.model.*;
import com.panclick.pedidos.repository.*;
import com.panclick.usuarios.model.Usuario;
import com.panclick.pedidos.service.InventarioPedidoService;
import com.panclick.ventas.service.SaldoPedidoService;
import com.panclick.ventas.service.DevolucionPedidoService;

// Orquesta propuestas, aceptación del cliente y persistencia
// transaccional de modificaciones de pedidos pendientes.
@Service
public class ModificacionPedidoService {

    // DEPENDENCIAS
    private final ActorCatalogo actores;
    private final PedidoRepository pedidos;
    private final DetallePedidoRepository detalles;
    private final CalculoModificacionPedidoService validador;
    private final CalculoComercialPedidoService calculo;
    private final CotizacionModificacionService cotizaciones;
    private final InventarioPedidoService inventario;
    private final SaldoPedidoService saldos;
    private final DevolucionPedidoService devoluciones;
    private final HistorialModificacionPedidoRepository historiales;
    private final PromocionAplicadaPedidoRepository promocionesAplicadas;
    private final PersistenciaPedidoService persistencia;
    private final EntityManager entidades;
    private final Clock reloj;

    // CONSTRUCTOR
    public ModificacionPedidoService(
            ActorCatalogo actores, PedidoRepository pedidos,
            DetallePedidoRepository detalles,
            CalculoModificacionPedidoService validador,
            CalculoComercialPedidoService calculo,
            CotizacionModificacionService cotizaciones,
            InventarioPedidoService inventario,
            SaldoPedidoService saldos,
            DevolucionPedidoService devoluciones,
            HistorialModificacionPedidoRepository historiales,
            PromocionAplicadaPedidoRepository promocionesAplicadas,
            PersistenciaPedidoService persistencia,
            EntityManager entidades, Clock reloj) {
        this.actores = actores;
        this.pedidos = pedidos;
        this.detalles = detalles;
        this.validador = validador;
        this.calculo = calculo;
        this.cotizaciones = cotizaciones;
        this.inventario = inventario;
        this.saldos = saldos;
        this.devoluciones = devoluciones;
        this.historiales = historiales;
        this.promocionesAplicadas = promocionesAplicadas;
        this.persistencia = persistencia;
        this.entidades = entidades;
        this.reloj = reloj;
    }

    // COTIZACIÓN
    @Transactional(readOnly = true)
    public Cotizacion cotizar(Long idPedido, Solicitud solicitud,
            HttpServletRequest request) {
        Usuario actor = actores.participantePedidos(false);
        Pedido pedido = pedidos.findById(idPedido).orElseThrow(
            () -> new EntityNotFoundException("Pedido no encontrado"));
        autorizar(pedido, actor);
        var validada = validador.validar(pedido, solicitud);
        List<LineaBase> lineas = new ArrayList<>();
        long idLinea = 1;
        for (var conservada : validada.conservadas()) {
            lineas.add(calculo.construirLineaHistorica(idLinea++,
                conservada.detalle(), conservada.cantidad()));
        }
        for (var adicional : solicitud.adicionales()) {
            lineas.add(calculo.construirLineaAdicional(idLinea++,
                adicional.idProducto(), adicional.cantidad()));
        }
        ResultadoComercial nuevo = calculo.calcular(lineas,
            pedido.getTarifaEntrega(), pedido.getConfiguracionTributariaEntrega());
        validarMinimo(pedido, nuevo);
        var saldo = saldos.calcular(pedido);
        String fingerprint = huella(pedido);
        String session = sesion(request);
        return cotizaciones.emitir(new CotizacionModificacionService.Contenido(
            pedido.getIdPedido(), pedido.getUsuario().getIdUsuario(),
            actor.getIdUsuario(), actor.getRol().getNombre(), solicitud,
            fingerprint, pedido.getTotalPedido(), saldo.saldoPendiente(),
            saldo.excedentePorDevolver(), nuevo), session);
    }

    // CONSULTA Y ACEPTACIÓN
    @Transactional(readOnly = true)
    public List<Cotizacion> consultar(Long idPedido, HttpServletRequest request) {
        Usuario actor = actores.participantePedidos(false);
        Pedido pedido = pedidos.findById(idPedido).orElseThrow(
            () -> new EntityNotFoundException("Pedido no encontrado"));
        autorizarCliente(pedido, actor);
        return cotizaciones.consultar(idPedido, actor.getIdUsuario(), sesion(request));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Resultado aceptar(Long idPedido, Aceptacion solicitud,
            HttpServletRequest request) {
        Usuario cliente = actores.participantePedidos(true);
        Pedido pedido = pedidos.buscarPorIdConBloqueo(idPedido).orElseThrow(
            () -> new EntityNotFoundException("Pedido no encontrado"));
        autorizarCliente(pedido, cliente);
        if (solicitud == null || !Boolean.TRUE.equals(solicitud.aceptaCondiciones()))
            throw new IllegalArgumentException("La aceptación es obligatoria");
        var reserva = cotizaciones.reservar(solicitud.identificadorCotizacion(),
            idPedido, cliente.getIdUsuario(), sesion(request));
        var contenido = reserva.contenido();
        if (!huella(pedido).equals(contenido.huellaPedido())) {
            cotizaciones.invalidar(reserva);
            throw new IllegalStateException("Las condiciones cambiaron; solicite una nueva cotización");
        }
        var validada = validador.validar(pedido, contenido.solicitud());
        List<LineaBase> lineasActuales = new ArrayList<>();
        long secuencia = 1;
        for (var conservada : validada.conservadas())
            lineasActuales.add(calculo.construirLineaHistorica(secuencia++,
                conservada.detalle(), conservada.cantidad()));
        for (var adicional : contenido.solicitud().adicionales())
            lineasActuales.add(calculo.construirLineaAdicional(secuencia++,
                adicional.idProducto(), adicional.cantidad()));
        ResultadoComercial comercial = calculo.calcular(lineasActuales,
            pedido.getTarifaEntrega(), pedido.getConfiguracionTributariaEntrega());
        validarMinimo(pedido, comercial);
        if (!huellaComercial(contenido.comercial()).equals(huellaComercial(comercial))) {
            cotizaciones.invalidar(reserva);
            throw new IllegalStateException("Las condiciones comerciales cambiaron; solicite una nueva cotización");
        }
        var lineas = comercial.lineas();
        var saldo = saldos.calcular(pedido);
        BigDecimal subtotalAnterior = pedido.getSubtotalProductos();
        BigDecimal descuentosAnteriores = pedido.getTotalDescuentos();
        BigDecimal tarifaAnterior = pedido.getTarifaEntrega();
        if (pedido.getEstadoActual() != EstadoPedido.PENDIENTE)
            throw new IllegalStateException("El pedido ya no admite modificaciones");
        if (saldo.totalDevolucionesPendientes().signum() > 0)
            throw new IllegalStateException("El pedido tiene una devolución pendiente de gestión");

        // Ajusta existencias bajo el mismo orden de bloqueo de productos.
        inventario.ajustar(pedido, cliente, validada.cantidadesAnteriores(),
            validada.cantidadesNuevas(), contenido.solicitud().motivo());
        LocalDateTime ahora = LocalDateTime.now(reloj);
        Map<Long, DetallePedido> porId = new java.util.HashMap<>();
        for (DetallePedido detalle : detalles.buscarVigentesConBloqueo(idPedido)) {
            detalle.invalidar(ahora, contenido.solicitud().motivo());
        }
        for (LineaCalculada calculada : lineas) {
            LineaBase base = calculada.linea();
            DetallePedido detalle = new DetallePedido();
            detalle.setPedido(pedido);
            detalle.setProducto(entidades.getReference(com.panclick.catalogo.model.Producto.class, base.idProducto()));
            detalle.setCategoria(entidades.getReference(com.panclick.catalogo.model.Categoria.class, base.idCategoria()));
            detalle.setConfiguracionTributaria(entidades.getReference(ConfiguracionTributaria.class, base.idConfiguracionTributaria()));
            detalle.setNombreProducto(base.nombreProducto());
            detalle.setNombreCategoria(base.nombreCategoria());
            detalle.setCantidadDeProductos(base.cantidad());
            detalle.setPrecioUnitario(base.precioUnitario());
            detalle.setSubtotal(calculada.subtotal());
            detalle.setDescuentoAplicado(calculada.descuentoAplicado());
            detalle.setClasificacionTributaria(calculada.tributacion().clasificacion());
            detalle.setPorcentajeImpuesto(calculada.tributacion().porcentajeImpuesto());
            detalle.setBaseTributaria(calculada.tributacion().baseTributaria());
            detalle.setValorImpuesto(calculada.tributacion().valorImpuesto());
            detalle.setTotalDetalle(calculada.totalDetalle());
            entidades.persist(detalle);
            porId.put(base.idLinea(), detalle);
        }
        for (PromocionAplicadaPedido promocion : promocionesAplicadas
                .findByPedido_IdPedidoAndEstaVigenteTrueOrderByPrioridadAplicadaAscIdPromocionAplicadaAsc(idPedido)) {
            promocion.invalidar(ahora, contenido.solicitud().motivo());
        }
        persistencia.registrarPromocionesCalculadas(pedido, contenido.comercial(), porId);
        pedido.setSubtotalProductos(comercial.subtotalProductos());
        pedido.setTotalDescuentos(comercial.totalDescuentos());
        pedido.setTarifaEntrega(comercial.tarifaEntrega());
        pedido.setTotalBaseGravada(comercial.totalesTributarios().totalBaseGravada());
        pedido.setTotalBaseExenta(comercial.totalesTributarios().totalBaseExenta());
        pedido.setTotalBaseExcluida(comercial.totalesTributarios().totalBaseExcluida());
        pedido.setTotalImpuestos(comercial.totalesTributarios().totalImpuestos());
        pedido.setClasificacionTributariaEntrega(
            comercial.tributacionEntrega().clasificacion());
        pedido.setPorcentajeImpuestoEntrega(
            comercial.tributacionEntrega().porcentajeImpuesto());
        pedido.setBaseTributariaEntrega(
            comercial.tributacionEntrega().baseTributaria());
        pedido.setImpuestoEntrega(
            comercial.tributacionEntrega().valorImpuesto());
        pedido.setTotalPedido(comercial.totalOperacion());
        if (saldos.calcular(pedido).excedentePorDevolver().signum() > 0)
            devoluciones.conciliarModificacion(pedido, contenido.solicitud().motivo());
        var saldoNuevo = saldos.actualizarEstado(pedido);
        HistorialModificacionPedido historial = new HistorialModificacionPedido();
        historial.setPedido(pedido);
        historial.setUsuarioResponsable(entidades.getReference(Usuario.class, contenido.idProponente()));
        historial.setRolResponsable(RolResponsablePedido.valueOf(contenido.rolProponente()));
        historial.setTipoModificacion(TipoModificacionPedido.PRODUCTOS);
        historial.setDatosAnteriores(Map.of("total", contenido.totalAnterior(), "detalleIds", validada.cantidadesAnteriores()));
        historial.setDatosNuevos(Map.of("total", comercial.totalOperacion(), "detalleIds", validada.cantidadesNuevas()));
        historial.setSubtotalAnterior(subtotalAnterior);
        historial.setDescuentosAnteriores(descuentosAnteriores);
        historial.setTarifaEntregaAnterior(tarifaAnterior);
        historial.setTotalAnterior(contenido.totalAnterior());
        historial.setSubtotalNuevo(comercial.subtotalProductos());
        historial.setDescuentosNuevos(comercial.totalDescuentos());
        historial.setTarifaEntregaNueva(comercial.tarifaEntrega());
        historial.setTotalNuevo(comercial.totalOperacion());
        historial.setValorNetoRecibido(saldo.valorNetoRecibido());
        historial.setMotivo(contenido.solicitud().motivo());
        historial.setUsuarioQueAcepta(cliente);
        historial.setFechaAceptacion(ahora);
        historiales.saveAndFlush(historial);
        cotizaciones.invalidarPedido(idPedido);
        entidades.flush();
        return new Resultado(idPedido, historial.getIdHistorialModificacion(),
            contenido.totalAnterior(), comercial.totalOperacion(),
            saldoNuevo.saldoPendiente(), saldoNuevo.excedentePorDevolver());
    }

    @Transactional
    public void rechazar(Long idPedido, Rechazo solicitud, HttpServletRequest request) {
        Usuario cliente = actores.participantePedidos(true);
        Pedido pedido = pedidos.buscarPorIdConBloqueo(idPedido).orElseThrow(
            () -> new EntityNotFoundException("Pedido no encontrado"));
        autorizarCliente(pedido, cliente);
        cotizaciones.rechazar(solicitud.identificadorCotizacion(), idPedido,
            cliente.getIdUsuario(), sesion(request));
    }

    // VALIDACIONES
    private void autorizar(Pedido pedido, Usuario actor) {
        if ("CLIENTE".equals(actor.getRol().getNombre())) autorizarCliente(pedido, actor);
        else if ("VENDEDOR".equals(actor.getRol().getNombre())
                && (pedido.getUsuarioResponsable() == null || !actor.getIdUsuario().equals(pedido.getUsuarioResponsable().getIdUsuario())))
            throw new EntityNotFoundException("Pedido no encontrado");
    }
    private void autorizarCliente(Pedido pedido, Usuario actor) {
        if (!"CLIENTE".equals(actor.getRol().getNombre()) || !actor.getIdUsuario().equals(pedido.getUsuario().getIdUsuario()))
            throw new AccessDeniedException("Acceso denegado");
    }
    private String sesion(HttpServletRequest request) {
        if (request == null || request.getSession(false) == null) throw new AccessDeniedException("Sesión inválida");
        return request.getSession(false).getId();
    }
    private String huella(Pedido pedido) {
        try {
            StringBuilder valor = new StringBuilder().append(pedido.getIdPedido()).append('|').append(pedido.getEstadoActual()).append('|').append(pedido.getTotalPedido());
            for (DetallePedido d : detalles.findByPedido_IdPedidoAndEstaVigenteTrueOrderByIdDetallePedidoAsc(pedido.getIdPedido()))
                valor.append('|').append(d.getIdDetallePedido()).append(':').append(d.getCantidadDeProductos()).append(':').append(d.getPrecioUnitario()).append(':').append(d.getDescuentoAplicado());
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(valor.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) { throw new IllegalStateException("No fue posible validar las condiciones actuales", ex); }
    }

    // Compara valores comerciales normalizados para no depender
    // de la identidad de objetos JPA ni de sus referencias.
    private String huellaComercial(ResultadoComercial resultado) {
        StringBuilder valor = new StringBuilder()
            .append(resultado.subtotalProductos().stripTrailingZeros().toPlainString())
            .append('|').append(resultado.totalDescuentos().stripTrailingZeros().toPlainString())
            .append('|').append(resultado.totalOperacion().stripTrailingZeros().toPlainString());
        for (LineaCalculada linea : resultado.lineas()) {
            var base = linea.linea();
            valor.append('|').append(base.idProducto()).append(':')
                .append(base.idCategoria()).append(':').append(base.cantidad()).append(':')
                .append(base.precioUnitario().stripTrailingZeros().toPlainString()).append(':')
                .append(linea.descuentoAplicado().stripTrailingZeros().toPlainString());
        }
        for (PromocionCalculada promo : resultado.promociones())
            valor.append('|').append(promo.idPromocion()).append(':')
                .append(promo.descuentoTotal().stripTrailingZeros().toPlainString());
        return valor.toString();
    }

    // Impide que una reducción incumpla el valor mínimo
    // de la configuración de entrega actualmente asociada.
    private void validarMinimo(Pedido pedido, ResultadoComercial comercial) {
        BigDecimal minimo = pedido.getConfiguracionEntrega().getValorMinimoPedido();
        if (minimo != null && comercial.subtotalConDescuentos().compareTo(minimo) < 0)
            throw new IllegalStateException("El pedido no alcanza el valor mínimo configurado");
    }
}
