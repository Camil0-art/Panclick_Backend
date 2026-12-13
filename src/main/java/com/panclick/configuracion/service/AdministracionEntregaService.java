package com.panclick.configuracion.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.EntityNotFoundException;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;

import com.panclick.catalogo.service.ActorCatalogo;

import com.panclick.configuracion.dto.DatosEntrega;
import com.panclick.configuracion.dto.DatosAdministracionEntrega.*;

import com.panclick.configuracion.model.AlcanceCierre;
import com.panclick.configuracion.model.CierreEspecial;
import com.panclick.configuracion.model.ConfiguracionEntrega;
import com.panclick.configuracion.model.ConfiguracionTributaria;
import com.panclick.configuracion.model.FranjaEntrega;
import com.panclick.configuracion.model.HorarioAtencion;

import com.panclick.configuracion.repository.CierreEspecialRepository;
import com.panclick.configuracion.repository.ConfiguracionEntregaRepository;
import com.panclick.configuracion.repository.ConfiguracionTributariaRepository;
import com.panclick.configuracion.repository.FranjaEntregaRepository;
import com.panclick.configuracion.repository.HorarioAtencionRepository;

import com.panclick.pedidos.model.EstadoPedido;
import com.panclick.pedidos.model.ModalidadEntrega;

// Gestiona las configuraciones administrativas de atención
// y entrega utilizadas por los pedidos.
@Service
@PreAuthorize("hasRole('ADMINISTRADOR')")
@Transactional(
    readOnly = true,
    isolation = Isolation.READ_COMMITTED
)
public class AdministracionEntregaService {

    // CONSTANTES

    private static final ZoneId ZONA =
        ZoneId.of("America/Bogota");

    // DEPENDENCIAS

    private final ActorCatalogo actor;
    private final BloqueoEntregaService bloqueos;
    private final ConfiguracionEntregaRepository configuraciones;
    private final ConfiguracionTributariaRepository tributarias;
    private final HorarioAtencionRepository horarios;
    private final FranjaEntregaRepository franjas;
    private final CierreEspecialRepository cierres;
    private final CalculoTributarioService calculoTributario;
    private final EntityManager entidades;
    private final Clock reloj;

    // CONSTRUCTOR

    // Inyecta los repositorios y servicios necesarios para
    // administrar las condiciones de atención y entrega.
    public AdministracionEntregaService(
            ActorCatalogo actor,
            BloqueoEntregaService bloqueos,
            ConfiguracionEntregaRepository configuraciones,
            ConfiguracionTributariaRepository tributarias,
            HorarioAtencionRepository horarios,
            FranjaEntregaRepository franjas,
            CierreEspecialRepository cierres,
            CalculoTributarioService calculoTributario,
            EntityManager entidades,
            Clock reloj) {

        this.actor = actor;
        this.bloqueos = bloqueos;
        this.configuraciones = configuraciones;
        this.tributarias = tributarias;
        this.horarios = horarios;
        this.franjas = franjas;
        this.cierres = cierres;
        this.calculoTributario = calculoTributario;
        this.entidades = entidades;
        this.reloj = reloj;
    }

    // CONSULTAS ADMINISTRATIVAS

    // Consulta todas las modalidades, incluidas las inactivas.
    public List<ModalidadSalida> consultarModalidades() {

        actor.administrador(false);

        return configuraciones.findAll()
            .stream()
            .map(this::convertirModalidad)
            .toList();
    }

    // Consulta los horarios semanales de atención.
    public List<DatosEntrega.Horario> consultarHorarios() {

        actor.administrador(false);

        return horarios.findAllByOrderByNumeroDiaSemanaAsc()
            .stream()
            .map(this::convertirHorario)
            .toList();
    }

    // Consulta todas las franjas configuradas.
    public List<FranjaSalida> consultarFranjas() {

        actor.administrador(false);

        return franjas.findAll()
            .stream()
            .map(this::convertirFranja)
            .toList();
    }

    // Consulta los cierres especiales activos e inactivos.
    public List<CierreSalida> consultarCierres() {

        actor.administrador(false);

        return cierres.findAllByOrderByFechaHoraInicioDesc()
            .stream()
            .map(this::convertirCierre)
            .toList();
    }

    // ADMINISTRACIÓN DE HORARIOS

    // Actualiza un horario semanal sin eliminar su historial.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DatosEntrega.Horario actualizarHorario(
            Long idHorario,
            HorarioEntrada datos) {

        var responsable = actor.administrador(true);

        ReglasConfiguracion.identificador(
            idHorario, "Horario"
        );

        if (datos == null) {
            throw new IllegalArgumentException(
                "Los datos del horario son obligatorios"
            );
        }

        ReglasConfiguracion.intervalo(
            datos.horaDeApertura(),
            datos.horaDeCierre()
        );

        boolean activo = ReglasConfiguracion.indicador(
            datos.estaActivo(),
            "Estado del horario"
        );

        // Los horarios pueden afectar ambas modalidades.
        bloqueos.bloquearTodas();

        HorarioAtencion horario = entidades.find(
            HorarioAtencion.class,
            idHorario,
            LockModeType.PESSIMISTIC_WRITE
        );

        if (horario == null) {
            throw new EntityNotFoundException(
                "El horario no existe"
            );
        }

        // Impide dejar franjas activas fuera del nuevo horario.
        for (FranjaEntrega franja :
                franjas.findByHorario_IdHorario(idHorario)) {

            if (!Boolean.TRUE.equals(franja.getEstaActiva())) {
                continue;
            }

            if (!activo
                    || franja.getHoraInicio()
                        .isBefore(datos.horaDeApertura())
                    || franja.getHoraFin()
                        .isAfter(datos.horaDeCierre())) {

                throw new IllegalStateException(
                    "Debe ajustar las franjas activas del horario"
                );
            }
        }

        horario.setHoraDeApertura(datos.horaDeApertura());
        horario.setHoraDeCierre(datos.horaDeCierre());
        horario.setEstaActivo(activo);
        horario.setUsuarioResponsable(responsable);

        return convertirHorario(horarios.save(horario));
    }

    // ADMINISTRACIÓN DE MODALIDADES

    // Actualiza los parámetros comerciales de una modalidad.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ModalidadSalida actualizarModalidad(
            ModalidadEntrega modalidad,
            ModalidadEntrada datos) {

        var responsable = actor.administrador(true);

        if (modalidad == null || datos == null) {
            throw new IllegalArgumentException(
                "La modalidad y sus datos son obligatorios"
            );
        }

        BigDecimal tarifa = ReglasConfiguracion.importe(
            datos.tarifaEntrega(),
            true,
            "Tarifa de entrega"
        );

        BigDecimal minimo = ReglasConfiguracion.importe(
            datos.valorMinimoPedido(),
            true,
            "Valor mínimo del pedido"
        );

        int anticipacionMinima = ReglasConfiguracion.entero(
            datos.anticipacionMinimaMinutos(),
            0,
            Integer.MAX_VALUE,
            "Anticipación mínima"
        );

        int anticipacionMaxima = ReglasConfiguracion.entero(
            datos.anticipacionMaximaDias(),
            0,
            Integer.MAX_VALUE,
            "Anticipación máxima"
        );

        boolean activa = ReglasConfiguracion.indicador(
            datos.estaActiva(),
            "Estado de la modalidad"
        );

        // Comprueba la coherencia entre minutos y días.
        if ((long) anticipacionMinima >
                (long) anticipacionMaxima * 1440L) {

            throw new IllegalArgumentException(
                "La anticipación mínima supera la máxima"
            );
        }

        if (modalidad == ModalidadEntrega.RECOGIDA
                && tarifa.signum() != 0) {

            throw new IllegalArgumentException(
                "La recogida debe ser gratuita"
            );
        }

        ConfiguracionEntrega configuracion =
            bloqueos.bloquearModalidad(modalidad);

        ConfiguracionTributaria tributaria = null;

        // Recupera la configuración tributaria cuando se proporciona.
        if (datos.idConfiguracionTributaria() != null) {

            Long id = ReglasConfiguracion.identificador(
                datos.idConfiguracionTributaria(),
                "Configuración tributaria"
            );

            tributaria = tributarias
                .buscarPorIdConBloqueoLectura(id)
                .orElseThrow(() -> new EntityNotFoundException(
                    "La configuración tributaria no existe"
                ));
        }

        // Una tarifa positiva requiere una configuración tributaria.
        if (tarifa.signum() > 0) {

            if (tributaria == null) {
                throw new IllegalArgumentException(
                    "La tarifa requiere configuración tributaria"
                );
            }

            // Comprueba las condiciones tributarias antes de activar.
            if (activa) {
                calculoTributario.calcularEntrega(
                    tarifa, tributaria
                );
            }
        }

        configuracion.setTarifaEntrega(tarifa);
        configuracion.setValorMinimoPedido(minimo);
        configuracion.setAnticipacionMinimaMinutos(
            anticipacionMinima
        );
        configuracion.setAnticipacionMaximaDias(
            anticipacionMaxima
        );
        configuracion.setConfiguracionTributaria(tributaria);
        configuracion.setEstaActiva(activa);
        configuracion.setUsuarioResponsable(responsable);

        return convertirModalidad(
            configuraciones.save(configuracion)
        );
    }

    // ADMINISTRACIÓN DE FRANJAS

    // Registra una nueva franja semanal.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public FranjaSalida crearFranja(FranjaEntrada datos) {

        return guardarFranja(null, datos);
    }

    // Actualiza una franja existente.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public FranjaSalida actualizarFranja(
            Long idFranja,
            FranjaEntrada datos) {

        ReglasConfiguracion.identificador(
            idFranja, "Franja"
        );

        return guardarFranja(idFranja, datos);
    }

    // Valida y almacena una franja nueva o existente.
    private FranjaSalida guardarFranja(
            Long idFranja,
            FranjaEntrada datos) {

        var responsable = actor.administrador(true);

        if (datos == null) {
            throw new IllegalArgumentException(
                "Los datos de la franja son obligatorios"
            );
        }

        Long idHorario = ReglasConfiguracion.identificador(
            datos.idHorario(),
            "Horario"
        );

        Long idConfiguracion =
            ReglasConfiguracion.identificador(
                datos.idConfiguracionEntrega(),
                "Configuración de entrega"
            );

        ReglasConfiguracion.intervalo(
            datos.horaInicio(),
            datos.horaFin()
        );

        int cupo = ReglasConfiguracion.entero(
            datos.cupoMaximo(),
            1,
            Integer.MAX_VALUE,
            "Cupo máximo"
        );

        boolean activa = ReglasConfiguracion.indicador(
            datos.estaActiva(),
            "Estado de la franja"
        );

        // Coordina las modificaciones que pueden afectar
        // la disponibilidad de ambas modalidades.
        bloqueos.bloquearTodas();

        HorarioAtencion horario = horarios.findById(idHorario)
            .orElseThrow(() -> new EntityNotFoundException(
                "El horario no existe"
            ));

        ConfiguracionEntrega configuracion =
            configuraciones.findById(idConfiguracion)
                .orElseThrow(() -> new EntityNotFoundException(
                    "La modalidad no existe"
                ));

        if (datos.horaInicio()
                .isBefore(horario.getHoraDeApertura())
                || datos.horaFin()
                .isAfter(horario.getHoraDeCierre())) {

            throw new IllegalArgumentException(
                "La franja debe estar dentro del horario de atención"
            );
        }

        if (activa
                && !Boolean.TRUE.equals(horario.getEstaActivo())) {

            throw new IllegalStateException(
                "No se puede activar una franja de un horario inactivo"
            );
        }

        FranjaEntrega franja;

        if (idFranja == null) {

            franja = new FranjaEntrega();

        } else {

            franja = franjas.buscarPorIdConBloqueo(idFranja)
                .orElseThrow(() -> new EntityNotFoundException(
                    "La franja no existe"
                ));

            entidades.refresh(franja);

            // Una franja utilizada conserva su identidad histórica.
            if (tienePedidos(idFranja)
                    && (!Objects.equals(
                        franja.getHorario().getIdHorario(),
                        idHorario
                    )
                    || !Objects.equals(
                        franja.getConfiguracionEntrega()
                            .getIdConfiguracionEntrega(),
                        idConfiguracion
                    )
                    || !franja.getHoraInicio()
                        .equals(datos.horaInicio())
                    || !franja.getHoraFin()
                        .equals(datos.horaFin()))) {

                throw new IllegalStateException(
                    "La franja tiene historial. Cree una nueva franja"
                );
            }

            // Impide reducir el cupo por debajo de las
            // reservas existentes para fechas actuales o futuras.
            if (cupo < mayorOcupacionVigente(idFranja)) {

                throw new IllegalStateException(
                    "El cupo es inferior a las reservas existentes"
                );
            }
        }

        // Comprueba duplicados y cruces con otras franjas activas.
        validarCruces(
            idFranja,
            idHorario,
            idConfiguracion,
            datos.horaInicio(),
            datos.horaFin(),
            activa
        );

        franja.setHorario(horario);
        franja.setConfiguracionEntrega(configuracion);
        franja.setHoraInicio(datos.horaInicio());
        franja.setHoraFin(datos.horaFin());
        franja.setCupoMaximo(cupo);
        franja.setEstaActiva(activa);
        franja.setUsuarioResponsable(responsable);

        return convertirFranja(
            franjas.saveAndFlush(franja)
        );
    }

    // Comprueba si una franja ha sido utilizada por algún pedido.
    private boolean tienePedidos(Long idFranja) {

        Long cantidad = entidades.createQuery("""
            SELECT COUNT(p)
            FROM Pedido p
            WHERE p.franjaEntrega.idFranjaEntrega = :id
            """, Long.class)
            .setParameter("id", idFranja)
            .getSingleResult();

        return cantidad > 0;
    }

    // Obtiene la mayor cantidad de pedidos no cancelados
    // reservados para una misma fecha en la franja.
    private long mayorOcupacionVigente(Long idFranja) {

        List<Long> ocupaciones = entidades.createQuery("""
            SELECT COUNT(p)
            FROM Pedido p
            WHERE p.franjaEntrega.idFranjaEntrega = :id
            AND p.fechaEntrega >= :fecha
            AND p.estadoActual <> :cancelado
            GROUP BY p.fechaEntrega
            """, Long.class)
            .setParameter("id", idFranja)
            .setParameter("fecha", ahora().toLocalDate())
            .setParameter("cancelado", EstadoPedido.CANCELADO)
            .getResultList();

        return ocupaciones.stream()
            .mapToLong(Long::longValue)
            .max()
            .orElse(0L);
    }

    // Impide duplicar franjas o superponer intervalos activos
    // dentro del mismo horario y modalidad.
    private void validarCruces(
            Long idFranja,
            Long idHorario,
            Long idConfiguracion,
            LocalTime inicio,
            LocalTime fin,
            boolean activa) {

        for (FranjaEntrega existente :
                franjas.findByHorario_IdHorario(idHorario)) {

            if (Objects.equals(
                    existente.getIdFranjaEntrega(), idFranja)) {
                continue;
            }

            if (!Objects.equals(
                    existente.getConfiguracionEntrega()
                        .getIdConfiguracionEntrega(),
                    idConfiguracion)) {

                continue;
            }

            boolean duplicada =
                existente.getHoraInicio().equals(inicio)
                && existente.getHoraFin().equals(fin);

            if (duplicada) {
                throw new IllegalArgumentException(
                    "Ya existe una franja con el mismo intervalo"
                );
            }

            boolean cruce =
                inicio.isBefore(existente.getHoraFin())
                && fin.isAfter(existente.getHoraInicio());

            if (activa
                    && Boolean.TRUE.equals(existente.getEstaActiva())
                    && cruce) {

                throw new IllegalArgumentException(
                    "La franja se superpone con otra franja activa"
                );
            }
        }
    }

    // ADMINISTRACIÓN DE CIERRES ESPECIALES

    // Registra un cierre especial de atención o entrega.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CierreSalida crearCierre(CierreEntrada datos) {

        return guardarCierre(null, datos);
    }

    // Actualiza un cierre especial existente.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CierreSalida actualizarCierre(
            Long idCierre,
            CierreEntrada datos) {

        ReglasConfiguracion.identificador(
            idCierre, "Cierre especial"
        );

        return guardarCierre(idCierre, datos);
    }

    // Valida y almacena un cierre especial.
    private CierreSalida guardarCierre(
            Long idCierre,
            CierreEntrada datos) {

        var responsable = actor.administrador(true);

        if (datos == null
                || datos.fechaHoraInicio() == null
                || datos.fechaHoraFin() == null
                || datos.alcanceCierre() == null) {

            throw new IllegalArgumentException(
                "Los datos del cierre están incompletos"
            );
        }

        LocalDateTime inicio = datos.fechaHoraInicio();
        LocalDateTime fin = datos.fechaHoraFin();

        if (!fin.isAfter(inicio)
                || inicio.getNano() != 0
                || fin.getNano() != 0
                || inicio.getYear() < 1000
                || fin.getYear() > 9999) {

            throw new IllegalArgumentException(
                "El intervalo del cierre es inválido"
            );
        }

        String motivo = ReglasConfiguracion.texto(
            datos.motivo(),
            1,
            500,
            "Motivo del cierre"
        );

        boolean activo = ReglasConfiguracion.indicador(
            datos.estaActivo(),
            "Estado del cierre"
        );

        // Los cierres pueden afectar ambas modalidades.
        bloqueos.bloquearTodas();

        CierreEspecial cierre;

        if (idCierre == null) {

            cierre = new CierreEspecial();

        } else {

            cierre = cierres.buscarPorIdConBloqueo(idCierre)
                .orElseThrow(() -> new EntityNotFoundException(
                    "El cierre especial no existe"
                ));
        }

        // Impide registrar un cierre activo que afecte
        // pedidos pendientes de entrega ya confirmados.
        if (activo && existenPedidosAfectados(
                inicio, fin, datos.alcanceCierre())) {

            throw new IllegalStateException(
                "El cierre afecta pedidos que requieren gestión previa"
            );
        }

        cierre.setFechaHoraInicio(inicio);
        cierre.setFechaHoraFin(fin);
        cierre.setAlcanceCierre(datos.alcanceCierre());
        cierre.setMotivo(motivo);
        cierre.setEstaActivo(activo);
        cierre.setUsuarioResponsable(responsable);

        return convertirCierre(
            cierres.saveAndFlush(cierre)
        );
    }

    // Comprueba si un cierre coincide con pedidos
    // que todavía no han sido entregados ni cancelados.
    private boolean existenPedidosAfectados(
            LocalDateTime inicio,
            LocalDateTime fin,
            AlcanceCierre alcance) {

        var consulta = entidades.createQuery("""
            SELECT p
            FROM Pedido p
            WHERE p.fechaEntrega BETWEEN :inicio AND :fin
            AND p.estadoActual NOT IN :terminales
            """, com.panclick.pedidos.model.Pedido.class)
            .setParameter("inicio", inicio.toLocalDate())
            .setParameter("fin", fin.toLocalDate())
            .setParameter("terminales", List.of(
                EstadoPedido.CANCELADO,
                EstadoPedido.ENTREGADO
            ));

        return consulta.getResultStream().anyMatch(pedido -> {

            if (alcance != AlcanceCierre.TOTAL
                    && !alcance.name().equals(
                        pedido.getModalidadEntrega().name())) {

                return false;
            }

            LocalDateTime inicioPedido =
                pedido.getFechaEntrega().atTime(
                    pedido.getHoraInicioEntrega()
                );

            LocalDateTime finPedido =
                pedido.getFechaEntrega().atTime(
                    pedido.getHoraFinEntrega()
                );

            return inicioPedido.isBefore(fin)
                && finPedido.isAfter(inicio);
        });
    }

    // CONVERSIONES

    // Convierte una configuración de entrega en su DTO administrativo.
    private ModalidadSalida convertirModalidad(
            ConfiguracionEntrega configuracion) {

        Long idTributaria =
            configuracion.getConfiguracionTributaria() == null
                ? null
                : configuracion.getConfiguracionTributaria()
                    .getIdConfiguracionTributaria();

        return new ModalidadSalida(
            configuracion.getIdConfiguracionEntrega(),
            configuracion.getModalidadEntrega(),
            configuracion.getTarifaEntrega(),
            configuracion.getValorMinimoPedido(),
            configuracion.getAnticipacionMinimaMinutos(),
            configuracion.getAnticipacionMaximaDias(),
            idTributaria,
            configuracion.getEstaActiva()
        );
    }

    // Convierte un horario en su DTO de consulta.
    private DatosEntrega.Horario convertirHorario(
            HorarioAtencion horario) {

        return new DatosEntrega.Horario(
            horario.getIdHorario(),
            horario.getNumeroDiaSemana(),
            horario.getHoraDeApertura(),
            horario.getHoraDeCierre(),
            horario.getEstaActivo()
        );
    }

    // Convierte una franja en su DTO administrativo.
    private FranjaSalida convertirFranja(
            FranjaEntrega franja) {

        return new FranjaSalida(
            franja.getIdFranjaEntrega(),
            franja.getHorario().getIdHorario(),
            franja.getConfiguracionEntrega()
                .getIdConfiguracionEntrega(),
            franja.getConfiguracionEntrega()
                .getModalidadEntrega(),
            franja.getHorario().getNumeroDiaSemana(),
            franja.getHoraInicio(),
            franja.getHoraFin(),
            franja.getCupoMaximo(),
            franja.getEstaActiva()
        );
    }

    // Convierte un cierre especial en su DTO administrativo.
    private CierreSalida convertirCierre(
            CierreEspecial cierre) {

        return new CierreSalida(
            cierre.getIdCierreEspecial(),
            cierre.getFechaHoraInicio(),
            cierre.getFechaHoraFin(),
            cierre.getAlcanceCierre(),
            cierre.getMotivo(),
            cierre.getEstaActivo()
        );
    }

    // Obtiene la fecha y hora comercial de Colombia.
    private LocalDateTime ahora() {

        return LocalDateTime.ofInstant(
            reloj.instant(), ZONA
        );
    }
}