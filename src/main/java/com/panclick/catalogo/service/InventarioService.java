
package com.panclick.catalogo.service;

import java.util.List;

import jakarta.persistence.EntityManager;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.catalogo.dto.DatosInventario.Existencia;
import com.panclick.catalogo.dto.DatosInventario.Movimiento;
import com.panclick.catalogo.dto.DatosInventario.Solicitud;
import com.panclick.catalogo.dto.DatosInventario.TipoManual;
import com.panclick.catalogo.model.MovimientoInventario;
import com.panclick.catalogo.model.TipoMovimientoInventario;
import com.panclick.catalogo.repository.ProductoRepository;
import com.panclick.catalogo.repository.MovimientoInventarioRepository;
import com.panclick.usuarios.service.RecursoNoEncontradoException;

// Servicio encargado de administrar las existencias,
// consultar el historial y registrar movimientos de inventario.
@Service
@Transactional(readOnly = true)
@PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR')")
public class InventarioService {

    // DEPENDENCIAS

    private final ActorCatalogo actor;
    private final ProductoRepository productos;
    private final MovimientoInventarioRepository movimientos;
    private final EntityManager entidades;

    // Inyección de las dependencias necesarias para gestionar
    // el inventario y controlar los permisos del usuario.
    public InventarioService(
            ActorCatalogo actor,
            ProductoRepository productos,
            MovimientoInventarioRepository movimientos,
            EntityManager entidades) {

        this.actor = actor;
        this.productos = productos;
        this.movimientos = movimientos;
        this.entidades = entidades;
    }

    // CONSULTA DE EXISTENCIAS

    // Consultar las cantidades disponibles de los productos.
    public List<Existencia> existencias() {

        // Verificar que el usuario pueda consultar el inventario.
        actor.lectorInventario();

        return productos.findAll(Sort.by("idProducto"))
                .stream()
                .map(Existencia::de)
                .toList();
    }

    // CONSULTA DE INVENTARIO BAJO

    // Consultar productos activos cuya cantidad disponible
    // sea igual o inferior a la cantidad mínima establecida.
    public List<Existencia> bajo() {

        actor.lectorInventario();

        return productos.consultarInventarioBajo()
                .stream()
                .map(Existencia::de)
                .toList();
    }

    // CONSULTA DE PRODUCTOS AGOTADOS

    // Identificar los productos que no tienen unidades disponibles.
    public List<Existencia> agotados() {

        return bajo()
                .stream()
                .filter(p -> p.cantidadDisponible() == 0)
                .toList();
    }

    // HISTORIAL DE MOVIMIENTOS

    // Consultar el historial completo o los movimientos
    // correspondientes a un producto específico.
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public List<Movimiento> historial(
            Long idProducto,
            int pagina,
            int limite) {

        // Verificar los permisos administrativos.
        actor.administrador(false);

        // Validar los parámetros de paginación.
        if (pagina < 0 || limite < 1 || limite > 200) {
            throw new IllegalArgumentException(
                    "Paginación inválida");
        }

        // Ordenar los movimientos desde el más reciente.
        // El identificador permite mantener un orden estable
        // cuando varios movimientos tienen la misma fecha.
        var orden = PageRequest.of(
                pagina,
                limite,
                Sort.by("fechaMovimiento", "idMovimiento")
                        .descending());

        // Consultar todos los movimientos cuando no se
        // proporciona el identificador de un producto.
        if (idProducto == null) {

            return movimientos.findAll(orden)
                    .map(Movimiento::de)
                    .getContent();
        }

        // Verificar que el producto exista.
        if (!productos.existsById(idProducto)) {

            throw new RecursoNoEncontradoException(
                    "Producto inexistente");
        }

        // Consultar los movimientos del producto seleccionado.
        return movimientos
                .findByProducto_IdProducto(idProducto, orden)
                .stream()
                .map(Movimiento::de)
                .toList();
    }

    // REGISTRO DE MOVIMIENTOS

    // Registrar entradas y ajustes manuales de inventario.
    // La actualización de existencias y el movimiento deben
    // confirmarse dentro de la misma transacción.
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @Transactional
    public Movimiento registrar(Solicitud datos) {

        // Identificar y bloquear al administrador responsable.
        var responsable = actor.administrador(true);

        // Validar que la cantidad sea un número entero positivo.
        int cantidad = ReglasCatalogo.entero(
                datos.cantidad(), 1);

        // Validar el motivo obligatorio del movimiento.
        var motivo = ReglasCatalogo.texto(
                datos.motivo(), 1, 500);

        // Bloquear el producto para evitar modificaciones
        // simultáneas sobre sus existencias.
        var producto = productos
                .buscarPorIdConBloqueo(datos.idProducto())
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                "Producto inexistente"));

        // Obtener la cantidad anterior y calcular el nuevo saldo.
        int anterior = producto.getCantidadDisponible();

        int nuevo = saldo(
                anterior,
                cantidad,
                datos.tipo());

        // Construir el registro histórico del movimiento.
        var movimiento = new MovimientoInventario();

        movimiento.setProducto(producto);
        movimiento.setUsuarioResponsable(responsable);

        movimiento.setTipoMovimiento(
                TipoMovimientoInventario.valueOf(
                        datos.tipo().name()));

        movimiento.setCantidad(cantidad);
        movimiento.setCantidadAnterior(anterior);
        movimiento.setCantidadResultante(nuevo);
        movimiento.setMotivo(motivo);

        // Actualizar las existencias del producto.
        producto.setCantidadDisponible(nuevo);

        // Guardar el movimiento dentro de la misma transacción.
        movimientos.saveAndFlush(movimiento);

        // Recuperar la fecha del movimiento generada por MySQL.
        entidades.refresh(movimiento);

        // Convertir el movimiento registrado en su DTO de respuesta.
        return Movimiento.de(movimiento);
    }

    // CÁLCULO DE EXISTENCIAS

    // Calcular el saldo resultante según el tipo de movimiento.
    static int saldo(
            int anterior,
            int cantidad,
            TipoManual tipo) {

        // Impedir cantidades negativas, movimientos sin tipo
        // y cantidades iguales o inferiores a cero.
        if (cantidad <= 0 || anterior < 0 || tipo == null) {

            throw new IllegalArgumentException(
                    "Movimiento inválido");
        }

        // Utilizar long durante el cálculo para detectar
        // posibles desbordamientos antes de convertir a int.
        long resultado;

        if (tipo == TipoManual.AJUSTE_SALIDA) {

            resultado = (long) anterior - cantidad;

        } else {

            resultado = (long) anterior + cantidad;
        }

        // Impedir existencias negativas o superiores
        // a la capacidad máxima del campo de inventario.
        if (resultado < 0 || resultado > Integer.MAX_VALUE) {

            throw new IllegalArgumentException(
                    "Cantidad fuera de existencias o capacidad");
        }

        return (int) resultado;
    }
}
