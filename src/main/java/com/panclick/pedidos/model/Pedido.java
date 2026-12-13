package com.panclick.pedidos.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.LocalDateTime;

import com.panclick.usuarios.model.Usuario;
import com.panclick.carrito.model.Carrito;
import com.panclick.ventas.model.MetodoPago;
import com.panclick.ventas.model.EstadoPago;
import com.panclick.configuracion.model.ConfiguracionEntrega;
import com.panclick.configuracion.model.FranjaEntrega;
import com.panclick.configuracion.model.ConfiguracionTributaria;
import com.panclick.configuracion.model.ClasificacionTributaria;

// Representa la tabla pedidos
@Entity
@Table(name = "pedidos")
public class Pedido {

    // Identificador del pedido
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_pedido")
    private Long idPedido;

    // Cliente que realiza el pedido
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario", nullable = false)
    private Usuario usuario;

    // Carrito de origen
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_carrito", nullable = false, unique = true)
    private Carrito carrito;

    // Usuario responsable
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario_responsable")
    private Usuario usuarioResponsable;

    // Método de pago seleccionado
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_metodo_pago_seleccionado")
    private MetodoPago metodoPagoSeleccionado;

    // Configuración de entrega
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_configuracion_entrega", nullable = false)
    private ConfiguracionEntrega configuracionEntrega;

    // Franja de entrega
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_franja_entrega", nullable = false)
    private FranjaEntrega franjaEntrega;

    // Configuración tributaria de la entrega
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_configuracion_tributaria_entrega")
    private ConfiguracionTributaria configuracionTributariaEntrega;

    // Estado del pedido
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_actual", nullable = false)
    private EstadoPedido estadoActual = EstadoPedido.PENDIENTE;

    // Modalidad de entrega
    @Enumerated(EnumType.STRING)
    @Column(name = "modalidad_entrega", nullable = false)
    private ModalidadEntrega modalidadEntrega;

    // Datos del receptor
    @Column(name = "nombre_receptor", nullable = false, length = 200)
    private String nombreReceptor;

    @Column(name = "telefono_receptor", nullable = false, length = 10)
    private String telefonoReceptor;

    // Dirección de entrega
    @Column(name = "municipio", length = 100)
    private String municipio;

    @Column(name = "barrio", length = 100)
    private String barrio;

    @Column(name = "direccion", length = 200)
    private String direccion;

    @Column(name = "referencias_entrega", length = 500)
    private String referenciasEntrega;

    // Fecha y horario de entrega
    @Column(name = "fecha_entrega", nullable = false)
    private LocalDate fechaEntrega;

    @Column(name = "hora_inicio_entrega", nullable = false)
    private LocalTime horaInicioEntrega;

    @Column(name = "hora_fin_entrega", nullable = false)
    private LocalTime horaFinEntrega;

    // Valores comerciales
    @Column(name = "subtotal_productos", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal subtotalProductos;

    @Column(name = "total_descuentos", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal totalDescuentos = BigDecimal.ZERO;

    @Column(name = "tarifa_entrega", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal tarifaEntrega = BigDecimal.ZERO;

    // Desglose tributario
    @Column(name = "total_base_gravada", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal totalBaseGravada = BigDecimal.ZERO;

    @Column(name = "total_base_exenta", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal totalBaseExenta = BigDecimal.ZERO;

    @Column(name = "total_base_excluida", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal totalBaseExcluida = BigDecimal.ZERO;

    @Column(name = "total_impuestos", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal totalImpuestos = BigDecimal.ZERO;

    // Tributación de la entrega
    @Enumerated(EnumType.STRING)
    @Column(name = "clasificacion_tributaria_entrega")
    private ClasificacionTributaria clasificacionTributariaEntrega;

    @Column(name = "porcentaje_impuesto_entrega",
            precision = 7, scale = 4)
    private BigDecimal porcentajeImpuestoEntrega;

    @Column(name = "base_tributaria_entrega", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal baseTributariaEntrega = BigDecimal.ZERO;

    @Column(name = "impuesto_entrega", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal impuestoEntrega = BigDecimal.ZERO;

    // Total del pedido
    @Column(name = "total_pedido", nullable = false,
            precision = 15, scale = 2)
    private BigDecimal totalPedido;

    // Estado general del pago
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_pago", nullable = false)
    private EstadoPago estadoPago = EstadoPago.PENDIENTE;

    // Fechas del proceso
    @Column(name = "fecha_inicio_preparacion")
    private LocalDateTime fechaInicioPreparacion;

    @Column(name = "fecha_entrega_real")
    private LocalDateTime fechaEntregaReal;

    // Datos de cancelación
    @Column(name = "fecha_cancelacion")
    private LocalDateTime fechaCancelacion;

    @Column(name = "motivo_cancelacion", length = 500)
    private String motivoCancelacion;

    // Fechas administradas por MySQL
    @Column(name = "fecha_de_creacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaDeCreacion;

    @Column(name = "fecha_ultima_actualizacion", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime fechaUltimaActualizacion;

    // Constructor vacío
    public Pedido() {
    }

    // Getters y Setters

    public Long getIdPedido() {
        return idPedido;
    }

    public void setIdPedido(Long idPedido) {
        this.idPedido = idPedido;
    }

    public Usuario getUsuario() {
        return usuario;
    }

    public void setUsuario(Usuario usuario) {
        this.usuario = usuario;
    }

    public Carrito getCarrito() {
        return carrito;
    }

    public void setCarrito(Carrito carrito) {
        this.carrito = carrito;
    }

    public Usuario getUsuarioResponsable() {
        return usuarioResponsable;
    }

    public void setUsuarioResponsable(Usuario usuarioResponsable) {
        this.usuarioResponsable = usuarioResponsable;
    }

    public MetodoPago getMetodoPagoSeleccionado() {
        return metodoPagoSeleccionado;
    }

    public void setMetodoPagoSeleccionado(
            MetodoPago metodoPagoSeleccionado) {
        this.metodoPagoSeleccionado = metodoPagoSeleccionado;
    }

    public ConfiguracionEntrega getConfiguracionEntrega() {
        return configuracionEntrega;
    }

    public void setConfiguracionEntrega(
            ConfiguracionEntrega configuracionEntrega) {
        this.configuracionEntrega = configuracionEntrega;
    }

    public FranjaEntrega getFranjaEntrega() {
        return franjaEntrega;
    }

    public void setFranjaEntrega(FranjaEntrega franjaEntrega) {
        this.franjaEntrega = franjaEntrega;
    }

    public ConfiguracionTributaria getConfiguracionTributariaEntrega() {
        return configuracionTributariaEntrega;
    }

    public void setConfiguracionTributariaEntrega(
            ConfiguracionTributaria configuracionTributariaEntrega) {
        this.configuracionTributariaEntrega = configuracionTributariaEntrega;
    }

    public EstadoPedido getEstadoActual() {
        return estadoActual;
    }

    public void setEstadoActual(EstadoPedido estadoActual) {
        this.estadoActual = estadoActual;
    }

    public ModalidadEntrega getModalidadEntrega() {
        return modalidadEntrega;
    }

    public void setModalidadEntrega(ModalidadEntrega modalidadEntrega) {
        this.modalidadEntrega = modalidadEntrega;
    }

    public String getNombreReceptor() {
        return nombreReceptor;
    }

    public void setNombreReceptor(String nombreReceptor) {
        this.nombreReceptor = nombreReceptor;
    }

    public String getTelefonoReceptor() {
        return telefonoReceptor;
    }

    public void setTelefonoReceptor(String telefonoReceptor) {
        this.telefonoReceptor = telefonoReceptor;
    }

    public String getMunicipio() {
        return municipio;
    }

    public void setMunicipio(String municipio) {
        this.municipio = municipio;
    }

    public String getBarrio() {
        return barrio;
    }

    public void setBarrio(String barrio) {
        this.barrio = barrio;
    }

    public String getDireccion() {
        return direccion;
    }

    public void setDireccion(String direccion) {
        this.direccion = direccion;
    }

    public String getReferenciasEntrega() {
        return referenciasEntrega;
    }

    public void setReferenciasEntrega(String referenciasEntrega) {
        this.referenciasEntrega = referenciasEntrega;
    }

    public LocalDate getFechaEntrega() {
        return fechaEntrega;
    }

    public void setFechaEntrega(LocalDate fechaEntrega) {
        this.fechaEntrega = fechaEntrega;
    }

    public LocalTime getHoraInicioEntrega() {
        return horaInicioEntrega;
    }

    public void setHoraInicioEntrega(LocalTime horaInicioEntrega) {
        this.horaInicioEntrega = horaInicioEntrega;
    }

    public LocalTime getHoraFinEntrega() {
        return horaFinEntrega;
    }

    public void setHoraFinEntrega(LocalTime horaFinEntrega) {
        this.horaFinEntrega = horaFinEntrega;
    }

    public BigDecimal getSubtotalProductos() {
        return subtotalProductos;
    }

    public void setSubtotalProductos(BigDecimal subtotalProductos) {
        this.subtotalProductos = subtotalProductos;
    }

    public BigDecimal getTotalDescuentos() {
        return totalDescuentos;
    }

    public void setTotalDescuentos(BigDecimal totalDescuentos) {
        this.totalDescuentos = totalDescuentos;
    }

    public BigDecimal getTarifaEntrega() {
        return tarifaEntrega;
    }

    public void setTarifaEntrega(BigDecimal tarifaEntrega) {
        this.tarifaEntrega = tarifaEntrega;
    }

    public BigDecimal getTotalBaseGravada() {
        return totalBaseGravada;
    }

    public void setTotalBaseGravada(BigDecimal totalBaseGravada) {
        this.totalBaseGravada = totalBaseGravada;
    }

    public BigDecimal getTotalBaseExenta() {
        return totalBaseExenta;
    }

    public void setTotalBaseExenta(BigDecimal totalBaseExenta) {
        this.totalBaseExenta = totalBaseExenta;
    }

    public BigDecimal getTotalBaseExcluida() {
        return totalBaseExcluida;
    }

    public void setTotalBaseExcluida(BigDecimal totalBaseExcluida) {
        this.totalBaseExcluida = totalBaseExcluida;
    }

    public BigDecimal getTotalImpuestos() {
        return totalImpuestos;
    }

    public void setTotalImpuestos(BigDecimal totalImpuestos) {
        this.totalImpuestos = totalImpuestos;
    }

    public ClasificacionTributaria getClasificacionTributariaEntrega() {
        return clasificacionTributariaEntrega;
    }

    public void setClasificacionTributariaEntrega(
            ClasificacionTributaria clasificacionTributariaEntrega) {
        this.clasificacionTributariaEntrega = clasificacionTributariaEntrega;
    }

    public BigDecimal getPorcentajeImpuestoEntrega() {
        return porcentajeImpuestoEntrega;
    }

    public void setPorcentajeImpuestoEntrega(
            BigDecimal porcentajeImpuestoEntrega) {
        this.porcentajeImpuestoEntrega = porcentajeImpuestoEntrega;
    }

    public BigDecimal getBaseTributariaEntrega() {
        return baseTributariaEntrega;
    }

    public void setBaseTributariaEntrega(BigDecimal baseTributariaEntrega) {
        this.baseTributariaEntrega = baseTributariaEntrega;
    }

    public BigDecimal getImpuestoEntrega() {
        return impuestoEntrega;
    }

    public void setImpuestoEntrega(BigDecimal impuestoEntrega) {
        this.impuestoEntrega = impuestoEntrega;
    }

    public BigDecimal getTotalPedido() {
        return totalPedido;
    }

    public void setTotalPedido(BigDecimal totalPedido) {
        this.totalPedido = totalPedido;
    }

    public EstadoPago getEstadoPago() {
        return estadoPago;
    }

    public void setEstadoPago(EstadoPago estadoPago) {
        this.estadoPago = estadoPago;
    }

    public LocalDateTime getFechaInicioPreparacion() {
        return fechaInicioPreparacion;
    }

    public void setFechaInicioPreparacion(
            LocalDateTime fechaInicioPreparacion) {
        this.fechaInicioPreparacion = fechaInicioPreparacion;
    }

    public LocalDateTime getFechaEntregaReal() {
        return fechaEntregaReal;
    }

    public void setFechaEntregaReal(LocalDateTime fechaEntregaReal) {
        this.fechaEntregaReal = fechaEntregaReal;
    }

    public LocalDateTime getFechaCancelacion() {
        return fechaCancelacion;
    }

    public void setFechaCancelacion(LocalDateTime fechaCancelacion) {
        this.fechaCancelacion = fechaCancelacion;
    }

    public String getMotivoCancelacion() {
        return motivoCancelacion;
    }

    public void setMotivoCancelacion(String motivoCancelacion) {
        this.motivoCancelacion = motivoCancelacion;
    }

    public LocalDateTime getFechaDeCreacion() {
        return fechaDeCreacion;
    }

    public LocalDateTime getFechaUltimaActualizacion() {
        return fechaUltimaActualizacion;
    }
}