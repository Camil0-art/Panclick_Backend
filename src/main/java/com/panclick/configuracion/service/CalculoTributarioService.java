package com.panclick.configuracion.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collection;

import org.springframework.stereotype.Service;

import com.panclick.configuracion.dto.DatosTributarios.Desglose;
import com.panclick.configuracion.dto.DatosTributarios.Totales;
import com.panclick.configuracion.model.ConfiguracionTributaria;
import com.panclick.configuracion.model.ClasificacionTributaria;

// Calcula los impuestos incluidos en los precios comerciales
// y conserva las condiciones tributarias utilizadas.
@Service
public class CalculoTributarioService {

    // CONSTANTES

    private static final ZoneId ZONA =
        ZoneId.of("America/Bogota");

    private static final BigDecimal CIEN =
        new BigDecimal("100");

    private static final BigDecimal CERO =
        new BigDecimal("0.00");

    // DEPENDENCIAS

    private final Clock reloj;
    private final PoliticaTributariaPruebas politica;

    // CONSTRUCTOR

    // Inyecta el reloj y el entorno para validar las vigencias
    // y restringir configuraciones tributarias pendientes.
    public CalculoTributarioService(
            Clock reloj,
            PoliticaTributariaPruebas politica) {

        this.reloj = reloj;
        this.politica = politica;
    }

    // CÁLCULO INDIVIDUAL

    // Desglosa un importe comercial utilizando una configuración
    // tributaria vigente y previamente recuperada por el servicio.
    public Desglose calcular(
            BigDecimal importe,
            ConfiguracionTributaria configuracion) {

        BigDecimal total = ReglasConfiguracion.importe(
            importe, true, "Importe tributario"
        );

        if (configuracion == null
                || configuracion.getIdConfiguracionTributaria() == null
                || configuracion.getClasificacionTributaria() == null) {

            throw new IllegalStateException(
                "No existe una configuración tributaria válida"
            );
        }

        ClasificacionTributaria clasificacion =
            configuracion.getClasificacionTributaria();

        BigDecimal porcentaje =
            configuracion.getPorcentajeImpuesto();

        // Las configuraciones pendientes solamente se permiten
        // cuando pruebas es el único perfil activo.
        if (clasificacion ==
                ClasificacionTributaria.PENDIENTE_VALIDACION) {

            if (!politica.permitePendiente()) {

                throw new IllegalStateException(
                    "La configuración tributaria requiere validación"
                );
            }

            if (porcentaje != null) {
                throw new IllegalStateException(
                    "La configuración pendiente no admite porcentaje"
                );
            }

            return new Desglose(
                configuracion.getIdConfiguracionTributaria(),
                clasificacion,
                null,
                total,
                CERO,
                total
            );
        }

        // Comprueba la activación y vigencia de la configuración.
        validarVigencia(configuracion);

        BigDecimal base;
        BigDecimal impuesto;

        switch (clasificacion) {

            case GRAVADO -> {

                if (porcentaje == null
                        || porcentaje.signum() <= 0
                        || porcentaje.compareTo(CIEN) > 0) {

                    throw new IllegalStateException(
                        "El porcentaje tributario es inválido"
                    );
                }

                // Calcula la base sin incrementar el precio final.
                base = total.multiply(CIEN).divide(
                    CIEN.add(porcentaje),
                    2,
                    RoundingMode.HALF_UP
                );

                // Conserva la igualdad entre base, impuesto y total.
                impuesto = total.subtract(base);
            }

            case EXENTO -> {

                if (porcentaje == null || porcentaje.signum() != 0) {
                    throw new IllegalStateException(
                        "Una configuración exenta requiere porcentaje cero"
                    );
                }

                base = total;
                impuesto = CERO;
            }

            case EXCLUIDO -> {

                if (porcentaje != null) {
                    throw new IllegalStateException(
                        "Una configuración excluida no admite porcentaje"
                    );
                }

                base = total;
                impuesto = CERO;
            }

            default -> throw new IllegalStateException(
                "Clasificación tributaria no admitida"
            );
        }

        return new Desglose(
            configuracion.getIdConfiguracionTributaria(),
            clasificacion,
            porcentaje,
            base,
            impuesto,
            total
        );
    }

    // CÁLCULO DE ENTREGA

    // Calcula el desglose de la tarifa de entrega.
    // Una entrega gratuita no genera bases ni impuestos.
    public Desglose calcularEntrega(
            BigDecimal tarifa,
            ConfiguracionTributaria configuracion) {

        BigDecimal total = ReglasConfiguracion.importe(
            tarifa, true, "Tarifa de entrega"
        );

        if (total.signum() == 0) {

            return new Desglose(
                null,
                null,
                null,
                CERO,
                CERO,
                CERO
            );
        }

        return calcular(total, configuracion);
    }

    // CONSOLIDACIÓN

    // Consolida las bases y los impuestos de los productos
    // y de la tarifa de entrega sin modificar sus desgloses.
    public Totales consolidar(
            Collection<Desglose> productos,
            Desglose entrega) {

        if (productos == null || entrega == null) {
            throw new IllegalArgumentException(
                "Los desgloses tributarios son obligatorios"
            );
        }

        BigDecimal gravada = CERO;
        BigDecimal exenta = CERO;
        BigDecimal excluida = CERO;
        BigDecimal pendiente = CERO;
        BigDecimal impuestos = CERO;
        BigDecimal total = CERO;

        var desgloses =
            new java.util.ArrayList<Desglose>(productos);

        desgloses.add(entrega);

        for (Desglose desglose : desgloses) {

            validarDesglose(desglose);

            if (desglose.clasificacion() != null) {

                switch (desglose.clasificacion()) {

                    case GRAVADO ->
                        gravada = gravada.add(
                            desglose.baseTributaria()
                        );

                    case EXENTO ->
                        exenta = exenta.add(
                            desglose.baseTributaria()
                        );

                    case PENDIENTE_VALIDACION -> pendiente = pendiente.add(desglose.baseTributaria());
                    case EXCLUIDO ->
                        excluida = excluida.add(
                            desglose.baseTributaria()
                        );
                }
            }

            impuestos = impuestos.add(
                desglose.valorImpuesto()
            );

            total = total.add(desglose.total());
        }

        BigDecimal consolidado = gravada
            .add(exenta)
            .add(excluida)
            .add(pendiente)
            .add(impuestos);

        if (consolidado.compareTo(total) != 0) {
            throw new IllegalStateException(
                "Los valores tributarios no coinciden con el total"
            );
        }

        // Comprueba que el total pueda almacenarse en MySQL.
        ReglasConfiguracion.importe(
            total, true, "Total tributario"
        );

        return new Totales(
            gravada,
            exenta,
            excluida,
            impuestos,
            total
        );
    }

    // VALIDACIONES INTERNAS

    // Comprueba que la configuración esté activa, validada y vigente.
    private void validarVigencia(
            ConfiguracionTributaria configuracion) {

        LocalDateTime ahora = LocalDateTime.ofInstant(
            reloj.instant(), ZONA
        );

        if (!Boolean.TRUE.equals(configuracion.getEstaActiva())
                || configuracion.getFechaValidacion() == null
                || configuracion.getFechaValidacion().isAfter(ahora)
                || configuracion.getReferenciaNormativa() == null
                || configuracion.getReferenciaNormativa().isBlank()
                || configuracion.getFechaInicioVigencia() == null
                || configuracion.getFechaInicioVigencia().isAfter(ahora)
                || (configuracion.getFechaFinVigencia() != null
                    && !ahora.isBefore(
                        configuracion.getFechaFinVigencia()))) {

            throw new IllegalStateException(
                "La configuración tributaria no está vigente"
            );
        }
    }

    // Comprueba la consistencia matemática de cada desglose.
    private void validarDesglose(Desglose desglose) {

        if (desglose == null
                || desglose.baseTributaria() == null
                || desglose.valorImpuesto() == null
                || desglose.total() == null
                || desglose.baseTributaria().signum() < 0
                || desglose.valorImpuesto().signum() < 0
                || desglose.baseTributaria()
                    .add(desglose.valorImpuesto())
                    .compareTo(desglose.total()) != 0
                || (desglose.clasificacion() == null
                    && desglose.total().signum() != 0)) {

            throw new IllegalArgumentException(
                "El desglose tributario es inconsistente"
            );
        }
    }
}
