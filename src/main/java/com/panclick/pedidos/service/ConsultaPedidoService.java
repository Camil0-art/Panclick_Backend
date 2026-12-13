package com.panclick.pedidos.service;

import java.util.List;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.TypedQuery;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.catalogo.service.ActorCatalogo;
import com.panclick.configuracion.service.ReglasConfiguracion;
import com.panclick.pedidos.dto.DatosConsultaPedido.*;
import com.panclick.pedidos.model.Pedido;
import com.panclick.pedidos.model.DetallePedido;
import com.panclick.pedidos.model.EstadoPedido;
import com.panclick.pedidos.model.PromocionAplicadaPedido;
import com.panclick.pedidos.model.HistorialEstadoPedido;
import com.panclick.usuarios.model.Usuario;

// Gestiona las consultas de pedidos aplicando
// las restricciones de acceso, rol y propiedad.
@Service
@PreAuthorize(
    "hasAnyRole('CLIENTE', 'VENDEDOR', 'ADMINISTRADOR')"
)
@Transactional(
    readOnly = true,
    isolation = Isolation.REPEATABLE_READ
)
public class ConsultaPedidoService {

    // CONSTANTES

    // Limita la cantidad de registros devueltos
    // en una sola consulta.
    private static final int LIMITE_MAXIMO = 100;

    // DEPENDENCIAS

    private final ActorCatalogo actor;

    private final EntityManager entidades;

    // CONSTRUCTOR

    // Inyecta el componente de validación de usuarios
    // y el administrador de entidades.
    public ConsultaPedidoService(
            ActorCatalogo actor,
            EntityManager entidades) {

        this.actor = actor;
        this.entidades = entidades;
    }

    // CONSULTA DE PEDIDOS

    // Consulta los pedidos permitidos para el usuario
    // autenticado y aplica paginación en MySQL.
    public PaginaPedidos listar(
            Integer pagina,
            Integer limite,
            EstadoPedido estado) {

        Usuario usuario =
            actor.participantePedidos(false);

        int numeroPagina = ReglasConfiguracion.entero(
            pagina,
            0,
            Integer.MAX_VALUE,
            "Página"
        );

        int cantidad = ReglasConfiguracion.entero(
            limite,
            1,
            LIMITE_MAXIMO,
            "Límite"
        );

        long desplazamiento =
            (long) numeroPagina * cantidad;

        if (desplazamiento > Integer.MAX_VALUE) {

            throw new IllegalArgumentException(
                "La página solicitada supera el límite permitido"
            );
        }

        String rol = usuario.getRol().getNombre();

        String filtro = construirFiltroAcceso(
            rol,
            false
        );

        if (estado != null) {

            filtro += " AND p.estadoActual = :estado";
        }

        // Consulta solamente los registros autorizados.
        TypedQuery<Pedido> consulta =
            entidades.createQuery(
                "SELECT p FROM Pedido p "
                + filtro
                + " ORDER BY p.fechaDeCreacion DESC, "
                + "p.idPedido DESC",
                Pedido.class
            );

        asignarParametrosAcceso(
            consulta,
            usuario,
            rol
        );

        if (estado != null) {

            consulta.setParameter(
                "estado",
                estado
            );
        }

        List<Resumen> resultados = consulta
            .setFirstResult((int) desplazamiento)
            .setMaxResults(cantidad)
            .getResultList()
            .stream()
            .map(this::construirResumen)
            .toList();

        // Cuenta exclusivamente los pedidos
        // que el usuario está autorizado a consultar.
        TypedQuery<Long> consultaTotal =
            entidades.createQuery(
                "SELECT COUNT(p) FROM Pedido p "
                + filtro,
                Long.class
            );

        asignarParametrosAcceso(
            consultaTotal,
            usuario,
            rol
        );

        if (estado != null) {

            consultaTotal.setParameter(
                "estado",
                estado
            );
        }

        long total =
            consultaTotal.getSingleResult();

        long paginas =
            total / cantidad
            + (total % cantidad == 0 ? 0 : 1);

        int totalPaginas = Math.toIntExact(
            paginas
        );

        return new PaginaPedidos(
            resultados,
            numeroPagina,
            cantidad,
            total,
            totalPaginas,
            desplazamiento + resultados.size() < total
        );
    }

    // CONSULTA INDIVIDUAL

    // Recupera la información completa de un pedido
    // después de comprobar los permisos de acceso.
    public Detalle consultar(Long idPedido) {

        Usuario usuario =
            actor.participantePedidos(false);

        Pedido pedido = recuperarAutorizado(
            idPedido,
            usuario
        );

        List<ProductoPedido> productos =
            consultarProductos(pedido);

        List<PromocionPedido> promociones =
            consultarPromociones(pedido);

        return new Detalle(
            construirResumen(pedido),
            construirEntrega(pedido),
            construirMetodoPago(pedido),
            construirImportes(pedido),
            productos,
            promociones,
            pedido.getFechaInicioPreparacion(),
            pedido.getFechaEntregaReal(),
            pedido.getFechaCancelacion()
        );
    }

    // HISTORIAL DE ESTADOS

    // Consulta cronológicamente los cambios de estado
    // de un pedido autorizado.
    public List<CambioEstado> consultarHistorial(
            Long idPedido) {

        Usuario usuario =
            actor.participantePedidos(false);

        Pedido pedido = recuperarAutorizado(
            idPedido,
            usuario
        );

        return entidades.createQuery(
            "SELECT h FROM HistorialEstadoPedido h "
            + "WHERE h.pedido.idPedido = :idPedido "
            + "ORDER BY h.fechaCambio ASC, "
            + "h.idHistorialEstado ASC",
            HistorialEstadoPedido.class
        )
        .setParameter(
            "idPedido",
            pedido.getIdPedido()
        )
        .getResultList()
        .stream()
        .map(historial -> new CambioEstado(
            historial.getIdHistorialEstado(),
            historial.getEstadoAnterior(),
            historial.getEstadoNuevo(),
            historial.getTipoCambio(),
            historial.getFechaCambio()
        ))
        .toList();
    }

    // CONTROL DE ACCESO

    // Recupera un pedido únicamente cuando
    // pertenece al conjunto autorizado del usuario.
    private Pedido recuperarAutorizado(
            Long idPedido,
            Usuario usuario) {

        ReglasConfiguracion.identificador(
            idPedido,
            "Pedido"
        );

        String rol =
            usuario.getRol().getNombre();

        String filtro = construirFiltroAcceso(
            rol,
            true
        );

        TypedQuery<Pedido> consulta =
            entidades.createQuery(
                "SELECT p FROM Pedido p "
                + filtro
                + " AND p.idPedido = :idPedido",
                Pedido.class
            );

        consulta.setParameter(
            "idPedido",
            idPedido
        );

        asignarParametrosAcceso(
            consulta,
            usuario,
            rol
        );

        // Devuelve el mismo resultado cuando el pedido
        // no existe o no pertenece al usuario autorizado.
        return consulta.getResultList()
            .stream()
            .findFirst()
            .orElseThrow(() ->
                new EntityNotFoundException(
                    "El pedido no está disponible"
                )
            );
    }

    // Construye las restricciones de acceso según
    // el rol actualmente registrado en la base de datos.
    private String construirFiltroAcceso(
            String rol,
            boolean consultaIndividual) {

        return switch (rol) {

            // El cliente solamente consulta sus pedidos.
            case "CLIENTE" ->
                "WHERE p.usuario.idUsuario = :idUsuario";

            // El vendedor consulta pedidos asignados.
            // Los pendientes sin responsable aparecen
            // únicamente en el listado resumido.
            case "VENDEDOR" -> consultaIndividual

                ? "WHERE p.usuarioResponsable.idUsuario "
                    + "= :idUsuario"

                : "WHERE (p.usuarioResponsable.idUsuario "
                    + "= :idUsuario "
                    + "OR (p.usuarioResponsable IS NULL "
                    + "AND p.estadoActual = :pendiente))";

            // El administrador puede consultar
            // todos los pedidos registrados.
            case "ADMINISTRADOR" ->
                "WHERE 1 = 1";

            default ->
                throw new AccessDeniedException(
                    "Acceso denegado"
                );
        };
    }

    // Asigna los parámetros correspondientes
    // a las restricciones de acceso.
    private void asignarParametrosAcceso(
            TypedQuery<?> consulta,
            Usuario usuario,
            String rol) {

        if ("CLIENTE".equals(rol)
                || "VENDEDOR".equals(rol)) {

            consulta.setParameter(
                "idUsuario",
                usuario.getIdUsuario()
            );
        }

        // El parámetro pendiente solamente existe
        // en el listado de pedidos del vendedor.
        boolean contienePendiente =
            consulta.getParameters()
                .stream()
                .anyMatch(parametro ->
                    "pendiente".equals(
                        parametro.getName()
                    )
                );

        if (contienePendiente) {

            consulta.setParameter(
                "pendiente",
                EstadoPedido.PENDIENTE
            );
        }
    }

    // CONSTRUCCIÓN DE RESÚMENES

    // Convierte una entidad de pedido en un DTO
    // sin exponer sus relaciones internas.
    private Resumen construirResumen(
            Pedido pedido) {

        return new Resumen(
            pedido.getIdPedido(),
            pedido.getEstadoActual(),
            pedido.getEstadoPago(),
            pedido.getModalidadEntrega(),
            pedido.getFechaEntrega(),
            pedido.getHoraInicioEntrega(),
            pedido.getHoraFinEntrega(),
            pedido.getTotalPedido(),
            pedido.getFechaDeCreacion()
        );
    }

    // DATOS DE ENTREGA

    // Recupera los datos históricos de entrega
    // necesarios para recibir o gestionar el pedido.
    private Entrega construirEntrega(
            Pedido pedido) {

        return new Entrega(
            pedido.getModalidadEntrega(),
            pedido.getFechaEntrega(),
            pedido.getHoraInicioEntrega(),
            pedido.getHoraFinEntrega(),
            pedido.getNombreReceptor(),
            pedido.getTelefonoReceptor(),
            pedido.getMunicipio(),
            pedido.getBarrio(),
            pedido.getDireccion(),
            pedido.getReferenciasEntrega()
        );
    }

    // MÉTODO DE PAGO

    // Devuelve el método seleccionado sin confundirlo
    // con un pago registrado o confirmado.
    private MetodoSeleccionado construirMetodoPago(
            Pedido pedido) {

        var metodo =
            pedido.getMetodoPagoSeleccionado();

        if (metodo == null) {

            return null;
        }

        return new MetodoSeleccionado(
            metodo.getIdMetodoPago(),
            metodo.getNombre()
        );
    }

    // IMPORTES DEL PEDIDO

    // Recupera los importes almacenados históricamente.
    // No recalcula los precios de un pedido existente
    // utilizando los precios actuales del catálogo.
    private Importes construirImportes(
            Pedido pedido) {

        return new Importes(
            pedido.getSubtotalProductos(),
            pedido.getTotalDescuentos(),
            pedido.getSubtotalProductos()
                .subtract(
                    pedido.getTotalDescuentos()
                ),
            pedido.getTarifaEntrega(),
            pedido.getTotalBaseGravada(),
            pedido.getTotalBaseExenta(),
            pedido.getTotalBaseExcluida(),
            pedido.getTotalImpuestos(),
            pedido.getTotalPedido()
        );
    }

    // PRODUCTOS DEL PEDIDO

    // Recupera únicamente los detalles vigentes del pedido.
    // Los detalles invalidados permanecen en la base de datos
    // como evidencia histórica de las modificaciones.
    private List<ProductoPedido> consultarProductos(
            Pedido pedido) {

        return entidades.createQuery(
            "SELECT d FROM DetallePedido d "
            + "WHERE d.pedido.idPedido = :idPedido "
            + "AND d.estaVigente = true "
            + "ORDER BY d.idDetallePedido ASC",
            DetallePedido.class
        )
        .setParameter(
            "idPedido",
            pedido.getIdPedido()
        )
        .getResultList()
        .stream()
        .map(detalle -> new ProductoPedido(
            detalle.getIdDetallePedido(),
            detalle.getProducto().getIdProducto(),

            // Recupera la categoría histórica registrada
            // en el detalle y no la categoría actual del producto.
            detalle.getCategoria().getIdCategoria(),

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
        ))
        .toList();
    }

    // PROMOCIONES DEL PEDIDO

    // Recupera las promociones que permanecen vigentes
    // dentro de la composición histórica del pedido.
    private List<PromocionPedido> consultarPromociones(
            Pedido pedido) {

        return entidades.createQuery(
            "SELECT p FROM PromocionAplicadaPedido p "
            + "WHERE p.pedido.idPedido = :idPedido "
            + "AND p.estaVigente = true "
            + "ORDER BY p.prioridadAplicada ASC, "
            + "p.idPromocionAplicada ASC",
            PromocionAplicadaPedido.class
        )
        .setParameter(
            "idPedido",
            pedido.getIdPedido()
        )
        .getResultList()
        .stream()
        .map(promocion -> new PromocionPedido(
            promocion.getIdPromocionAplicada(),
            promocion.getPromocion().getIdPromocion(),
            promocion.getNombrePromocion(),
            promocion.getCantidadRequerida(),
            promocion.getCantidadGrupos(),
            promocion.getCantidadUnidadesBeneficiadas(),
            promocion.getPrecioUnitarioOriginal(),
            promocion.getPrecioPromocional(),
            promocion.getSubtotalSinPromocion(),
            promocion.getDescuentoTotal(),
            promocion.getTotalConPromocion()
        ))
        .toList();
    }
}