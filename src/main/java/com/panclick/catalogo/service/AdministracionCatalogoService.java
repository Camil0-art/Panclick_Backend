package com.panclick.catalogo.service;

import java.math.BigDecimal;
import java.util.List;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import org.springframework.stereotype.Service;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.catalogo.dto.DatosCatalogo.AltaProducto;
import com.panclick.catalogo.dto.DatosCatalogo.CategoriaAdmin;
import com.panclick.catalogo.dto.DatosCatalogo.CategoriaDatos;
import com.panclick.catalogo.dto.DatosCatalogo.ProductoAdmin;
import com.panclick.catalogo.dto.DatosCatalogo.ProductoDatos;

import com.panclick.catalogo.model.Categoria;
import com.panclick.catalogo.model.Producto;
import com.panclick.catalogo.model.Promocion;
import com.panclick.catalogo.model.MovimientoInventario;
import com.panclick.catalogo.model.TipoMovimientoInventario;

import com.panclick.catalogo.repository.CategoriaRepository;
import com.panclick.catalogo.repository.ProductoRepository;
import com.panclick.catalogo.repository.MovimientoInventarioRepository;

import com.panclick.configuracion.model.ConfiguracionTributaria;
import com.panclick.usuarios.model.Usuario;
import com.panclick.usuarios.service.RecursoNoEncontradoException;

// Servicio encargado de administrar las categorías y los
// productos, conservando la integridad de sus datos comerciales.
@Service
@PreAuthorize("hasRole('ADMINISTRADOR')")
@Transactional(readOnly = true)
public class AdministracionCatalogoService {

    // DEPENDENCIAS

    private final ActorCatalogo actor;
    private final CategoriaRepository categorias;
    private final ProductoRepository productos;
    private final MovimientoInventarioRepository movimientos;
    private final EntityManager entidades;

    // Inyección de las dependencias necesarias para administrar
    // el catálogo y registrar el inventario inicial.
    public AdministracionCatalogoService(
            ActorCatalogo actor,
            CategoriaRepository categorias,
            ProductoRepository productos,
            MovimientoInventarioRepository movimientos,
            EntityManager entidades) {

        this.actor = actor;
        this.categorias = categorias;
        this.productos = productos;
        this.movimientos = movimientos;
        this.entidades = entidades;
    }

    // CONSULTA ADMINISTRATIVA DE CATEGORÍAS

    // Consultar todas las categorías, incluyendo las inactivas.
    public List<CategoriaAdmin> categorias() {

        // Verificar los permisos actuales del administrador.
        actor.administrador(false);

        return categorias.findAllByOrderByNombreAsc()
                .stream()
                .map(CategoriaAdmin::de)
                .toList();
    }

    // CONSULTA ADMINISTRATIVA DE PRODUCTOS

    // Consultar todos los productos registrados,
    // incluyendo aquellos que están inactivos o agotados.
    public List<ProductoAdmin> productos() {

        actor.administrador(false);

        return productos.findAll()
                .stream()
                .map(ProductoAdmin::de)
                .toList();
    }

    // CREACIÓN Y ACTUALIZACIÓN DE CATEGORÍAS

    // Crear una categoría nueva o modificar una existente.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CategoriaAdmin guardarCategoria(
            Long id,
            CategoriaDatos datos) {

        // Verificar y bloquear al administrador responsable.
        actor.administrador(true);

        // Crear una categoría o recuperar la existente
        // mediante un bloqueo de escritura.
        Categoria c = id == null
                ? new Categoria()
                : categoria(id);

        // Validar y actualizar los datos de la categoría.
        c.setNombre(ReglasCatalogo.texto(
                datos.nombre(), 2, 80));

        c.setDescripcion(ReglasCatalogo.texto(
                datos.descripcion(), 0, 255));

        c.setActiva(datos.activa());

        // MySQL garantiza la unicidad del nombre,
        // incluso ante solicitudes simultáneas.
        return CategoriaAdmin.de(
                categorias.saveAndFlush(c));
    }

    // BLOQUEO DE CATEGORÍAS

    // Recuperar una categoría mediante un bloqueo pesimista
    // para impedir modificaciones simultáneas sobre su fila.
    private Categoria categoria(Long id) {

        Categoria c = entidades.find(
                Categoria.class,
                id,
                LockModeType.PESSIMISTIC_WRITE);

        if (c == null) {

            throw new RecursoNoEncontradoException(
                    "Categoría inexistente");
        }

        return c;
    }

    // CREACIÓN DE PRODUCTOS

    // Registrar un producto y su movimiento de inventario
    // inicial dentro de una misma transacción.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ProductoAdmin crear(AltaProducto datos) {

        // Identificar al administrador responsable.
        Usuario responsable = actor.administrador(true);

        // Crear la entidad del producto.
        Producto p = new Producto();

        // El alta crea una asociación nueva, incluso si el producto nace inactivo.
        Categoria destino = categoria(datos.producto().idCategoria());
        exigirCategoriaActiva(destino);
        aplicar(p, datos.producto(), destino);

        // DC-03: permitir inventario inicial igual a cero.
        int cantidad = ReglasCatalogo.entero(
                datos.cantidadInicial(), 0);

        p.setCantidadDisponible(cantidad);

        // Guardar el producto para obtener su identificador.
        productos.saveAndFlush(p);

        // Registrar obligatoriamente el movimiento inicial,
        // incluso cuando el producto no tenga existencias.
        registrarInventarioInicial(
                p,
                responsable,
                cantidad);

        return ProductoAdmin.de(p);
    }

    // REGISTRO DEL INVENTARIO INICIAL

    // Conservar la evidencia del inventario con el cual
    // fue registrado originalmente el producto.
    private void registrarInventarioInicial(
            Producto producto,
            Usuario responsable,
            int cantidad) {

        MovimientoInventario movimiento =
                new MovimientoInventario();

        movimiento.setProducto(producto);

        movimiento.setUsuarioResponsable(responsable);

        movimiento.setTipoMovimiento(
                TipoMovimientoInventario.INVENTARIO_INICIAL);

        // Antes de crear el producto no existían unidades.
        movimiento.setCantidadAnterior(0);

        movimiento.setCantidad(cantidad);

        movimiento.setCantidadResultante(cantidad);

        movimiento.setMotivo(
                "Inventario inicial del producto");

        // Si el registro del movimiento falla, la transacción
        // también debe revertir la creación del producto.
        movimientos.saveAndFlush(movimiento);
    }

    // ACTUALIZACIÓN DE PRODUCTOS

    // Modificar los datos comerciales de un producto sin
    // alterar directamente sus existencias disponibles.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ProductoAdmin editar(
            Long id,
            ProductoDatos datos) {

        // Verificar y bloquear al administrador responsable.
        actor.administrador(true);

        // Validar el precio antes de realizar comparaciones
        // o consultar las promociones asociadas.
        BigDecimal nuevoPrecio = ReglasCatalogo.precio(
                datos.precioDeVenta());

        // Bloquear la categoría de destino.
        Categoria c = categoria(datos.idCategoria());

        // Bloquear el producto durante su modificación.
        Producto p = productos.buscarPorIdConBloqueo(id)
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                "Producto inexistente"));

        // Reasignar exige un destino activo. Si se conserva la categoría,
        // solo un producto que queda inactivo puede mantener un vínculo con una inactiva.
        boolean cambiaCategoria = !p.getCategoria().getIdCategoria().equals(c.getIdCategoria());
        if (cambiaCategoria || datos.estaActivo()) {
            exigirCategoriaActiva(c);
        }

        // Verificar las promociones asociadas únicamente
        // cuando exista un cambio real del precio.
        if (p.getPrecioDeVenta()
                .compareTo(nuevoPrecio) != 0) {

            validarCambioDePrecio(
                    id,
                    nuevoPrecio);
        }

        // Actualizar los datos comerciales.
        aplicar(p, datos, c);

        // Ejecutar los cambios pendientes antes de
        // construir la respuesta administrativa.
        productos.flush();

        return ProductoAdmin.de(p);
    }

    // VALIDACIÓN DE CAMBIOS DE PRECIO

    // Impedir que un cambio de precio invalide una promoción
    // administrativamente activa, incluyendo las programadas.
    private void validarCambioDePrecio(
            Long idProducto,
            BigDecimal nuevoPrecio) {

        // Consultar las promociones activas asociadas
        // al producto que se está modificando.
        var grupos = entidades.createQuery("""
                SELECT a.promocion
                FROM ProductoPromocion a
                WHERE a.producto.idProducto = :id
                AND a.promocion.estaActiva = true
                """, Promocion.class)
                .setParameter("id", idProducto)
                .getResultList();

        for (var grupo : grupos) {

            // Verificar que los demás productos asociados
            // conserven el mismo precio individual.
            var diferentes = entidades.createQuery("""
                    SELECT COUNT(a)
                    FROM ProductoPromocion a
                    WHERE a.promocion = :grupo
                    AND a.producto.idProducto <> :id
                    AND a.producto.precioDeVenta <> :precio
                    """, Long.class)
                    .setParameter("grupo", grupo)
                    .setParameter("id", idProducto)
                    .setParameter("precio", nuevoPrecio)
                    .getSingleResult();

            // Calcular el precio ordinario de todas las
            // unidades requeridas por la promoción.
            BigDecimal precioOrdinario = nuevoPrecio.multiply(
                    BigDecimal.valueOf(
                            grupo.getCantidadRequerida()));

            // Una promoción debe mantener un precio base
            // común y representar un ahorro positivo.
            if (diferentes > 0
                    || grupo.getPrecioPromocional()
                            .compareTo(precioOrdinario) >= 0) {

                throw new IllegalStateException(
                        "El precio invalida una promoción activa");
            }
        }
    }

    // VALIDACIÓN Y ASIGNACIÓN DE DATOS COMERCIALES

    // Se comprueba el estado leído con bloqueo antes de modificar la asociación.
    private void exigirCategoriaActiva(Categoria destino) {
        if (!destino.getActiva()) {
            throw new IllegalArgumentException("La categoría está inactiva");
        }
    }

    // Aplicar las propiedades compartidas entre la creación
    // y la actualización de productos.
    private void aplicar(
            Producto p,
            ProductoDatos d,
            Categoria c) {

        // Verificar que exista la configuración tributaria
        // seleccionada para el producto.
        var fiscal = entidades.find(
                ConfiguracionTributaria.class,
                d.idConfiguracionTributaria());

        if (fiscal == null) {

            throw new RecursoNoEncontradoException(
                    "Configuración tributaria inexistente");
        }

        // Asignar las relaciones obligatorias.
        p.setCategoria(c);

        p.setConfiguracionTributaria(fiscal);

        // Validar los datos descriptivos.
        p.setNombre(ReglasCatalogo.texto(
                d.nombre(), 2, 100));

        p.setDescripcion(ReglasCatalogo.texto(
                d.descripcion(), 0, 1000));

        // Validar el precio de venta en pesos colombianos.
        p.setPrecioDeVenta(ReglasCatalogo.precio(
                d.precioDeVenta()));

        // Validar la ruta opcional de la imagen.
        p.setImagenUrl(ReglasCatalogo.imagen(
                d.imagenUrl()));

        // Configurar el límite mínimo de inventario.
        p.setCantidadMinimaInventario(
                ReglasCatalogo.entero(
                        d.cantidadMinimaInventario(), 0));

        // Actualizar el estado comercial del producto.
        p.setEstaActivo(d.estaActivo());

        // Las existencias disponibles no se modifican aquí.
        // Su actualización corresponde a los movimientos
        // controlados por el módulo de inventario.
    }
}
