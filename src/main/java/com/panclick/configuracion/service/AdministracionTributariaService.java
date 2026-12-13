package com.panclick.configuracion.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import jakarta.persistence.EntityNotFoundException;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;

import com.panclick.catalogo.service.ActorCatalogo;

import com.panclick.configuracion.dto.DatosAdministracionEntrega.*;

import com.panclick.configuracion.model.ClasificacionTributaria;
import com.panclick.configuracion.model.ConfiguracionTributaria;
import com.panclick.configuracion.repository.ConfiguracionTributariaRepository;

// Administra las versiones tributarias conservando
// las condiciones históricas utilizadas en operaciones comerciales.
@Service
@PreAuthorize("hasRole('ADMINISTRADOR')")
@Transactional(
    readOnly = true,
    isolation = Isolation.READ_COMMITTED
)
public class AdministracionTributariaService {

    // CONSTANTES

    private static final ZoneId ZONA =
        ZoneId.of("America/Bogota");

    private static final BigDecimal CIEN =
        new BigDecimal("100");

    // DEPENDENCIAS

    private final ActorCatalogo actor;
    private final ConfiguracionTributariaRepository tributarias;
    private final Clock reloj;

    // CONSTRUCTOR

    // Inyecta el servicio de autorización, el repositorio
    // tributario y el reloj utilizado para validar las vigencias.
    public AdministracionTributariaService(
            ActorCatalogo actor,
            ConfiguracionTributariaRepository tributarias,
            Clock reloj) {

        this.actor = actor;
        this.tributarias = tributarias;
        this.reloj = reloj;
    }

    // CONSULTAS

    // Consulta todas las configuraciones tributarias registradas.
    public List<TributariaSalida> consultarTodas() {

        actor.administrador(false);

        return tributarias.findAll()
            .stream()
            .map(this::convertir)
            .toList();
    }

    // Consulta una configuración tributaria por su identificador.
    public TributariaSalida consultarPorId(Long id) {

        actor.administrador(false);

        ReglasConfiguracion.identificador(
            id, "Configuración tributaria"
        );

        ConfiguracionTributaria configuracion =
            tributarias.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(
                    "La configuración tributaria no existe"
                ));

        return convertir(configuracion);
    }

    // REGISTRO DE VERSIONES

    // Registra una nueva configuración tributaria sin modificar
    // las versiones utilizadas anteriormente.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public TributariaSalida crear(TributariaEntrada datos) {

        var responsable = actor.administrador(true);

        if (datos == null
                || datos.clasificacionTributaria() == null) {

            throw new IllegalArgumentException(
                "Los datos tributarios son obligatorios"
            );
        }

        String nombre = ReglasConfiguracion.texto(
            datos.nombre(),
            2,
            100,
            "Nombre de la configuración"
        );

        int version = ReglasConfiguracion.entero(
            datos.version(),
            1,
            Integer.MAX_VALUE,
            "Versión tributaria"
        );

        String descripcion =
            ReglasConfiguracion.textoOpcional(
                datos.descripcion(),
                500,
                "Descripción tributaria"
            );

        String referencia =
            ReglasConfiguracion.textoOpcional(
                datos.referenciaNormativa(),
                500,
                "Referencia normativa"
            );

        boolean activa = ReglasConfiguracion.indicador(
            datos.estaActiva(),
            "Estado de la configuración"
        );

        BigDecimal porcentaje = validarPorcentaje(
            datos.clasificacionTributaria(),
            datos.porcentajeImpuesto()
        );

        validarFechas(
            datos.fechaValidacion(),
            datos.fechaInicioVigencia(),
            datos.fechaFinVigencia()
        );

        // Una configuración activa requiere respaldo normativo.
        if (activa) {

            validarActivacion(
                datos.clasificacionTributaria(),
                referencia,
                datos.fechaValidacion(),
                datos.fechaInicioVigencia(),
                datos.fechaFinVigencia()
            );
        }

        // Comprueba que el número de versión no esté registrado.
        var versiones =
            tributarias.findByNombreOrderByVersionDesc(nombre);

        if (versiones.stream().anyMatch(
                c -> c.getVersion().equals(version))) {

            throw new IllegalArgumentException(
                "La versión tributaria ya existe"
            );
        }

        // Las nuevas versiones deben ser superiores a las existentes.
        if (!versiones.isEmpty()
                && version <= versiones.getFirst().getVersion()) {

            throw new IllegalArgumentException(
                "La nueva versión debe ser superior a la anterior"
            );
        }

        ConfiguracionTributaria configuracion =
            new ConfiguracionTributaria();

        configuracion.setUsuarioResponsable(responsable);
        configuracion.setNombre(nombre);
        configuracion.setVersion(version);
        configuracion.setDescripcion(descripcion);

        configuracion.setClasificacionTributaria(
            datos.clasificacionTributaria()
        );

        configuracion.setPorcentajeImpuesto(porcentaje);
        configuracion.setReferenciaNormativa(referencia);

        configuracion.setFechaValidacion(
            datos.fechaValidacion()
        );

        configuracion.setFechaInicioVigencia(
            datos.fechaInicioVigencia()
        );

        configuracion.setFechaFinVigencia(
            datos.fechaFinVigencia()
        );

        configuracion.setEstaActiva(activa);

        return convertir(
            tributarias.saveAndFlush(configuracion)
        );
    }

    // ACTIVACIÓN Y DESACTIVACIÓN

    // Cambia la disponibilidad de una configuración tributaria
    // sin modificar sus porcentajes ni su clasificación histórica.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public TributariaSalida cambiarActivacion(
            Long id,
            ActivacionTributaria datos) {

        var responsable = actor.administrador(true);

        ReglasConfiguracion.identificador(
            id, "Configuración tributaria"
        );

        if (datos == null) {
            throw new IllegalArgumentException(
                "El estado de activación es obligatorio"
            );
        }

        boolean activa = ReglasConfiguracion.indicador(
            datos.estaActiva(),
            "Estado de la configuración"
        );

        ConfiguracionTributaria configuracion =
            tributarias.buscarPorIdConBloqueo(id)
                .orElseThrow(() -> new EntityNotFoundException(
                    "La configuración tributaria no existe"
                ));

        if (activa) {

            validarPorcentaje(
                configuracion.getClasificacionTributaria(),
                configuracion.getPorcentajeImpuesto()
            );

            validarFechas(
                configuracion.getFechaValidacion(),
                configuracion.getFechaInicioVigencia(),
                configuracion.getFechaFinVigencia()
            );

            validarActivacion(
                configuracion.getClasificacionTributaria(),
                configuracion.getReferenciaNormativa(),
                configuracion.getFechaValidacion(),
                configuracion.getFechaInicioVigencia(),
                configuracion.getFechaFinVigencia()
            );
        }

        configuracion.setEstaActiva(activa);
        configuracion.setUsuarioResponsable(responsable);

        return convertir(
            tributarias.saveAndFlush(configuracion)
        );
    }

    // VALIDACIONES

    // Valida el porcentaje según la clasificación tributaria.
    private BigDecimal validarPorcentaje(
            ClasificacionTributaria clasificacion,
            BigDecimal porcentaje) {

        if (clasificacion == null) {
            throw new IllegalArgumentException(
                "La clasificación tributaria es obligatoria"
            );
        }

        switch (clasificacion) {

            case GRAVADO -> {

                if (porcentaje == null
                        || porcentaje.signum() <= 0
                        || porcentaje.compareTo(CIEN) > 0) {

                    throw new IllegalArgumentException(
                        "El porcentaje gravado es inválido"
                    );
                }
            }

            case EXENTO -> {

                if (porcentaje == null
                        || porcentaje.signum() != 0) {

                    throw new IllegalArgumentException(
                        "La clasificación exenta requiere porcentaje cero"
                    );
                }
            }

            case EXCLUIDO, PENDIENTE_VALIDACION -> {

                if (porcentaje != null) {

                    throw new IllegalArgumentException(
                        "La clasificación no admite porcentaje"
                    );
                }

                return null;
            }
        }

        try {

            // Conserva la precisión de DECIMAL(7,4).
            return porcentaje.setScale(
                4,
                RoundingMode.UNNECESSARY
            );

        } catch (ArithmeticException excepcion) {

            throw new IllegalArgumentException(
                "El porcentaje admite hasta cuatro decimales"
            );
        }
    }

    // Valida las fechas de respaldo y vigencia tributaria.
    private void validarFechas(
            LocalDateTime validacion,
            LocalDateTime inicio,
            LocalDateTime fin) {

        validarFechaIndividual(validacion);
        validarFechaIndividual(inicio);
        validarFechaIndividual(fin);

        if (validacion != null && validacion.isAfter(ahora())) {

            throw new IllegalArgumentException(
                "La fecha de validación no puede ser futura"
            );
        }

        if (fin != null
                && (inicio == null || !fin.isAfter(inicio))) {

            throw new IllegalArgumentException(
                "El intervalo de vigencia es inválido"
            );
        }
    }

    // Comprueba que una fecha pueda almacenarse en MySQL.
    private void validarFechaIndividual(LocalDateTime fecha) {

        if (fecha != null
                && (fecha.getYear() < 1000
                    || fecha.getYear() > 9999
                    || fecha.getNano() != 0)) {

            throw new IllegalArgumentException(
                "La fecha tributaria es inválida"
            );
        }
    }

    // Comprueba las condiciones necesarias para activar
    // una configuración tributaria.
    private void validarActivacion(
            ClasificacionTributaria clasificacion,
            String referencia,
            LocalDateTime validacion,
            LocalDateTime inicio,
            LocalDateTime fin) {

        if (clasificacion ==
                ClasificacionTributaria.PENDIENTE_VALIDACION) {

            throw new IllegalStateException(
                "No se puede activar una configuración pendiente"
            );
        }

        if (referencia == null
                || referencia.isBlank()
                || validacion == null
                || inicio == null) {

            throw new IllegalArgumentException(
                "La activación requiere respaldo y vigencia tributaria"
            );
        }

        if (fin != null && !fin.isAfter(ahora())) {

            throw new IllegalStateException(
                "La configuración tributaria está vencida"
            );
        }
    }

    // CONVERSIÓN

    // Convierte una configuración tributaria en su DTO administrativo.
    private TributariaSalida convertir(
            ConfiguracionTributaria configuracion) {

        return new TributariaSalida(
            configuracion.getIdConfiguracionTributaria(),
            configuracion.getNombre(),
            configuracion.getVersion(),
            configuracion.getDescripcion(),
            configuracion.getClasificacionTributaria(),
            configuracion.getPorcentajeImpuesto(),
            configuracion.getReferenciaNormativa(),
            configuracion.getFechaValidacion(),
            configuracion.getFechaInicioVigencia(),
            configuracion.getFechaFinVigencia(),
            configuracion.getEstaActiva()
        );
    }

    // Obtiene la fecha y hora comercial de Colombia.
    private LocalDateTime ahora() {

        return LocalDateTime.ofInstant(
            reloj.instant(), ZONA
        );
    }
}