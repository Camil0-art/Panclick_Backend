package com.panclick.pedidos.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import jakarta.persistence.EntityNotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.catalogo.model.Producto;
import com.panclick.catalogo.repository.ProductoRepository;
import com.panclick.catalogo.service.PromocionesService;

import com.panclick.configuracion.dto.DatosTributarios;
import com.panclick.configuracion.model.ClasificacionTributaria;
import com.panclick.configuracion.model.ConfiguracionTributaria;
import com.panclick.configuracion.repository.ConfiguracionTributariaRepository;
import com.panclick.configuracion.service.CalculoTributarioService;
import com.panclick.configuracion.service.ReglasConfiguracion;

import com.panclick.pedidos.dto.DatosComercialesPedido.*;
import com.panclick.pedidos.model.DetallePedido;

// Construye y consolida los importes comerciales utilizados
// por las cotizaciones, pedidos y operaciones de venta.
@Service
@Transactional(readOnly = true)
public class CalculoComercialPedidoService {

    // CONSTANTES

    private static final BigDecimal CERO =
        new BigDecimal("0.00");

    private static final BigDecimal CIEN =
        new BigDecimal("100");

    // DEPENDENCIAS

    private final ProductoRepository productos;

    private final PromocionesService promociones;

    private final MotorPromocionesPedido motor;

    private final ConfiguracionTributariaRepository tributarias;

    private final CalculoTributarioService calculoTributario;

    // CONSTRUCTOR

    // Inyecta los repositorios y servicios necesarios
    // para calcular los importes desde datos persistidos.
    public CalculoComercialPedidoService(
            ProductoRepository productos,
            PromocionesService promociones,
            MotorPromocionesPedido motor,
            ConfiguracionTributariaRepository tributarias,
            CalculoTributarioService calculoTributario) {

        this.productos = productos;
        this.promociones = promociones;
        this.motor = motor;
        this.tributarias = tributarias;
        this.calculoTributario = calculoTributario;
    }

    // CONSTRUCCIÓN DE LÍNEAS NUEVAS

    // Construye las líneas de una operación nueva utilizando
    // los precios vigentes de los productos persistidos.
    public List<LineaBase> construirLineasNuevas(
            Map<Long, Integer> cantidades) {

        validarCantidades(cantidades);

        List<LineaBase> lineas = new ArrayList<>();

        long idLinea = 1L;

        // Mantiene un orden determinista por producto.
        for (var entrada :
                new TreeMap<>(cantidades).entrySet()) {

            Producto producto = recuperarProducto(
                entrada.getKey()
            );

            int cantidad = entrada.getValue();

            validarDisponibilidad(
                producto,
                cantidad
            );

            lineas.add(
                construirLineaVigente(
                    idLinea++,
                    producto,
                    cantidad
                )
            );
        }

        return List.copyOf(lineas);
    }

    // CONSTRUCCIÓN DE LÍNEAS HISTÓRICAS

    // Conserva el precio, la categoría y las condiciones
    // tributarias originales de las unidades que permanecen
    // en el pedido.
    public LineaBase construirLineaHistorica(
            Long idLinea,
            DetallePedido detalle,
            Integer cantidadConservada) {

        ReglasConfiguracion.identificador(
            idLinea,
            "Línea comercial"
        );

        // Verifica que el detalle histórico exista,
        // tenga una categoría registrada y continúe vigente.
        if (detalle == null
                || detalle.getIdDetallePedido() == null
                || detalle.getProducto() == null
                || detalle.getCategoria() == null
                || !Boolean.TRUE.equals(
                    detalle.getEstaVigente()
                )
                || detalle.getConfiguracionTributaria() == null) {

            throw new IllegalArgumentException(
                "El detalle histórico es inválido"
            );
        }

        int cantidad = ReglasConfiguracion.entero(
            cantidadConservada,
            1,
            detalle.getCantidadDeProductos(),
            "Cantidad histórica conservada"
        );

        // Utiliza la categoría histórica del detalle,
        // no la categoría actual del producto.
        return new LineaBase(
            idLinea,
            detalle.getIdDetallePedido(),
            detalle.getProducto().getIdProducto(),
            detalle.getCategoria().getIdCategoria(),
            detalle.getConfiguracionTributaria()
                .getIdConfiguracionTributaria(),
            detalle.getNombreProducto(),
            detalle.getNombreCategoria(),
            cantidad,
            ReglasConfiguracion.importe(
                detalle.getPrecioUnitario(),
                false,
                "Precio histórico"
            ),
            OrigenPrecio.HISTORICO,
            detalle.getClasificacionTributaria(),
            detalle.getPorcentajeImpuesto()
        );
    }

    // Construye una línea de unidades adicionales
    // utilizando el precio actualmente registrado.
    public LineaBase construirLineaAdicional(
            Long idLinea,
            Long idProducto,
            Integer cantidadAdicional) {

        ReglasConfiguracion.identificador(
            idLinea,
            "Línea comercial"
        );

        Producto producto = recuperarProducto(idProducto);

        int cantidad = ReglasConfiguracion.entero(
            cantidadAdicional,
            1,
            Integer.MAX_VALUE,
            "Cantidad adicional"
        );

        validarDisponibilidad(
            producto,
            cantidad
        );

        return construirLineaVigente(
            idLinea,
            producto,
            cantidad
        );
    }

    // Construye una línea utilizando las condiciones
    // comerciales y tributarias vigentes del producto.
    private LineaBase construirLineaVigente(
            Long idLinea,
            Producto producto,
            int cantidad) {

        if (producto.getConfiguracionTributaria() == null) {

            throw new IllegalStateException(
                "El producto no tiene configuración tributaria"
            );
        }

        // Conserva el identificador y nombre de la categoría
        // vigente al momento de construir la línea comercial.
        return new LineaBase(
            idLinea,
            null,
            producto.getIdProducto(),
            producto.getCategoria().getIdCategoria(),
            producto.getConfiguracionTributaria()
                .getIdConfiguracionTributaria(),
            producto.getNombre(),
            producto.getCategoria().getNombre(),
            cantidad,
            ReglasConfiguracion.importe(
                producto.getPrecioDeVenta(),
                false,
                "Precio vigente"
            ),
            OrigenPrecio.VIGENTE,
            null,
            null
        );
    }

    // CÁLCULO DE PRODUCTOS Y PROMOCIONES

    // Calcula los descuentos utilizando las promociones
    // que se encuentran comercialmente vigentes.
    public ResultadoPromociones calcularPromociones(
            List<LineaBase> lineas) {

        return motor.calcular(
            lineas,
            promociones.vigentes()
        );
    }

    // CÁLCULO COMERCIAL COMPLETO

    // Consolida las líneas, promociones, impuestos
    // y tarifa de entrega de una operación.
    public ResultadoComercial calcular(
            List<LineaBase> lineas,
            BigDecimal tarifaEntrega,
            ConfiguracionTributaria tributariaEntrega) {

        ResultadoPromociones resultado =
            calcularPromociones(lineas);

        BigDecimal tarifa = ReglasConfiguracion.importe(
            tarifaEntrega,
            true,
            "Tarifa de entrega"
        );

        Map<Long, BigDecimal> descuentos =
            consolidarDescuentos(resultado);

        List<LineaCalculada> calculadas =
            new ArrayList<>();

        List<DatosTributarios.Desglose> desgloses =
            new ArrayList<>();

        BigDecimal totalLineas = CERO;

        for (LineaBase linea : lineas) {

            BigDecimal subtotal =
                linea.precioUnitario().multiply(
                    BigDecimal.valueOf(
                        linea.cantidad()
                    )
                );

            BigDecimal descuento = descuentos.getOrDefault(
                linea.idLinea(),
                CERO
            );

            BigDecimal total =
                subtotal.subtract(descuento);

            if (total.signum() < 0) {

                throw new IllegalStateException(
                    "El total de la línea no puede ser negativo"
                );
            }

            DatosTributarios.Desglose tributacion =
                calcularTributacionLinea(
                    linea,
                    total
                );

            calculadas.add(
                new LineaCalculada(
                    linea,
                    subtotal,
                    descuento,
                    total,
                    tributacion
                )
            );

            desgloses.add(tributacion);

            totalLineas = totalLineas.add(total);
        }

        // Verifica que la suma de las líneas coincida
        // con el resultado del motor promocional.
        if (totalLineas.compareTo(
                resultado.subtotalConDescuentos()) != 0) {

            throw new IllegalStateException(
                "Los importes de las líneas no coinciden"
            );
        }

        DatosTributarios.Desglose entrega =
            calculoTributario.calcularEntrega(
                tarifa,
                tributariaEntrega
            );

        DatosTributarios.Totales totales =
            calculoTributario.consolidar(
                desgloses,
                entrega
            );

        BigDecimal totalOperacion =
            resultado.subtotalConDescuentos()
                .add(tarifa);

        totalOperacion = ReglasConfiguracion.importe(
            totalOperacion,
            false,
            "Total de la operación"
        );

        // Comprueba la consistencia entre los importes
        // comerciales y los importes tributarios.
        if (totales.total().compareTo(
                totalOperacion) != 0) {

            throw new IllegalStateException(
                "El total comercial y tributario no coinciden"
            );
        }

        return new ResultadoComercial(
            calculadas,
            resultado.promociones(),
            resultado.subtotalProductos(),
            resultado.totalDescuentos(),
            resultado.subtotalConDescuentos(),
            tarifa,
            entrega,
            totales,
            totalOperacion
        );
    }

    // CONSOLIDACIÓN DE DESCUENTOS

    // Suma los descuentos asignados a una línea
    // cuando participa en diferentes grupos promocionales.
    private Map<Long, BigDecimal> consolidarDescuentos(
            ResultadoPromociones resultado) {

        Map<Long, BigDecimal> descuentos =
            new HashMap<>();

        for (PromocionCalculada promocion :
                resultado.promociones()) {

            for (GrupoPromocional grupo :
                    promocion.grupos()) {

                for (AsignacionGrupo asignacion :
                        grupo.asignaciones()) {

                    descuentos.merge(
                        asignacion.idLinea(),
                        asignacion.descuentoAsignado(),
                        BigDecimal::add
                    );
                }
            }
        }

        BigDecimal total = descuentos.values()
            .stream()
            .reduce(CERO, BigDecimal::add);

        if (total.compareTo(
                resultado.totalDescuentos()) != 0) {

            throw new IllegalStateException(
                "La distribución de descuentos es inconsistente"
            );
        }

        return descuentos;
    }

    // CÁLCULO TRIBUTARIO POR LÍNEA

    // Utiliza las condiciones tributarias vigentes
    // o históricas según el origen de las unidades.
    private DatosTributarios.Desglose calcularTributacionLinea(
            LineaBase linea,
            BigDecimal total) {

        if (linea.origenPrecio() == OrigenPrecio.HISTORICO) {

            return calcularTributacionHistorica(
                linea,
                total
            );
        }

        ConfiguracionTributaria configuracion =
            tributarias.findById(
                linea.idConfiguracionTributaria()
            )
            .orElseThrow(() -> new EntityNotFoundException(
                "La configuración tributaria no existe"
            ));

        return calculoTributario.calcular(
            total,
            configuracion
        );
    }

    // Recalcula el importe tributario de unidades históricas
    // sin sustituir su clasificación ni porcentaje original.
    private DatosTributarios.Desglose calcularTributacionHistorica(
            LineaBase linea,
            BigDecimal importe) {

        BigDecimal total = ReglasConfiguracion.importe(
            importe,
            true,
            "Importe histórico"
        );

        ClasificacionTributaria clasificacion =
            linea.clasificacionHistorica();

        BigDecimal porcentaje =
            linea.porcentajeHistorico();

        if (clasificacion == null) {

            throw new IllegalStateException(
                "La clasificación histórica no existe"
            );
        }

        BigDecimal base = total;
        BigDecimal impuesto = CERO;

        switch (clasificacion) {

            case GRAVADO -> {

                if (porcentaje == null
                        || porcentaje.signum() <= 0
                        || porcentaje.compareTo(CIEN) > 0) {

                    throw new IllegalStateException(
                        "El porcentaje histórico es inválido"
                    );
                }

                base = total.multiply(CIEN).divide(
                    CIEN.add(porcentaje),
                    2,
                    RoundingMode.HALF_UP
                );

                impuesto = total.subtract(base);
            }

            case EXENTO -> {

                if (porcentaje == null
                        || porcentaje.signum() != 0) {

                    throw new IllegalStateException(
                        "La clasificación histórica exenta es inválida"
                    );
                }
            }

            case EXCLUIDO -> {

                if (porcentaje != null) {

                    throw new IllegalStateException(
                        "La clasificación excluida es inválida"
                    );
                }
            }

            case PENDIENTE_VALIDACION -> {

                // Reutiliza el servicio tributario para impedir
                // operaciones pendientes fuera del perfil de pruebas.
                ConfiguracionTributaria configuracion =
                    tributarias.findById(
                        linea.idConfiguracionTributaria()
                    )
                    .orElseThrow(() ->
                        new EntityNotFoundException(
                            "La configuración histórica no existe"
                        )
                    );

                if (porcentaje != null
                        || configuracion.getClasificacionTributaria()
                            != ClasificacionTributaria.PENDIENTE_VALIDACION) {

                    throw new IllegalStateException(
                        "La configuración histórica pendiente es inválida"
                    );
                }

                return calculoTributario.calcular(
                    total,
                    configuracion
                );
            }
        }

        return new DatosTributarios.Desglose(
            linea.idConfiguracionTributaria(),
            clasificacion,
            porcentaje,
            base,
            impuesto,
            total
        );
    }

    // VALIDACIÓN DE PRODUCTOS

    // Recupera un producto existente desde la base de datos.
    private Producto recuperarProducto(Long idProducto) {

        ReglasConfiguracion.identificador(
            idProducto,
            "Producto"
        );

        return productos.findById(idProducto)
            .orElseThrow(() -> new EntityNotFoundException(
                "El producto no existe"
            ));
    }

    // Comprueba que las unidades nuevas puedan adquirirse.
    private void validarDisponibilidad(
            Producto producto,
            int cantidad) {

        if (!Boolean.TRUE.equals(producto.getEstaActivo())
                || !Boolean.TRUE.equals(
                    producto.getCategoria().getActiva()
                )) {

            throw new IllegalStateException(
                "El producto no está disponible"
            );
        }

        if (producto.getCantidadDisponible() < cantidad) {

            throw new IllegalStateException(
                "El inventario disponible es insuficiente"
            );
        }
    }

    // Valida las cantidades de una operación nueva.
    private void validarCantidades(
            Map<Long, Integer> cantidades) {

        if (cantidades == null || cantidades.isEmpty()) {

            throw new IllegalArgumentException(
                "La operación requiere productos"
            );
        }

        for (var entrada : cantidades.entrySet()) {

            ReglasConfiguracion.identificador(
                entrada.getKey(),
                "Producto"
            );

            ReglasConfiguracion.entero(
                entrada.getValue(),
                1,
                Integer.MAX_VALUE,
                "Cantidad solicitada"
            );
        }
    }
}