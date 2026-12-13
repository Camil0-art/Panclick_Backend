package com.panclick.carrito.service;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.carrito.dto.DatosCarrito.*;
import com.panclick.carrito.model.*;
import com.panclick.carrito.repository.*;
import com.panclick.catalogo.model.Producto;
import com.panclick.catalogo.repository.ProductoRepository;
import com.panclick.catalogo.service.ActorCatalogo;
import com.panclick.catalogo.service.MotorPromociones;
import com.panclick.usuarios.model.Usuario;
import com.panclick.usuarios.service.RecursoNoEncontradoException;

// Modifica exclusivamente el carrito activo del cliente. Cada resumen usa una lectura
// coherente de productos, categorías y promociones; la disponibilidad no constituye una reserva.
@Service
@PreAuthorize("hasRole('CLIENTE')")
@Transactional(isolation = Isolation.REPEATABLE_READ)
public class CarritoService {
    private final ActorCatalogo actor;
    private final CarritoRepository carritos;
    private final DetalleCarritoRepository detalles;
    private final ProductoRepository productos;
    private final MotorPromociones motor;

    // Reutiliza la autorización vigente del actor y el único motor de promociones.
    public CarritoService(ActorCatalogo actor, CarritoRepository carritos, DetalleCarritoRepository detalles,
            ProductoRepository productos, MotorPromociones motor) {
        this.actor = actor;
        this.carritos = carritos;
        this.detalles = detalles;
        this.productos = productos;
        this.motor = motor;
    }

    // GET no escribe. El carrito persistente se crea al agregar la primera línea.
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Resumen consultar() {
        var cliente = actor.clienteCarrito(false);
        return resumen(carritos.findByUsuarioConCarritoActivo(cliente.getIdUsuario()).orElse(null));
    }

    // Bloquea primero al propietario, incluso si todavía no existe el carrito. Todos los
    // escritores siguen este orden y conservan el bloqueo hasta confirmar o revertir.
    public Resumen agregar(Long idProducto, Cantidad solicitud) {
        var cliente = actor.clienteCarrito(true);
        int unidades = solicitud.unidades();
        var producto = productos.findById(idProducto).orElseThrow(() -> inexistente("Producto"));
        var carrito = activoBloqueado(cliente).orElse(null);
        var linea = carrito == null ? null : detalle(carrito, idProducto).orElse(null);
        long acumulada = (long) unidades + (linea == null ? 0 : linea.getCantidadDeProductos());
        validarCantidad(producto, acumulada);
        if (carrito == null) {
            carrito = new Carrito();
            carrito.setUsuario(cliente);
            carrito = carritos.save(carrito);
        }
        if (linea == null) {
            linea = new DetalleCarrito();
            linea.setCarrito(carrito);
            linea.setProducto(producto);
        }
        linea.setCantidadDeProductos((int) acumulada);
        detalles.save(linea);
        return resumen(carrito);
    }

    // Sustituye la cantidad completa, validando el catálogo y el saldo actuales.
    public Resumen modificar(Long idProducto, Cantidad solicitud) {
        var carrito = activoBloqueado(actor.clienteCarrito(true)).orElseThrow(() -> inexistente("Línea"));
        var linea = detalle(carrito, idProducto).orElseThrow(() -> inexistente("Línea"));
        int unidades = solicitud.unidades();
        validarCantidad(linea.getProducto(), unidades);
        linea.setCantidadDeProductos(unidades);
        return resumen(carrito);
    }

    // Una línea desactivada o agotada se puede retirar.
    public Resumen eliminar(Long idProducto) {
        var carrito = activoBloqueado(actor.clienteCarrito(true)).orElseThrow(() -> inexistente("Línea"));
        detalles.delete(detalle(carrito, idProducto).orElseThrow(() -> inexistente("Línea")));
        return resumen(carrito);
    }

    // Vaciar conserva la cabecera activa. Los estados históricos no se modifican.
    public Resumen vaciar() {
        var carrito = activoBloqueado(actor.clienteCarrito(true));
        carrito.ifPresent(c -> detalles.deleteAll(detalles.findByCarrito_IdCarrito(c.getIdCarrito())));
        return resumen(null);
    }

    private Optional<Carrito> activoBloqueado(Usuario cliente) {
        return carritos.findByUsuarioConCarritoActivo(cliente.getIdUsuario())
                .map(c -> carritos.buscarPorIdConBloqueo(c.getIdCarrito()).orElseThrow(() -> inexistente("Carrito")));
    }

    private Optional<DetalleCarrito> detalle(Carrito carrito, Long idProducto) {
        return detalles.findByCarrito_IdCarritoAndProducto_IdProducto(carrito.getIdCarrito(), idProducto);
    }

    private static RecursoNoEncontradoException inexistente(String recurso) {
        return new RecursoNoEncontradoException(recurso + " inexistente en el carrito propio");
    }

    private Disponibilidad disponibilidad(Producto p, long cantidad) {
        if (!p.getEstaActivo()) return Disponibilidad.PRODUCTO_INACTIVO;
        if (!p.getCategoria().getActiva()) return Disponibilidad.CATEGORIA_INACTIVA;
        if (cantidad > p.getCantidadDisponible()) return Disponibilidad.STOCK_INSUFICIENTE;
        return Disponibilidad.DISPONIBLE;
    }

    private void validarCantidad(Producto p, long cantidad) {
        if (disponibilidad(p, cantidad) != Disponibilidad.DISPONIBLE)
            throw new IllegalStateException("Producto o cantidad no disponible");
    }

    // Una sola consulta recupera todas las líneas con sus productos y categorías. La
    // cotización completa solo existe cuando todas las cantidades se pueden comprar.
    private Resumen resumen(Carrito carrito) {
        List<DetalleCarrito> filas = carrito == null ? List.of() : detalles.consultarDetallesConProductos(carrito.getIdCarrito());
        var articulos = new ArrayList<Articulo>();
        var cantidades = new LinkedHashMap<Long,Integer>();
        for (var fila : filas) {
            var p = fila.getProducto();
            int cantidad = fila.getCantidadDeProductos();
            articulos.add(new Articulo(p.getIdProducto(), p.getNombre(), cantidad, p.getPrecioDeVenta(),
                    p.getPrecioDeVenta().multiply(BigDecimal.valueOf(cantidad)), disponibilidad(p, cantidad)));
            cantidades.put(p.getIdProducto(), cantidad);
        }
        if (articulos.isEmpty()) return new Resumen(List.of(), new Importes(BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, List.of(), List.of()));
        if (articulos.stream().anyMatch(a -> a.disponibilidad() != Disponibilidad.DISPONIBLE))
            return new Resumen(List.copyOf(articulos), null);
        return new Resumen(List.copyOf(articulos), Importes.de(motor.calcular(cantidades)));
    }
}
