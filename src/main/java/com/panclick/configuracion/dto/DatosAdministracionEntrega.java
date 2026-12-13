package com.panclick.configuracion.dto;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.time.LocalDateTime;

import com.panclick.configuracion.model.AlcanceCierre;
import com.panclick.configuracion.model.ClasificacionTributaria;
import com.panclick.pedidos.model.ModalidadEntrega;

// Agrupa los datos utilizados para administrar las configuraciones
// de entrega, horarios, franjas, cierres e impuestos.
public final class DatosAdministracionEntrega {

    // Impide crear instancias de la clase contenedora.
    private DatosAdministracionEntrega() {
    }

    // Datos necesarios para actualizar un horario semanal.
    public record HorarioEntrada(
        LocalTime horaDeApertura,
        LocalTime horaDeCierre,
        Boolean estaActivo
    ) {
    }

    // Datos necesarios para actualizar una modalidad de entrega.
    public record ModalidadEntrada(
        BigDecimal tarifaEntrega,
        BigDecimal valorMinimoPedido,
        Integer anticipacionMinimaMinutos,
        Integer anticipacionMaximaDias,
        Long idConfiguracionTributaria,
        Boolean estaActiva
    ) {
    }

    // Información administrativa de una modalidad.
    public record ModalidadSalida(
        Long idConfiguracionEntrega,
        ModalidadEntrega modalidad,
        BigDecimal tarifaEntrega,
        BigDecimal valorMinimoPedido,
        Integer anticipacionMinimaMinutos,
        Integer anticipacionMaximaDias,
        Long idConfiguracionTributaria,
        Boolean estaActiva
    ) {
    }

    // Datos necesarios para registrar o actualizar una franja.
    public record FranjaEntrada(
        Long idHorario,
        Long idConfiguracionEntrega,
        LocalTime horaInicio,
        LocalTime horaFin,
        Integer cupoMaximo,
        Boolean estaActiva
    ) {
    }

    // Información administrativa de una franja semanal.
    public record FranjaSalida(
        Long idFranjaEntrega,
        Long idHorario,
        Long idConfiguracionEntrega,
        ModalidadEntrega modalidad,
        Short numeroDiaSemana,
        LocalTime horaInicio,
        LocalTime horaFin,
        Integer cupoMaximo,
        Boolean estaActiva
    ) {
    }

    // Datos necesarios para registrar un cierre especial.
    public record CierreEntrada(
        LocalDateTime fechaHoraInicio,
        LocalDateTime fechaHoraFin,
        AlcanceCierre alcanceCierre,
        String motivo,
        Boolean estaActivo
    ) {
    }

    // Información administrativa de un cierre especial.
    public record CierreSalida(
        Long idCierreEspecial,
        LocalDateTime fechaHoraInicio,
        LocalDateTime fechaHoraFin,
        AlcanceCierre alcanceCierre,
        String motivo,
        Boolean estaActivo
    ) {
    }

    // Datos necesarios para registrar una versión tributaria.
    public record TributariaEntrada(
        String nombre,
        Integer version,
        String descripcion,
        ClasificacionTributaria clasificacionTributaria,
        BigDecimal porcentajeImpuesto,
        String referenciaNormativa,
        LocalDateTime fechaValidacion,
        LocalDateTime fechaInicioVigencia,
        LocalDateTime fechaFinVigencia,
        Boolean estaActiva
    ) {
    }

    // Información administrativa de una configuración tributaria.
    public record TributariaSalida(
        Long idConfiguracionTributaria,
        String nombre,
        Integer version,
        String descripcion,
        ClasificacionTributaria clasificacionTributaria,
        BigDecimal porcentajeImpuesto,
        String referenciaNormativa,
        LocalDateTime fechaValidacion,
        LocalDateTime fechaInicioVigencia,
        LocalDateTime fechaFinVigencia,
        Boolean estaActiva
    ) {
    }

    // Datos necesarios para cambiar la disponibilidad
    // de una configuración tributaria existente.
    public record ActivacionTributaria(
        Boolean estaActiva
    ) {
    }
}