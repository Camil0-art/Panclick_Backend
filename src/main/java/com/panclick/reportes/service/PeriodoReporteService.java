package com.panclick.reportes.service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;

import org.springframework.stereotype.Service;

import com.panclick.reportes.dto.DatosReporte.Periodo;
import com.panclick.reportes.dto.DatosReporte.TipoPeriodo;

// Calcula y valida los periodos utilizados
// en los reportes administrativos.
@Service
public class PeriodoReporteService {

    // ZONA HORARIA COMERCIAL

    private static final ZoneId ZONA_HORARIA =
            ZoneId.of("America/Bogota");

    // DEPENDENCIAS

    private final Clock reloj;

    // Constructor para utilizar el reloj
    // configurado en la aplicación.
    public PeriodoReporteService(Clock reloj) {
        this.reloj = reloj;
    }

    // Representa los límites utilizados
    // en las consultas de base de datos.
    public record Intervalo(
            Periodo periodo,
            LocalDateTime inicioInclusivo,
            LocalDateTime finExclusivo
    ) {
    }

    // Construye el intervalo correspondiente
    // al periodo solicitado por el administrador.
    public Intervalo calcular(
            TipoPeriodo tipo,
            LocalDate fechaReferencia,
            LocalDate fechaInicial,
            LocalDate fechaFinal) {

        if (tipo == null) {
            throw new IllegalArgumentException(
                    "Debe indicar el tipo de periodo"
            );
        }

        LocalDate referencia = fechaReferencia != null
                ? fechaReferencia
                : LocalDate.now(reloj.withZone(ZONA_HORARIA));

        LocalDate inicio;
        LocalDate fin;

        switch (tipo) {

            case DIARIO -> {
                inicio = referencia;
                fin = referencia;
            }

            case SEMANAL -> {

                // La semana comienza el lunes.
                inicio = referencia.with(
                        TemporalAdjusters.previousOrSame(
                                DayOfWeek.MONDAY
                        )
                );

                // La semana termina el domingo.
                fin = inicio.plusDays(6);
            }

            case MENSUAL -> {

                // Primer y último día del mes.
                inicio = referencia.withDayOfMonth(1);

                fin = referencia.with(
                        TemporalAdjusters.lastDayOfMonth()
                );
            }

            case PERSONALIZADO -> {

                if (fechaInicial == null
                        || fechaFinal == null) {

                    throw new IllegalArgumentException(
                            "Debe indicar ambas fechas"
                    );
                }

                inicio = fechaInicial;
                fin = fechaFinal;
            }

            default -> throw new IllegalArgumentException(
                    "Periodo no reconocido"
            );
        }

        // Evita intervalos invertidos.
        if (fin.isBefore(inicio)) {
            throw new IllegalArgumentException(
                    "La fecha final no puede ser anterior "
                    + "a la fecha inicial"
            );
        }

        // Valida el intervalo compatible con MySQL.
        if (inicio.getYear() < 1000
                || fin.getYear() > 9999
                || fin.equals(LocalDate.of(9999, 12, 31))) {

            throw new IllegalArgumentException(
                    "Periodo fuera del rango permitido"
            );
        }

        Periodo periodo = new Periodo(
                tipo,
                inicio,
                fin
        );

        // El límite superior exclusivo permite incluir
        // todas las operaciones del último día,
        // incluso aquellas con fracciones de segundo.
        return new Intervalo(
                periodo,
                inicio.atStartOfDay(),
                fin.plusDays(1).atStartOfDay()
        );
    }

    // Obtiene la fecha y hora comercial de generación.
    public LocalDateTime fechaGeneracion() {

        return LocalDateTime.now(
                reloj.withZone(ZONA_HORARIA)
        );
    }

    // Identifica la zona horaria del reporte.
    public String zonaHoraria() {
        return ZONA_HORARIA.getId();
    }
}