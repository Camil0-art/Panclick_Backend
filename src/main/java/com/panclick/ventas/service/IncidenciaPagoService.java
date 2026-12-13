package com.panclick.ventas.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.LockModeType;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.catalogo.service.ActorCatalogo;
import com.panclick.configuracion.service.ReglasConfiguracion;

import com.panclick.pedidos.model.Pedido;
import com.panclick.pedidos.model.EstadoPedido;
import com.panclick.pedidos.repository.PedidoRepository;

import com.panclick.usuarios.model.Usuario;

import com.panclick.ventas.dto.DatosPago;
import com.panclick.ventas.dto.DatosIncidenciaPago;

import com.panclick.ventas.model.Pago;
import com.panclick.ventas.model.IncidenciaPago;
import com.panclick.ventas.model.EstadoIncidenciaPago;

import com.panclick.ventas.repository.IncidenciaPagoRepository;

// Gestiona las incidencias financieras de pedidos.
//
// Conserva la situación económica real sin crear
// pagos ficticios ni modificar entregas históricas.
@Service
@PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR')")
@Transactional(
    readOnly = true,
    isolation = Isolation.READ_COMMITTED
)
public class IncidenciaPagoService {

    // DEPENDENCIAS

    private final ActorCatalogo actores;
    private final PedidoRepository pedidos;
    private final IncidenciaPagoRepository incidencias;
    private final SaldoPedidoService saldos;
    private final EntityManager entidades;
    private final Clock reloj;

    private static final ZoneId ZONA =
        ZoneId.of("America/Bogota");

    // CONSTRUCTOR

    // Inyecta los componentes necesarios para gestionar
    // incidencias y consultar la situación financiera.
    public IncidenciaPagoService(
            ActorCatalogo actores,
            PedidoRepository pedidos,
            IncidenciaPagoRepository incidencias,
            SaldoPedidoService saldos,
            EntityManager entidades,
            Clock reloj) {

        this.actores = actores;
        this.pedidos = pedidos;
        this.incidencias = incidencias;
        this.saldos = saldos;
        this.entidades = entidades;
        this.reloj = reloj;
    }

    // REGISTRO DE INCIDENCIAS

    // Registra una incidencia cuando existe
    // un faltante económico en el pedido.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DatosIncidenciaPago.IncidenciaRegistrada registrar(
            Long idPedido,
            DatosIncidenciaPago.Registro datos) {

        if (datos == null
                || datos.tipoIncidencia() == null) {

            throw new IllegalArgumentException(
                "Los datos de la incidencia son obligatorios"
            );
        }

        Usuario responsable =
            actores.participantePedidos(true);

        Pedido pedido = bloquearPedido(idPedido);

        verificarAcceso(responsable, pedido);

        // Las obligaciones económicas de un pedido
        // cancelado se gestionan mediante devoluciones.
        if (pedido.getEstadoActual()
                == EstadoPedido.CANCELADO) {

            throw new IllegalStateException(
                "El pedido cancelado no admite "
                + "incidencias ordinarias por faltantes"
            );
        }

        // Impide registrar más de una incidencia activa
        // para la misma operación comercial.
        if (incidencias.existsByPedidoConIncidenciaActiva(
                pedido.getIdPedido())) {

            throw new IllegalStateException(
                "El pedido ya tiene una incidencia activa"
            );
        }

        DatosPago.Saldo saldo =
            saldos.calcular(pedido);

        // Los valores se obtienen de los registros reales.
        // No se aceptan importes enviados por el frontend.
        if (saldo.valorNetoRecibido().compareTo(
                saldo.totalPedido()) >= 0) {

            throw new IllegalStateException(
                "No existe un faltante económico registrado"
            );
        }

        String motivo = ReglasConfiguracion.texto(
            datos.motivo(),
            1,
            500,
            "Motivo de la incidencia"
        );

        String descripcion = ReglasConfiguracion.texto(
            datos.descripcionIncidencia(),
            1,
            2000,
            "Descripción de la incidencia"
        );

        Pago pagoRelacionado = recuperarPagoRelacionado(
            datos.idPagoRelacionado(),
            pedido
        );

        IncidenciaPago incidencia = new IncidenciaPago();

        incidencia.setPedido(pedido);

        incidencia.setPagoRelacionado(pagoRelacionado);

        incidencia.setUsuarioQueRegistra(responsable);

        incidencia.setTipoIncidencia(
            datos.tipoIncidencia()
        );

        incidencia.setEstadoActual(
            EstadoIncidenciaPago.ABIERTA
        );

        // Conserva una fotografía financiera
        // del momento en que se identificó el problema.
        incidencia.setTotalOperacion(
            saldo.totalPedido()
        );

        incidencia.setValorNetoRecibido(
            saldo.valorNetoRecibido()
        );

        incidencia.setMotivo(motivo);

        incidencia.setDescripcionIncidencia(
            descripcion
        );

        incidencia = incidencias.saveAndFlush(
            incidencia
        );

        // Recupera los valores generados por MySQL,
        // incluyendo el importe faltante.
        entidades.refresh(incidencia);

        return convertir(incidencia);
    }

    // INICIO DE REVISIÓN

    // Cambia una incidencia abierta al estado EN_REVISION
    // y conserva el usuario responsable de investigarla.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DatosIncidenciaPago.IncidenciaRegistrada revisar(
            Long idPedido,
            Long idIncidencia,
            DatosIncidenciaPago.Revision datos) {

        if (datos == null) {

            throw new IllegalArgumentException(
                "Los datos de revisión son obligatorios"
            );
        }

        Usuario responsable =
            actores.participantePedidos(true);

        Pedido pedido = bloquearPedido(idPedido);

        verificarAcceso(responsable, pedido);

        IncidenciaPago incidencia =
            bloquearIncidencia(
                idIncidencia,
                pedido
            );

        if (incidencia.getEstadoActual()
                != EstadoIncidenciaPago.ABIERTA) {

            throw new IllegalStateException(
                "La incidencia no se encuentra abierta"
            );
        }

        String observaciones =
            ReglasConfiguracion.textoOpcional(
                datos.observacionesRevision(),
                2000,
                "Observaciones de revisión"
            );

        LocalDateTime fechaRevision = ahora();

        if (incidencia.getFechaRegistro() == null
                || fechaRevision.isBefore(
                    incidencia.getFechaRegistro())) {

            throw new IllegalStateException(
                "La fecha de revisión no es válida"
            );
        }

        incidencia.setUsuarioQueRevisa(responsable);

        incidencia.setFechaInicioRevision(
            fechaRevision
        );

        incidencia.setObservacionesRevision(
            observaciones
        );

        incidencia.setEstadoActual(
            EstadoIncidenciaPago.EN_REVISION
        );

        incidencias.saveAndFlush(incidencia);

        entidades.refresh(incidencia);

        return convertir(incidencia);
    }

    // RESOLUCIÓN DE INCIDENCIAS

    // Finaliza el proceso de revisión y conserva
    // la situación económica existente al resolver.
    //
    // Resolver una incidencia no equivale a confirmar
    // pagos ni a declarar que el pedido está pagado.
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DatosIncidenciaPago.IncidenciaRegistrada resolver(
            Long idPedido,
            Long idIncidencia,
            DatosIncidenciaPago.Resolucion datos) {

        if (datos == null) {

            throw new IllegalArgumentException(
                "Los datos de resolución son obligatorios"
            );
        }

        Usuario responsable =
            actores.administrador(true);

        Pedido pedido = bloquearPedido(idPedido);

        IncidenciaPago incidencia =
            bloquearIncidencia(
                idIncidencia,
                pedido
            );

        if (incidencia.getEstadoActual()
                != EstadoIncidenciaPago.EN_REVISION) {

            throw new IllegalStateException(
                "La incidencia debe encontrarse en revisión"
            );
        }

        String descripcion =
            ReglasConfiguracion.texto(
                datos.descripcionResolucion(),
                1,
                2000,
                "Descripción de la resolución"
            );

        LocalDateTime fechaResolucion = ahora();

        if (incidencia.getFechaInicioRevision() == null
                || fechaResolucion.isBefore(
                    incidencia.getFechaInicioRevision())) {

            throw new IllegalStateException(
                "La fecha de resolución no es válida"
            );
        }

        // Recupera nuevamente los valores financieros.
        // No modifica pagos ni devoluciones existentes.
        DatosPago.Saldo saldo =
            saldos.calcular(pedido);

        incidencia.setUsuarioQueResuelve(
            responsable
        );

        incidencia.setDescripcionResolucion(
            descripcion
        );

        incidencia.setValorNetoAlResolver(
            saldo.valorNetoRecibido()
        );

        incidencia.setFechaResolucion(
            fechaResolucion
        );

        incidencia.setEstadoActual(
            EstadoIncidenciaPago.RESUELTA
        );

        incidencias.saveAndFlush(incidencia);

        entidades.refresh(incidencia);

        // El pedido conserva su estado comercial.
        // Su situación financiera depende de los pagos
        // y devoluciones efectivamente registrados.
        saldos.actualizarEstado(pedido);

        entidades.flush();

        return convertir(incidencia);
    }

    // CONSULTA DE INCIDENCIAS POR PEDIDO

    // Devuelve las incidencias históricas del pedido
    // después de comprobar los permisos del personal.
    public List<DatosIncidenciaPago.IncidenciaRegistrada>
            consultarPorPedido(Long idPedido) {

        Usuario responsable =
            actores.participantePedidos(false);

        Long id = ReglasConfiguracion.identificador(
            idPedido,
            "Pedido"
        );

        Pedido pedido = pedidos.findById(id)
            .orElseThrow(() ->
                new EntityNotFoundException(
                    "Pedido no encontrado"
                )
            );

        verificarAcceso(responsable, pedido);

        return incidencias
            .findByPedido_IdPedidoOrderByFechaRegistroDesc(id)
            .stream()
            .map(this::convertir)
            .toList();
    }

    // CONSULTA ADMINISTRATIVA

    // Permite consultar las incidencias registradas
    // y filtrarlas por su estado actual.
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public List<DatosIncidenciaPago.IncidenciaRegistrada>
            listarPorEstado(EstadoIncidenciaPago estado) {

        actores.administrador(false);

        if (estado == null) {

            throw new IllegalArgumentException(
                "El estado de la incidencia es obligatorio"
            );
        }

        return incidencias
            .findByEstadoActualOrderByFechaRegistroDesc(estado)
            .stream()
            .map(this::convertir)
            .toList();
    }

    // RECUPERACIÓN DEL PAGO RELACIONADO

    // Comprueba que el pago asociado a la incidencia
    // pertenezca realmente al pedido solicitado.
    private Pago recuperarPagoRelacionado(
            Long idPago,
            Pedido pedido) {

        // El esquema permite incidencias sin un pago
        // específico cuando no puede identificarse su origen.
        if (idPago == null) {

            return null;
        }

        Long id = ReglasConfiguracion.identificador(
            idPago,
            "Pago relacionado"
        );

        Pago pago = entidades.find(
            Pago.class,
            id,
            LockModeType.PESSIMISTIC_READ
        );

        if (pago == null
                || pago.getPedido() == null
                || !Objects.equals(
                    pago.getPedido().getIdPedido(),
                    pedido.getIdPedido()
                )) {

            throw new EntityNotFoundException(
                "Pago relacionado no encontrado"
            );
        }

        return pago;
    }

    // BLOQUEO DEL PEDIDO

    // Coordina las incidencias con las demás operaciones
    // financieras que modifican el mismo pedido.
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

    // BLOQUEO DE LA INCIDENCIA

    // Recupera una incidencia con bloqueo exclusivo
    // y verifica que pertenezca al pedido indicado.
    private IncidenciaPago bloquearIncidencia(
            Long idIncidencia,
            Pedido pedido) {

        Long id = ReglasConfiguracion.identificador(
            idIncidencia,
            "Incidencia"
        );

        IncidenciaPago incidencia =
            incidencias.buscarPorIdConBloqueo(id)
                .orElseThrow(() ->
                    new EntityNotFoundException(
                        "Incidencia no encontrada"
                    )
                );

        if (incidencia.getPedido() == null
                || !Objects.equals(
                    incidencia.getPedido().getIdPedido(),
                    pedido.getIdPedido()
                )) {

            throw new EntityNotFoundException(
                "Incidencia no encontrada"
            );
        }

        return incidencia;
    }

    // CONTROL DE ACCESO

    // El administrador puede gestionar todos los pedidos.
    // El vendedor solamente los pedidos asignados.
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

    // CONVERSIÓN A DTO

    // Devuelve la información administrativa
    // sin exponer directamente las entidades JPA.
    private DatosIncidenciaPago.IncidenciaRegistrada convertir(
            IncidenciaPago incidencia) {

        return new DatosIncidenciaPago.IncidenciaRegistrada(
            incidencia.getIdIncidenciaPago(),

            incidencia.getPedido() == null
                ? null
                : incidencia.getPedido().getIdPedido(),

            incidencia.getVenta() == null
                ? null
                : incidencia.getVenta().getIdVenta(),

            incidencia.getPagoRelacionado() == null
                ? null
                : incidencia.getPagoRelacionado().getIdPago(),

            incidencia.getTipoIncidencia(),
            incidencia.getEstadoActual(),
            incidencia.getTotalOperacion(),
            incidencia.getValorNetoRecibido(),
            incidencia.getValorFaltante(),
            incidencia.getMotivo(),
            incidencia.getDescripcionIncidencia(),
            incidencia.getObservacionesRevision(),
            incidencia.getDescripcionResolucion(),
            incidencia.getValorNetoAlResolver(),
            incidencia.getValorFaltanteAlResolver(),

            identificarUsuario(
                incidencia.getUsuarioQueRegistra()
            ),

            identificarUsuario(
                incidencia.getUsuarioQueRevisa()
            ),

            identificarUsuario(
                incidencia.getUsuarioQueResuelve()
            ),

            incidencia.getFechaRegistro(),
            incidencia.getFechaInicioRevision(),
            incidencia.getFechaResolucion()
        );
    }

    // IDENTIFICACIÓN DE RESPONSABLES

    // Recupera el identificador de un usuario
    // sin exponer sus datos personales.
    private Long identificarUsuario(Usuario usuario) {

        return usuario == null
            ? null
            : usuario.getIdUsuario();
    }

    // RELOJ DEL SISTEMA

    // Obtiene la fecha comercial de Colombia
    // con precisión de segundos.
    private LocalDateTime ahora() {

        return LocalDateTime.ofInstant(
            reloj.instant(),
            ZONA
        ).truncatedTo(ChronoUnit.SECONDS);
    }
}