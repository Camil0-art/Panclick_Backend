package com.panclick.catalogo.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Collectors;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.catalogo.dto.DatosPromocion.Administrativa;
import com.panclick.catalogo.dto.DatosPromocion.Configuracion;
import com.panclick.catalogo.dto.DatosPromocion.Elegible;
import com.panclick.catalogo.dto.DatosPromocion.Oferta;

import com.panclick.catalogo.model.Producto;
import com.panclick.catalogo.model.ProductoPromocion;
import com.panclick.catalogo.model.Promocion;

import com.panclick.catalogo.repository.ProductoPromocionRepository;
import com.panclick.catalogo.repository.ProductoRepository;
import com.panclick.catalogo.repository.PromocionRepository;

import com.panclick.usuarios.service.RecursoNoEncontradoException;

// Servicio encargado de administrar las promociones,
// sus productos asociados y su disponibilidad comercial.
@Service
@Transactional(readOnly = true)
public class PromocionesService {

    // CONSTANTES

    // Zona horaria utilizada para evaluar las vigencias.
    private static final ZoneId ZONA_HORARIA =
            ZoneId.of("America/Bogota");

    // DEPENDENCIAS

    private final PromocionRepository promociones;
    private final ProductoPromocionRepository asociaciones;
    private final ProductoRepository productos;
    private final ActorCatalogo actor;
    private final EntityManager entidades;
    private final Clock reloj;

    // Inyección de las dependencias necesarias para
    // administrar y consultar las promociones.
    public PromocionesService(
            PromocionRepository promociones,
            ProductoPromocionRepository asociaciones,
            ProductoRepository productos,
            ActorCatalogo actor,
            EntityManager entidades,
            Clock reloj) {

        this.promociones = promociones;
        this.asociaciones = asociaciones;
        this.productos = productos;
        this.actor = actor;
        this.entidades = entidades;
        this.reloj = reloj;
    }

    // FECHA Y HORA

    // Obtener la fecha actual en la zona horaria de Colombia,
    // conservando la precisión de segundos utilizada por MySQL.
    private LocalDateTime ahora() {

        return LocalDateTime.ofInstant(
                reloj.instant(),
                ZONA_HORARIA
        ).withNano(0);
    }

    // CONSULTA PÚBLICA DE PROMOCIONES

    // Consultar únicamente promociones activas que se
    // encuentren dentro de su periodo de vigencia.
    public List<Oferta> vigentes() {

        var resultado = new ArrayList<Oferta>();

        // Las promociones futuras o vencidas no se muestran.
        var vigentes = promociones
                .consultarPromocionesVigentes(ahora());

        // Recuperar los productos asociados a las promociones.
        var porPromocion = asociacionesPorPromocion(vigentes);

        for (var p : vigentes) {

            var grupo = porPromocion.getOrDefault(
                    p.getIdPromocion(),
                    List.of());

            // Una promoción sin productos no puede aplicarse.
            if (grupo.isEmpty()) {

                continue;
            }

            // Todos los productos asociados deben conservar
            // el mismo precio individual de referencia.
            var base = grupo.getFirst().getPrecioDeVenta();

            if (grupo.stream().anyMatch(
                    i -> i.getPrecioDeVenta()
                            .compareTo(base) != 0)) {

                continue;
            }

            // Calcular el ahorro correspondiente a un grupo
            // completo de unidades promocionales.
            var ahorro = base
                    .multiply(BigDecimal.valueOf(
                            p.getCantidadRequerida()))
                    .subtract(p.getPrecioPromocional());

            // Mostrar únicamente productos y categorías activos.
            // Los productos agotados permanecen visibles,
            // indicando que no tienen existencias disponibles.
            var visibles = grupo.stream()
                    .filter(i -> i.getEstaActivo()
                            && i.getCategoria().getActiva())
                    .map(i -> new Elegible(
                            i.getIdProducto(),
                            i.getNombre(),
                            i.getCantidadDisponible() > 0))
                    .toList();

            // Publicar únicamente promociones con productos
            // elegibles y un ahorro comercial positivo.
            if (!visibles.isEmpty() && ahorro.signum() > 0) {

                resultado.add(new Oferta(
                        p.getIdPromocion(),
                        p.getNombre(),
                        p.getCantidadRequerida(),
                        base,
                        p.getPrecioPromocional(),
                        ahorro,
                        p.getPrioridad(),
                        visibles));
            }
        }

        return List.copyOf(resultado);
    }

    // CONSULTA DE ASOCIACIONES

    // Agrupar los productos asociados a cada promoción,
    // evitando consultar individualmente cada asociación.
    private Map<Long, List<Producto>> asociacionesPorPromocion(
            List<Promocion> lista) {

        if (lista.isEmpty()) {

            return Map.of();
        }

        var ids = lista.stream()
                .map(Promocion::getIdPromocion)
                .toList();

        return asociaciones.listarConProductos(ids)
                .stream()
                .collect(Collectors.groupingBy(
                        a -> a.getId().getIdPromocion(),
                        Collectors.mapping(
                                ProductoPromocion::getProducto,
                                Collectors.toList())));
    }

    // CONSULTA ADMINISTRATIVA

    // Consultar todas las promociones, independientemente
    // de su estado o periodo de vigencia.
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public List<Administrativa> listar() {

        // Verificar los permisos actuales del administrador.
        actor.administrador(false);

        var lista = promociones
                .findAllByOrderByPrioridadAscIdPromocionAsc();

        var grupos = asociacionesPorPromocion(lista);

        return lista.stream()
                .map(p -> respuesta(
                        p,
                        grupos.getOrDefault(
                                p.getIdPromocion(),
                                List.of())
                                .stream()
                                .map(Producto::getIdProducto)
                                .toList()))
                .toList();
    }

    // CREACIÓN Y ACTUALIZACIÓN DE PROMOCIONES

    // Registrar o modificar una promoción y sus asociaciones
    // dentro de una misma transacción.
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    // Tras esperar por otra edición se leen las asociaciones ya confirmadas por esa transacción.
    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public Administrativa guardar(Long id, Configuracion d) {

        // Verificar y bloquear al administrador responsable.
        var responsable = actor.administrador(true);

        // Crear una promoción nueva o bloquear la existente
        // para evitar modificaciones simultáneas.
        var p = id == null
                ? new Promocion()
                : entidades.find(
                        Promocion.class,
                        id,
                        LockModeType.PESSIMISTIC_WRITE);

        if (p == null) {

            throw new RecursoNoEncontradoException(
                    "Promoción inexistente");
        }

        // Ordenar los identificadores de productos y detectar
        // asociaciones duplicadas.
        var ids = new TreeSet<>(d.productos());

        if (ids.isEmpty()
                || ids.size() != d.productos().size()) {

            throw new IllegalArgumentException(
                    "Asociaciones inválidas");
        }

        // Validar la cantidad mínima del grupo promocional.
        int cantidad = ReglasCatalogo.entero(
                d.cantidadRequerida(), 2);

        // Validar el precio fijo del grupo.
        var fijo = ReglasCatalogo.precio(
                d.precioPromocional());

        // Bloquear los productos en orden ascendente
        // de identificador.
        var grupo = ids.stream()
                .map(i -> productos.buscarPorIdConBloqueo(i)
                        .orElseThrow(() ->
                                new RecursoNoEncontradoException(
                                        "Producto inexistente")))
                .toList();

        var base = grupo.getFirst().getPrecioDeVenta();

        // Comprobar que los productos tengan el mismo precio
        // individual y que la promoción genere un ahorro real.
        if (grupo.stream().anyMatch(
                i -> i.getPrecioDeVenta()
                        .compareTo(base) != 0)
                || fijo.compareTo(
                        base.multiply(
                                BigDecimal.valueOf(cantidad))) >= 0) {

            throw new IllegalArgumentException(
                    "El grupo requiere precio base común y ahorro positivo");
        }

        // Validar las fechas sin impedir la programación
        // anticipada de promociones activas.
        validarVigencia(
                d.fechaInicio(),
                d.fechaFin(),
                d.estaActiva(),
                ahora());

        // Actualizar la información comercial.
        p.setNombre(ReglasCatalogo.texto(
                d.nombre(), 2, 100));

        p.setDescripcion(ReglasCatalogo.texto(
                d.descripcion(), 0, 500));

        p.setPrioridad(ReglasCatalogo.entero(
                d.prioridad(), 1));

        p.setFechaInicio(d.fechaInicio());
        p.setFechaFin(d.fechaFin());
        p.setEstaActiva(d.estaActiva());
        p.setCantidadRequerida(cantidad);
        p.setPrecioPromocional(fijo);
        p.setUsuarioResponsable(responsable);

        // Guardar la promoción antes de actualizar
        // sus relaciones con los productos.
        promociones.saveAndFlush(p);

        var previas = asociaciones
                .findByPromocion_IdPromocion(
                        p.getIdPromocion());

        var conservadas = new HashSet<Long>();

        // Conservar las asociaciones vigentes y eliminar
        // aquellas que ya no forman parte de la promoción.
        for (var vinculo : previas) {

            var anterior = vinculo.getId().getIdProducto();

            if (ids.contains(anterior)) {

                conservadas.add(anterior);

            } else {

                asociaciones.delete(vinculo);
            }
        }

        // Registrar únicamente las asociaciones nuevas.
        for (var producto : grupo) {

            if (conservadas.contains(
                    producto.getIdProducto())) {

                continue;
            }

            var vinculo = new ProductoPromocion();

            vinculo.setPromocion(p);
            vinculo.setProducto(producto);

            entidades.persist(vinculo);
        }

        // Ejecutar las operaciones pendientes dentro
        // de la misma transacción.
        entidades.flush();

        return respuesta(p, List.copyOf(ids));
    }

    // VALIDACIÓN DE VIGENCIAS

    // Validar que las fechas sean representables por MySQL
    // y que el final sea posterior al inicio.
    //
    // DC-02: el estado administrativo es independiente
    // de la vigencia temporal. Una promoción activa puede
    // estar programada, vigente o vencida.
    //
    // Se conserva la firma existente para mantener
    // la compatibilidad con las pruebas actuales.
    static void validarVigencia(
            LocalDateTime inicio,
            LocalDateTime fin,
            boolean activa,
            LocalDateTime ahora) {

        // La fecha de inicio es obligatoria.
        if (inicio == null
                || inicio.getNano() != 0
                || inicio.getYear() < 1000
                || inicio.getYear() > 9999) {

            throw new IllegalArgumentException(
                    "Vigencia de promoción inválida");
        }

        // La fecha de finalización es opcional.
        // Cuando existe, debe ser posterior al inicio.
        if (fin != null
                && (fin.getNano() != 0
                    || fin.getYear() < 1000
                    || fin.getYear() > 9999
                    || !fin.isAfter(inicio))) {

            throw new IllegalArgumentException(
                    "Vigencia de promoción inválida");
        }
    }

    // CONVERSIÓN A DTO

    // Construir la respuesta administrativa de la promoción.
    private Administrativa respuesta(
            Promocion p,
            List<Long> ids) {

        return new Administrativa(
                p.getIdPromocion(),
                p.getNombre(),
                p.getDescripcion(),
                p.getCantidadRequerida(),
                p.getPrecioPromocional(),
                p.getPrioridad(),
                p.getFechaInicio(),
                p.getFechaFin(),
                p.getEstaActiva(),
                ids);
    }
}
