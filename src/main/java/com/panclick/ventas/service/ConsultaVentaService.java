package com.panclick.ventas.service;

import java.util.List;
import java.util.Objects;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.catalogo.service.ActorCatalogo;
import com.panclick.configuracion.service.ReglasConfiguracion;
import com.panclick.usuarios.model.Usuario;

import com.panclick.ventas.dto.DatosVenta;
import com.panclick.ventas.model.DetalleVenta;
import com.panclick.ventas.model.DetallePromocionAplicadaVenta;
import com.panclick.ventas.model.PromocionAplicadaVenta;
import com.panclick.ventas.model.EstadoVenta;
import com.panclick.ventas.model.TipoVenta;
import com.panclick.ventas.model.Venta;
import com.panclick.ventas.repository.VentaRepository;

// Gestiona las consultas comerciales de Panclick.
//
// Recupera las condiciones históricas de las ventas
// sin recalcular precios, promociones ni impuestos.
@Service
@PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR','CLIENTE')")
@Transactional(
    readOnly = true,
    isolation = Isolation.REPEATABLE_READ
)
public class ConsultaVentaService {

    // DEPENDENCIAS

    private final ActorCatalogo actores;
    private final VentaRepository ventas;
    private final EntityManager entidades;

    // CONSTRUCTOR

    // Inyecta los componentes utilizados para consultar
    // las ventas y verificar los permisos del usuario.
    public ConsultaVentaService(
            ActorCatalogo actores,
            VentaRepository ventas,
            EntityManager entidades) {

        this.actores = actores;
        this.ventas = ventas;
        this.entidades = entidades;
    }

    // CONSULTA ADMINISTRATIVA

    // Permite consultar ventas mediante filtros
    // opcionales de estado y tipo de operación.
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR')")
    public List<DatosVenta.Resumen> listar(
            EstadoVenta estado,
            TipoVenta tipo,
            int pagina,
            int limite) {

        Usuario responsable =
            actores.participantePedidos(false);

        validarPaginacion(
            pagina,
            limite
        );

        String rol =
            responsable.getRol().getNombre();

        boolean administrador =
            "ADMINISTRADOR".equals(rol);

        if (!administrador
                && !"VENDEDOR".equals(rol)) {

            throw new AccessDeniedException(
                "Acceso denegado"
            );
        }

        StringBuilder jpql = new StringBuilder(
            "SELECT v FROM Venta v WHERE 1 = 1"
        );

        // Limita las consultas del vendedor a las
        // operaciones registradas bajo su responsabilidad.
        if (!administrador) {

            jpql.append(
                " AND v.usuarioResponsable.idUsuario = :idUsuario"
            );
        }

        if (estado != null) {

            jpql.append(
                " AND v.estadoActual = :estado"
            );
        }

        if (tipo != null) {

            jpql.append(
                " AND v.tipoVenta = :tipo"
            );
        }

        jpql.append(
            " ORDER BY v.fechaVenta DESC, v.idVenta DESC"
        );

        var consulta = entidades.createQuery(
            jpql.toString(),
            Venta.class
        );

        if (!administrador) {

            consulta.setParameter(
                "idUsuario",
                responsable.getIdUsuario()
            );
        }

        if (estado != null) {

            consulta.setParameter(
                "estado",
                estado
            );
        }

        if (tipo != null) {

            consulta.setParameter(
                "tipo",
                tipo
            );
        }

        return consulta
            .setFirstResult(
                Math.multiplyExact(pagina, limite)
            )
            .setMaxResults(limite)
            .getResultList()
            .stream()
            .map(this::convertirResumen)
            .toList();
    }

    // CONSULTA DE VENTAS PROPIAS

    // Recupera únicamente las ventas asociadas
    // a la cuenta del cliente autenticado.
    @PreAuthorize("hasRole('CLIENTE')")
    public List<DatosVenta.Resumen> listarPropias(
            int pagina,
            int limite) {

        Usuario cliente =
            actores.participantePedidos(false);

        validarPaginacion(
            pagina,
            limite
        );

        return entidades.createQuery(
            """
            SELECT v
            FROM Venta v
            WHERE v.usuarioCliente.idUsuario = :idCliente
            ORDER BY v.fechaVenta DESC, v.idVenta DESC
            """,
            Venta.class
        )
        .setParameter(
            "idCliente",
            cliente.getIdUsuario()
        )
        .setFirstResult(
            Math.multiplyExact(pagina, limite)
        )
        .setMaxResults(limite)
        .getResultList()
        .stream()
        .map(this::convertirResumen)
        .toList();
    }

    // CONSULTA INDIVIDUAL

    // Recupera el encabezado, los productos vendidos
    // y las promociones históricas de una venta.
    public DatosVenta.Consulta consultar(
            Long idVenta) {

        Usuario actor =
            actores.participantePedidos(false);

        Long id = ReglasConfiguracion.identificador(
            idVenta,
            "Venta"
        );

        Venta venta = ventas.findById(id)
            .orElseThrow(() ->
                new EntityNotFoundException(
                    "Venta no encontrada"
                )
            );

        verificarAcceso(
            actor,
            venta
        );

        List<DatosVenta.Detalle> detalles =
            consultarDetalles(venta);

        List<DatosVenta.PromocionAplicada> promociones =
            consultarPromociones(venta);

        return new DatosVenta.Consulta(
            convertirResumen(venta),
            detalles,
            promociones
        );
    }

    // CONSULTA DE PRODUCTOS VENDIDOS

    // Recupera los detalles históricos sin consultar
    // los precios actuales de los productos.
    private List<DatosVenta.Detalle> consultarDetalles(
            Venta venta) {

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
            venta.getIdVenta()
        )
        .getResultList()
        .stream()
        .map(this::convertirDetalle)
        .toList();
    }

    // CONSULTA DE PROMOCIONES HISTÓRICAS

    // Recupera las promociones realmente aplicadas
    // durante el registro de la venta.
    private List<DatosVenta.PromocionAplicada>
            consultarPromociones(Venta venta) {

        return entidades.createQuery(
            """
            SELECT p
            FROM PromocionAplicadaVenta p
            WHERE p.venta.idVenta = :idVenta
            ORDER BY p.idPromocionAplicadaVenta ASC
            """,
            PromocionAplicadaVenta.class
        )
        .setParameter(
            "idVenta",
            venta.getIdVenta()
        )
        .getResultList()
        .stream()
        .map(this::convertirPromocion)
        .toList();
    }

    // CONSULTA DE GRUPOS PROMOCIONALES

    // Conserva la trazabilidad individual de las
    // unidades beneficiadas por cada promoción.
    private List<DatosVenta.GrupoPromocional>
            consultarGrupos(
                PromocionAplicadaVenta promocion) {

        return entidades.createQuery(
            """
            SELECT d
            FROM DetallePromocionAplicadaVenta d
            WHERE d.promocionAplicadaVenta = :promocion
            ORDER BY d.numeroGrupo ASC,
                     d.idDetallePromocionVenta ASC
            """,
            DetallePromocionAplicadaVenta.class
        )
        .setParameter(
            "promocion",
            promocion
        )
        .getResultList()
        .stream()
        .map(grupo ->
            new DatosVenta.GrupoPromocional(
                grupo.getNumeroGrupo(),
                grupo.getDetalleVenta()
                    .getIdDetalleVenta(),
                grupo.getCantidadUnidades(),
                grupo.getPrecioUnitarioOriginal(),
                grupo.getSubtotalOriginal(),
                grupo.getDescuentoAsignado(),
                grupo.getTotalConDescuento()
            )
        )
        .toList();
    }

    // CONVERSIÓN DEL ENCABEZADO

    // Transforma la entidad en un DTO de respuesta
    // sin exponer directamente las relaciones JPA.
    private DatosVenta.Resumen convertirResumen(
            Venta venta) {

        return new DatosVenta.Resumen(
            venta.getIdVenta(),

            venta.getPedido() == null
                ? null
                : venta.getPedido().getIdPedido(),

            venta.getUsuarioCliente() == null
                ? null
                : venta.getUsuarioCliente()
                    .getIdUsuario(),

            venta.getUsuarioResponsable()
                .getIdUsuario(),

            venta.getVentaAnterior() == null
                ? null
                : venta.getVentaAnterior()
                    .getIdVenta(),

            venta.getTipoVenta(),
            venta.getEstadoActual(),
            venta.getSubtotalProductos(),
            venta.getTotalDescuentos(),
            venta.getTarifaEntrega(),
            venta.getTotalBaseGravada(),
            venta.getTotalBaseExenta(),
            venta.getTotalBaseExcluida(),
            venta.getTotalImpuestos(),
            venta.getTotalVenta(),
            venta.getFechaVenta()
        );
    }

    // CONVERSIÓN DE DETALLES

    // Utiliza exclusivamente los valores históricos
    // almacenados durante la venta.
    private DatosVenta.Detalle convertirDetalle(
            DetalleVenta detalle) {

        return new DatosVenta.Detalle(
            detalle.getIdDetalleVenta(),
            detalle.getProducto().getIdProducto(),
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

    // CONVERSIÓN DE PROMOCIONES

    // Conserva los importes originales y los grupos
    // promocionales correspondientes a la venta.
    private DatosVenta.PromocionAplicada
            convertirPromocion(
                PromocionAplicadaVenta promocion) {

        return new DatosVenta.PromocionAplicada(
            promocion.getIdPromocionAplicadaVenta(),
            promocion.getPromocion().getIdPromocion(),
            promocion.getNombrePromocion(),
            promocion.getCantidadRequerida(),
            promocion.getCantidadGrupos(),
            promocion.getCantidadUnidadesBeneficiadas(),
            promocion.getPrecioUnitarioOriginal(),
            promocion.getPrecioPromocional(),
            promocion.getSubtotalSinPromocion(),
            promocion.getTotalConPromocion(),
            promocion.getDescuentoTotal(),
            consultarGrupos(promocion)
        );
    }

    // CONTROL DE ACCESO

    // El administrador consulta todas las ventas.
    // El vendedor consulta las operaciones que registra.
    // El cliente consulta exclusivamente las propias.
    private void verificarAcceso(
            Usuario actor,
            Venta venta) {

        String rol =
            actor.getRol().getNombre();

        if ("ADMINISTRADOR".equals(rol)) {

            return;
        }

        if ("VENDEDOR".equals(rol)
                && venta.getUsuarioResponsable() != null
                && Objects.equals(
                    venta.getUsuarioResponsable()
                        .getIdUsuario(),
                    actor.getIdUsuario())) {

            return;
        }

        if ("CLIENTE".equals(rol)
                && venta.getUsuarioCliente() != null
                && Objects.equals(
                    venta.getUsuarioCliente()
                        .getIdUsuario(),
                    actor.getIdUsuario())) {

            return;
        }

        // Evita revelar la existencia de ventas
        // pertenecientes a otros usuarios.
        throw new EntityNotFoundException(
            "Venta no encontrada"
        );
    }

    // VALIDACIÓN DE PAGINACIÓN

    // Limita la cantidad de registros recuperados
    // y evita desbordamientos en el desplazamiento.
    private void validarPaginacion(
            int pagina,
            int limite) {

        if (pagina < 0
                || limite < 1
                || limite > 200
                || (long) pagina * limite
                    > Integer.MAX_VALUE) {

            throw new IllegalArgumentException(
                "Los parámetros de paginación no son válidos"
            );
        }
    }
}