package com.panclick.configuracion.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import jakarta.persistence.EntityManager;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Isolation;

import com.panclick.configuracion.dto.DatosEntrega;
import com.panclick.configuracion.model.AlcanceCierre;
import com.panclick.configuracion.model.ConfiguracionEntrega;
import com.panclick.configuracion.model.FranjaEntrega;
import com.panclick.configuracion.model.HorarioAtencion;
import com.panclick.configuracion.repository.CierreEspecialRepository;
import com.panclick.configuracion.repository.ConfiguracionEntregaRepository;
import com.panclick.configuracion.repository.FranjaEntregaRepository;
import com.panclick.configuracion.repository.HorarioAtencionRepository;

import com.panclick.pedidos.model.EstadoPedido;
import com.panclick.pedidos.model.ModalidadEntrega;
import com.panclick.pedidos.repository.PedidoRepository;

// Gestiona las consultas y validaciones necesarias
// para seleccionar una modalidad y una franja de entrega.
@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class EntregaService {

    // CONSTANTES

    private static final ZoneId ZONA =
        ZoneId.of("America/Bogota");

    // DEPENDENCIAS

    private final ConfiguracionEntregaRepository configuraciones;
    private final HorarioAtencionRepository horarios;
    private final FranjaEntregaRepository franjas;
    private final CierreEspecialRepository cierres;
    private final PedidoRepository pedidos;
    private final BloqueoEntregaService bloqueos;
    private final ReceptorEntregaService receptores;
    private final EntityManager entidades;
    private final Clock reloj;

    // CONSTRUCTOR

    // Inyecta los repositorios, servicios y reloj necesarios
    // para consultar y validar la disponibilidad de entregas.
    public EntregaService(
            ConfiguracionEntregaRepository configuraciones,
            HorarioAtencionRepository horarios,
            FranjaEntregaRepository franjas,
            CierreEspecialRepository cierres,
            PedidoRepository pedidos,
            BloqueoEntregaService bloqueos,
            ReceptorEntregaService receptores,
            EntityManager entidades,
            Clock reloj) {

        this.configuraciones = configuraciones;
        this.horarios = horarios;
        this.franjas = franjas;
        this.cierres = cierres;
        this.pedidos = pedidos;
        this.bloqueos = bloqueos;
        this.receptores = receptores;
        this.entidades = entidades;
        this.reloj = reloj;
    }

    // CONSULTAS

    // Consulta las modalidades habilitadas para los clientes.
    public List<DatosEntrega.Modalidad> modalidades() {

        return configuraciones.findByEstaActivaTrue()
            .stream()
            .map(c -> new DatosEntrega.Modalidad(
                c.getIdConfiguracionEntrega(),
                c.getModalidadEntrega(),
                c.getTarifaEntrega(),
                c.getValorMinimoPedido(),
                c.getAnticipacionMinimaMinutos(),
                c.getAnticipacionMaximaDias()
            ))
            .toList();
    }

    // Consulta los horarios semanales de atención.
    public List<DatosEntrega.Horario> horarios() {

        return horarios.findAllByOrderByNumeroDiaSemanaAsc()
            .stream()
            .map(h -> new DatosEntrega.Horario(
                h.getIdHorario(),
                h.getNumeroDiaSemana(),
                h.getHoraDeApertura(),
                h.getHoraDeCierre(),
                h.getEstaActivo()
            ))
            .toList();
    }

    // Consulta las franjas disponibles para una fecha y modalidad.
    // La consulta no reserva ni consume cupos.
    public List<DatosEntrega.Franja> disponibilidad(
            ModalidadEntrega modalidad,
            LocalDate fecha) {

        if (modalidad == null || fecha == null) {
            throw new IllegalArgumentException(
                "La modalidad y la fecha son obligatorias"
            );
        }

        ConfiguracionEntrega configuracion =
            configuraciones
                .findByModalidadEntregaAndEstaActivaTrue(modalidad)
                .orElseThrow(() -> new IllegalStateException(
                    "La modalidad no está disponible"
                ));

        LocalDateTime ahora = ahora();

        validarFecha(fecha, configuracion, ahora);

        short dia = (short) fecha.getDayOfWeek().getValue();

        var horario =
            horarios.findByNumeroDiaSemanaAndEstaActivoTrue(dia);

        if (horario.isEmpty()) {
            return List.of();
        }

        var opciones = franjas
            .findByHorario_IdHorarioAndConfiguracionEntrega_IdConfiguracionEntregaAndEstaActivaTrueOrderByHoraInicioAsc(
                horario.get().getIdHorario(),
                configuracion.getIdConfiguracionEntrega()
            );

        List<DatosEntrega.Franja> disponibles =
            new ArrayList<>();

        for (FranjaEntrega franja : opciones) {

            if (!esUtilizable(franja, configuracion, fecha, ahora)) {
                continue;
            }

            int cupos = cuposDisponibles(franja, fecha);

            if (cupos > 0) {

                disponibles.add(new DatosEntrega.Franja(
                    franja.getIdFranjaEntrega(),
                    modalidad,
                    fecha,
                    franja.getHoraInicio(),
                    franja.getHoraFin(),
                    cupos
                ));
            }
        }

        return List.copyOf(disponibles);
    }

    // VALIDACIÓN DE COTIZACIONES

    // Valida las condiciones de entrega de una cotización
    // sin reservar inventario ni consumir cupos.
    public EntregaValidada cotizar(
            DatosEntrega.Seleccion seleccion,
            BigDecimal subtotalConDescuentos) {

        validarSeleccion(seleccion);

        ConfiguracionEntrega configuracion =
            configuraciones
                .findByModalidadEntregaAndEstaActivaTrue(
                    seleccion.modalidad()
                )
                .orElseThrow(() -> new IllegalStateException(
                    "La modalidad no está disponible"
                ));

        FranjaEntrega franja = franjas
            .findById(seleccion.idFranjaEntrega())
            .orElseThrow(() -> new IllegalArgumentException(
                "La franja seleccionada no existe"
            ));

        return validar(
            seleccion,
            subtotalConDescuentos,
            configuracion,
            franja
        );
    }

    // VALIDACIÓN TRANSACCIONAL

    // Revalida la entrega dentro de la transacción que confirma
    // el pedido y conserva los bloqueos hasta guardar la operación.
    @Transactional(
        propagation = Propagation.MANDATORY,
        isolation = Isolation.READ_COMMITTED
    )
    public EntregaValidada confirmar(
            DatosEntrega.Seleccion seleccion,
            BigDecimal subtotalConDescuentos) {

        validarSeleccion(seleccion);

        // Bloquea la modalidad antes de bloquear la franja.
        ConfiguracionEntrega configuracion =
            bloqueos.bloquearModalidad(
                seleccion.modalidad()
            );

        FranjaEntrega franja = franjas
            .buscarPorIdConBloqueo(
                seleccion.idFranjaEntrega()
            )
            .orElseThrow(() -> new IllegalArgumentException(
                "La franja seleccionada no existe"
            ));

        // Actualiza los datos después de adquirir el bloqueo.
        entidades.refresh(franja);

        return validar(
            seleccion,
            subtotalConDescuentos,
            configuracion,
            franja
        );
    }

    // VALIDACIONES INTERNAS

    // Comprueba la selección, importe mínimo, receptor y cupos.
    private EntregaValidada validar(
            DatosEntrega.Seleccion seleccion,
            BigDecimal subtotalConDescuentos,
            ConfiguracionEntrega configuracion,
            FranjaEntrega franja) {

        LocalDateTime ahora = ahora();

        validarFecha(
            seleccion.fechaEntrega(),
            configuracion,
            ahora
        );

        if (!esUtilizable(
                franja,
                configuracion,
                seleccion.fechaEntrega(),
                ahora)) {

            throw new IllegalStateException(
                "La franja seleccionada ya no está disponible"
            );
        }

        if (cuposDisponibles(
                franja, seleccion.fechaEntrega()) <= 0) {

            throw new IllegalStateException(
                "No hay cupos disponibles para la franja"
            );
        }

        BigDecimal subtotal = ReglasConfiguracion.importe(
            subtotalConDescuentos,
            false,
            "Subtotal después de descuentos"
        );

        if (subtotal.compareTo(
                configuracion.getValorMinimoPedido()) < 0) {

            throw new IllegalStateException(
                "El pedido no alcanza el importe mínimo de entrega"
            );
        }

        BigDecimal tarifa = ReglasConfiguracion.importe(
            configuracion.getTarifaEntrega(),
            true,
            "Tarifa de entrega"
        );

        if (seleccion.modalidad() == ModalidadEntrega.RECOGIDA
                && tarifa.signum() != 0) {

            throw new IllegalStateException(
                "La recogida debe ser gratuita"
            );
        }

        DatosEntrega.Receptor receptor =
            receptores.validar(seleccion);

        return new EntregaValidada(
            configuracion,
            franja,
            seleccion.fechaEntrega(),
            receptor,
            tarifa
        );
    }

    // Comprueba los datos básicos de la selección.
    private void validarSeleccion(
            DatosEntrega.Seleccion seleccion) {

        if (seleccion == null
                || seleccion.modalidad() == null
                || seleccion.fechaEntrega() == null) {

            throw new IllegalArgumentException(
                "La selección de entrega está incompleta"
            );
        }

        ReglasConfiguracion.identificador(
            seleccion.idFranjaEntrega(),
            "Franja de entrega"
        );
    }

    // Comprueba que la fecha esté dentro del horizonte permitido.
    private void validarFecha(
            LocalDate fecha,
            ConfiguracionEntrega configuracion,
            LocalDateTime ahora) {

        if (fecha.isBefore(ahora.toLocalDate())
                || fecha.isAfter(
                    ahora.toLocalDate().plusDays(
                        configuracion.getAnticipacionMaximaDias()
                    ))) {

            throw new IllegalArgumentException(
                "La fecha está fuera del intervalo permitido"
            );
        }
    }

    // Comprueba la modalidad, horario, anticipación
    // y ausencia de cierres especiales.
    private boolean esUtilizable(
            FranjaEntrega franja,
            ConfiguracionEntrega configuracion,
            LocalDate fecha,
            LocalDateTime ahora) {

        if (!Boolean.TRUE.equals(configuracion.getEstaActiva())
                || !Boolean.TRUE.equals(franja.getEstaActiva())
                || !Objects.equals(
                    franja.getConfiguracionEntrega()
                        .getIdConfiguracionEntrega(),
                    configuracion.getIdConfiguracionEntrega())) {

            return false;
        }

        HorarioAtencion horario = franja.getHorario();

        if (!Boolean.TRUE.equals(horario.getEstaActivo())
                || horario.getNumeroDiaSemana().intValue()
                    != fecha.getDayOfWeek().getValue()
                || franja.getHoraInicio()
                    .isBefore(horario.getHoraDeApertura())
                || franja.getHoraFin()
                    .isAfter(horario.getHoraDeCierre())
                || !franja.getHoraFin()
                    .isAfter(franja.getHoraInicio())) {

            return false;
        }

        LocalDateTime inicio =
            fecha.atTime(franja.getHoraInicio());

        LocalDateTime fin =
            fecha.atTime(franja.getHoraFin());

        LocalDateTime minimo = ahora.plusMinutes(
            configuracion.getAnticipacionMinimaMinutos()
        );

        LocalDateTime maximo = ahora.plusDays(
            configuracion.getAnticipacionMaximaDias()
        );

        if (!inicio.isAfter(ahora)
                || inicio.isBefore(minimo)
                || inicio.isAfter(maximo)) {

            return false;
        }

        AlcanceCierre alcance =
            AlcanceCierre.valueOf(
                configuracion.getModalidadEntrega().name()
            );

        return !cierres.existeCierreAplicable(
            inicio,
            fin,
            AlcanceCierre.TOTAL,
            alcance
        );
    }

    // Calcula los cupos restantes descontando los pedidos
    // que no se encuentran cancelados.
    private int cuposDisponibles(
            FranjaEntrega franja,
            LocalDate fecha) {

        long ocupados = pedidos
            .countByFranjaEntrega_IdFranjaEntregaAndFechaEntregaAndEstadoActualNot(
                franja.getIdFranjaEntrega(),
                fecha,
                EstadoPedido.CANCELADO
            );

        return (int) Math.max(
            0L,
            (long) franja.getCupoMaximo() - ocupados
        );
    }

    // Obtiene la fecha y hora comercial de Colombia.
    private LocalDateTime ahora() {

        return LocalDateTime.ofInstant(
            reloj.instant(),
            ZONA
        );
    }

    // RESULTADO INTERNO

    // Conserva la selección validada para construir el pedido.
    // No debe exponerse directamente mediante un controlador REST.
    public record EntregaValidada(
        ConfiguracionEntrega configuracion,
        FranjaEntrega franja,
        LocalDate fechaEntrega,
        DatosEntrega.Receptor receptor,
        BigDecimal tarifaEntrega
    ) {
    }
}