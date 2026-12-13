package com.panclick.pedidos.service;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.EntityNotFoundException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;

import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.carrito.model.Carrito;
import com.panclick.carrito.model.EstadoCarrito;

import com.panclick.carrito.repository.CarritoRepository;
import com.panclick.carrito.repository.DetalleCarritoRepository;

import com.panclick.catalogo.service.ActorCatalogo;

import com.panclick.configuracion.dto.DatosEntrega;

import com.panclick.configuracion.service.EntregaService;
import com.panclick.configuracion.service.EntregaService.EntregaValidada;
import com.panclick.configuracion.service.BloqueoEntregaService;
import com.panclick.configuracion.service.ReglasConfiguracion;

import com.panclick.pedidos.dto.DatosCotizacionPedido.*;
import com.panclick.pedidos.dto.DatosComercialesPedido.*;

import com.panclick.pedidos.model.Pedido;
import com.panclick.pedidos.model.ModalidadEntrega;
import com.panclick.pedidos.model.TipoCotizacionPedido;

import com.panclick.pedidos.repository.PedidoRepository;

import com.panclick.usuarios.model.Usuario;
import com.panclick.usuarios.service.ConsentimientoOperacionesService;

import com.panclick.ventas.model.MetodoPago;
import com.panclick.ventas.repository.MetodoPagoRepository;

// Coordina las cotizaciones y confirmaciones de pedidos,
// utilizando las condiciones comerciales del backend.
@Service
@PreAuthorize("hasRole('CLIENTE')")
public class ConfirmacionPedidoService {

    // DEPENDENCIAS

    private final ActorCatalogo actor;

    private final CarritoRepository carritos;

    private final DetalleCarritoRepository detallesCarrito;

    private final PedidoRepository pedidos;

    private final MetodoPagoRepository metodosPago;

    private final CalculoComercialPedidoService calculo;

    private final EntregaService entregas;

    private final BloqueoEntregaService bloqueoEntrega;

    private final BloqueoComercialPedidoService bloqueoComercial;

    private final CotizacionSeguraService cotizaciones;

    private final ConsentimientoOperacionesService consentimiento;

    private final PersistenciaPedidoService persistencia;

    private final EntityManager entidades;

    // CONSTRUCTOR

    // Inyecta los componentes necesarios para integrar
    // el carrito, catálogo, entregas y pedidos.
    public ConfirmacionPedidoService(
            ActorCatalogo actor,
            CarritoRepository carritos,
            DetalleCarritoRepository detallesCarrito,
            PedidoRepository pedidos,
            MetodoPagoRepository metodosPago,
            CalculoComercialPedidoService calculo,
            EntregaService entregas,
            BloqueoEntregaService bloqueoEntrega,
            BloqueoComercialPedidoService bloqueoComercial,
            CotizacionSeguraService cotizaciones,
            ConsentimientoOperacionesService consentimiento,
            PersistenciaPedidoService persistencia,
            EntityManager entidades) {

        this.actor = actor;
        this.carritos = carritos;
        this.detallesCarrito = detallesCarrito;
        this.pedidos = pedidos;
        this.metodosPago = metodosPago;
        this.calculo = calculo;
        this.entregas = entregas;
        this.bloqueoEntrega = bloqueoEntrega;
        this.bloqueoComercial = bloqueoComercial;
        this.cotizaciones = cotizaciones;
        this.consentimiento = consentimiento;
        this.persistencia = persistencia;
        this.entidades = entidades;
    }

    // GENERACIÓN DE COTIZACIONES

    // Calcula una cotización temporal sin crear pedidos,
    // descontar inventario ni reservar cupos de entrega.
    @Transactional(
        readOnly = true,
        isolation = Isolation.REPEATABLE_READ
    )
    public CotizacionEmitida cotizar(
            SolicitudEntrega solicitud,
            HttpServletRequest peticion) {

        Usuario cliente = actor.clienteCarrito(false);

        String idSesion = obtenerSesion(peticion);

        validarSolicitud(solicitud);

        Carrito carrito = recuperarCarrito(
            cliente.getIdUsuario(),
            false
        );

        Map<Long, Integer> cantidades =
            recuperarCantidades(carrito);

        MetodoPago metodoPago = recuperarMetodoPago(
            solicitud.idMetodoPago(),
            solicitud.modalidadEntrega(),
            false
        );

        List<LineaBase> lineas =
            calculo.construirLineasNuevas(
                cantidades
            );

        ResultadoPromociones promociones =
            calculo.calcularPromociones(lineas);

        // Valida el importe mínimo y la disponibilidad
        // de entrega sin consumir cupos.
        EntregaValidada entrega = entregas.cotizar(
            construirSeleccion(solicitud),
            promociones.subtotalConDescuentos()
        );

        ResultadoComercial comercial =
            calculo.calcular(
                lineas,
                entrega.tarifaEntrega(),
                entrega.configuracion()
                    .getConfiguracionTributaria()
            );

        verificarConsistencia(
            promociones,
            comercial
        );

        ContenidoCotizacion contenido =
            construirContenido(
                cliente,
                carrito,
                cantidades,
                entrega,
                metodoPago,
                comercial
            );

        return cotizaciones.emitir(
            cliente.getIdUsuario(),
            idSesion,
            contenido
        );
    }

    // CONFIRMACIÓN DE PEDIDOS

    // Confirma una cotización aceptada por el cliente.
    // Todas las modificaciones persistentes se realizan
    // dentro de una única transacción.
    @Transactional(
        isolation = Isolation.READ_COMMITTED
    )
    public Long confirmar(
            SolicitudConfirmacion solicitud,
            HttpServletRequest peticion) {

        validarAceptacion(solicitud);

        // Bloquea la cuenta para coordinar las operaciones
        // concurrentes del mismo usuario.
        Usuario cliente = actor.clienteCarrito(true);

        Long idUsuario = cliente.getIdUsuario();

        String idSesion = obtenerSesion(peticion);

        // Reserva la cotización para impedir
        // su utilización simultánea.
        ReservaCotizacion reserva =
            cotizaciones.reservar(
                solicitud.identificadorCotizacion(),
                idUsuario,
                idSesion,
                TipoCotizacionPedido.CREACION,
                null
            );

        ContenidoCotizacion aceptado =
            reserva.contenido();

        // Comprueba el consentimiento efectivo dentro
        // de la misma transacción de creación del pedido.
        consentimiento.exigirConsentimientoParaNuevoPedido(
            idUsuario
        );

        Carrito carrito;

        try {

            carrito = recuperarCarrito(
                idUsuario,
                true
            );

        } catch (EntityNotFoundException excepcion) {

            throw invalidarCotizacion(reserva);
        }

        // Impide utilizar una cotización de un carrito
        // diferente o previamente convertido.
        if (!Objects.equals(
                carrito.getIdCarrito(),
                aceptado.idCarrito())
                || pedidos.existsByCarrito_IdCarrito(
                    carrito.getIdCarrito()
                )) {

            throw invalidarCotizacion(reserva);
        }

        Map<Long, Integer> cantidades =
            recuperarCantidades(carrito);

        if (!cantidades.equals(
                aceptado.cantidades())) {

            throw invalidarCotizacion(reserva);
        }

        SolicitudEntrega datosEntrega =
            reconstruirSolicitud(
                aceptado.entrega()
            );

        // Bloquea las modalidades en orden determinista
        // antes de adquirir los bloqueos comerciales.
        bloqueoEntrega.bloquearTodas();

        bloqueoComercial.bloquearCatalogo();

        MetodoPago metodoPago;

        List<LineaBase> lineas;

        ResultadoPromociones promociones;

        EntregaValidada entrega;

        ResultadoComercial comercial;

        try {

            // Recupera nuevamente el método seleccionado
            // y comprueba que continúe disponible.
            metodoPago = recuperarMetodoPago(
                datosEntrega.idMetodoPago(),
                datosEntrega.modalidadEntrega(),
                true
            );

            // Recupera los precios e inventario actuales.
            lineas = calculo.construirLineasNuevas(
                cantidades
            );

            promociones = calculo.calcularPromociones(
                lineas
            );

            // Revalida los cupos bajo bloqueo.
            entrega = entregas.confirmar(
                construirSeleccion(datosEntrega),
                promociones.subtotalConDescuentos()
            );

            comercial = calculo.calcular(
                lineas,
                entrega.tarifaEntrega(),
                entrega.configuracion()
                    .getConfiguracionTributaria()
            );

            verificarConsistencia(
                promociones,
                comercial
            );

        } catch (
                IllegalArgumentException
                | IllegalStateException
                | EntityNotFoundException excepcion) {

            // Obliga a solicitar una nueva cotización
            // cuando las condiciones ya no son válidas.
            throw invalidarCotizacion(reserva);
        }

        ContenidoCotizacion actualizado =
            construirContenido(
                cliente,
                carrito,
                cantidades,
                entrega,
                metodoPago,
                comercial
            );

        // Compara todas las condiciones comerciales
        // y de entrega con las aceptadas por el cliente.
        if (!aceptado.equals(actualizado)) {

            throw invalidarCotizacion(reserva);
        }

        // Comprueba que la sesión continúe disponible
        // antes de registrar el pedido.
        if (!idSesion.equals(
                obtenerSesion(peticion))) {

            throw invalidarCotizacion(reserva);
        }

        // Persiste la operación completa.
        Pedido pedido = persistencia.registrar(
            cliente,
            carrito,
            metodoPago,
            entrega,
            comercial
        );

        // La cotización se consume mediante la
        // sincronización registrada por DC07.
        return pedido.getIdPedido();
    }

    // RECUPERACIÓN DEL CARRITO

    // Recupera el carrito activo perteneciente
    // exclusivamente al usuario autenticado.
    private Carrito recuperarCarrito(
            Long idUsuario,
            boolean escritura) {

        Carrito carrito = carritos
            .findByUsuarioConCarritoActivo(idUsuario)
            .orElseThrow(() ->
                new EntityNotFoundException(
                    "No existe un carrito activo"
                )
            );

        if (escritura) {

            carrito = carritos
                .buscarPorIdConBloqueo(
                    carrito.getIdCarrito()
                )
                .orElseThrow(() ->
                    new EntityNotFoundException(
                        "El carrito no está disponible"
                    )
                );

            entidades.refresh(
                carrito,
                LockModeType.PESSIMISTIC_WRITE
            );
        }

        if (carrito.getEstadoActual()
                != EstadoCarrito.ACTIVO
                || !idUsuario.equals(
                    carrito.getUsuario().getIdUsuario()
                )) {

            throw new EntityNotFoundException(
                "No existe un carrito activo"
            );
        }

        return carrito;
    }

    // RECUPERACIÓN DE PRODUCTOS

    // Construye las cantidades solicitadas a partir
    // de los detalles persistidos del carrito.
    private Map<Long, Integer> recuperarCantidades(
            Carrito carrito) {

        var detalles = detallesCarrito
            .consultarDetallesConProductos(
                carrito.getIdCarrito()
            );

        if (detalles.isEmpty()) {

            throw new IllegalStateException(
                "El carrito no contiene productos"
            );
        }

        Map<Long, Integer> cantidades =
            new TreeMap<>();

        for (var detalle : detalles) {

            Long idProducto = detalle
                .getProducto()
                .getIdProducto();

            int cantidad = ReglasConfiguracion.entero(
                detalle.getCantidadDeProductos(),
                1,
                Integer.MAX_VALUE,
                "Cantidad del producto"
            );

            cantidades.merge(
                idProducto,
                cantidad,
                Math::addExact
            );
        }

        return Map.copyOf(cantidades);
    }

    // VALIDACIÓN DEL MÉTODO DE PAGO

    // Comprueba que el método seleccionado exista,
    // esté activo y permita la modalidad correspondiente.
    private MetodoPago recuperarMetodoPago(
            Long idMetodoPago,
            ModalidadEntrega modalidad,
            boolean escritura) {

        ReglasConfiguracion.identificador(
            idMetodoPago,
            "Método de pago"
        );

        MetodoPago metodoPago;

        if (escritura) {

            metodoPago = entidades.find(
                MetodoPago.class,
                idMetodoPago,
                LockModeType.PESSIMISTIC_READ
            );

            if (metodoPago != null) {

                entidades.refresh(
                    metodoPago,
                    LockModeType.PESSIMISTIC_READ
                );
            }

        } else {

            metodoPago = metodosPago
                .findById(idMetodoPago)
                .orElse(null);
        }

        if (metodoPago == null
                || !Boolean.TRUE.equals(
                    metodoPago.getEstaActivo()
                )) {

            throw new IllegalStateException(
                "El método de pago no está disponible"
            );
        }

        boolean disponible = switch (modalidad) {

            case RECOGIDA ->
                Boolean.TRUE.equals(
                    metodoPago.getDisponibleRecogida()
                );

            case DOMICILIO ->
                Boolean.TRUE.equals(
                    metodoPago.getDisponibleDomicilio()
                );
        };

        if (!disponible) {

            throw new IllegalStateException(
                "El método no permite la modalidad seleccionada"
            );
        }

        return metodoPago;
    }

    // CONSTRUCCIÓN DE LA SELECCIÓN DE ENTREGA

    // Adapta los datos recibidos al contrato utilizado
    // por el servicio de entregas existente.
    private DatosEntrega.Seleccion construirSeleccion(
            SolicitudEntrega solicitud) {

        return new DatosEntrega.Seleccion(
            solicitud.modalidadEntrega(),
            solicitud.idFranjaEntrega(),
            solicitud.fechaEntrega(),
            solicitud.nombreReceptor(),
            solicitud.telefonoReceptor(),
            solicitud.municipio(),
            solicitud.barrio(),
            solicitud.direccion(),
            solicitud.referenciasEntrega()
        );
    }

    // CONSTRUCCIÓN DE COTIZACIONES

    // Conserva las condiciones normalizadas y calculadas
    // por el servidor sin almacenar entidades JPA.
    private ContenidoCotizacion construirContenido(
            Usuario cliente,
            Carrito carrito,
            Map<Long, Integer> cantidades,
            EntregaValidada entrega,
            MetodoPago metodoPago,
            ResultadoComercial comercial) {

        var receptor = entrega.receptor();

        CondicionesEntrega condiciones =
            new CondicionesEntrega(
                entrega.configuracion()
                    .getIdConfiguracionEntrega(),

                entrega.franja()
                    .getIdFranjaEntrega(),

                entrega.franja()
                    .getHorario()
                    .getIdHorario(),

                entrega.configuracion()
                    .getModalidadEntrega(),

                entrega.fechaEntrega(),

                entrega.franja().getHoraInicio(),

                entrega.franja().getHoraFin(),

                receptor.nombreReceptor(),

                receptor.telefonoReceptor(),

                receptor.municipio(),

                receptor.barrio(),

                receptor.direccion(),

                receptor.referenciasEntrega(),

                metodoPago.getIdMetodoPago(),

                metodoPago.getNombre()
            );

        return new ContenidoCotizacion(
            TipoCotizacionPedido.CREACION,
            cliente.getIdUsuario(),
            carrito.getIdCarrito(),
            null,
            cantidades,
            condiciones,
            comercial,
            List.of()
        );
    }

    // Reconstruye la selección aceptada por el cliente
    // para validarla nuevamente durante la confirmación.
    private SolicitudEntrega reconstruirSolicitud(
            CondicionesEntrega condiciones) {

        return new SolicitudEntrega(
            condiciones.modalidadEntrega(),
            condiciones.idFranjaEntrega(),
            condiciones.fechaEntrega(),
            condiciones.nombreReceptor(),
            condiciones.telefonoReceptor(),
            condiciones.municipio(),
            condiciones.barrio(),
            condiciones.direccion(),
            condiciones.referenciasEntrega(),
            condiciones.idMetodoPago()
        );
    }

    // VALIDACIONES DE COTIZACIÓN

    // Comprueba que los cálculos utilizados para validar
    // la entrega coincidan con los importes definitivos.
    private void verificarConsistencia(
            ResultadoPromociones promociones,
            ResultadoComercial comercial) {

        if (promociones.subtotalProductos().compareTo(
                comercial.subtotalProductos()) != 0

                || promociones.totalDescuentos().compareTo(
                    comercial.totalDescuentos()) != 0

                || promociones.subtotalConDescuentos()
                    .compareTo(
                        comercial.subtotalConDescuentos()
                    ) != 0

                || !promociones.promociones().equals(
                    comercial.promociones()
                )) {

            throw new IllegalStateException(
                "Las condiciones comerciales cambiaron"
            );
        }
    }

    // Invalida la cotización y obliga al cliente
    // a revisar las condiciones comerciales actualizadas.
    private CotizacionPedidoInvalidaException
            invalidarCotizacion(
                ReservaCotizacion reserva) {

        cotizaciones.invalidar(reserva);

        return new CotizacionPedidoInvalidaException(
            "Las condiciones del pedido cambiaron. "
            + "Solicite y acepte una nueva cotización"
        );
    }

    // VALIDACIÓN DE SOLICITUDES

    // Comprueba los datos mínimos necesarios
    // para generar una cotización.
    private void validarSolicitud(
            SolicitudEntrega solicitud) {

        if (solicitud == null
                || solicitud.modalidadEntrega() == null
                || solicitud.fechaEntrega() == null) {

            throw new IllegalArgumentException(
                "La selección de entrega es obligatoria"
            );
        }

        ReglasConfiguracion.identificador(
            solicitud.idFranjaEntrega(),
            "Franja de entrega"
        );

        ReglasConfiguracion.identificador(
            solicitud.idMetodoPago(),
            "Método de pago"
        );
    }

    // Exige una aceptación expresa de la cotización.
    private void validarAceptacion(
            SolicitudConfirmacion solicitud) {

        if (solicitud == null
                || solicitud.identificadorCotizacion() == null
                || solicitud.identificadorCotizacion().isBlank()
                || !Boolean.TRUE.equals(
                    solicitud.aceptaCondiciones()
                )) {

            throw new IllegalArgumentException(
                "Debe aceptar expresamente la cotización"
            );
        }
    }

    // IDENTIFICACIÓN DE SESIONES

    // Recupera la sesión existente sin crear una nueva.
    // El identificador nunca se recibe desde el frontend.
    private String obtenerSesion(
            HttpServletRequest peticion) {

        if (peticion == null) {

            throw new AccessDeniedException(
                "La sesión no está disponible"
            );
        }

        HttpSession sesion =
            peticion.getSession(false);

        if (sesion == null) {

            throw new AccessDeniedException(
                "La sesión no está disponible"
            );
        }

        return sesion.getId();
    }
}