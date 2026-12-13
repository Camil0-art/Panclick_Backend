package com.panclick.configuracion.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

import com.panclick.pedidos.model.ModalidadEntrega;

// Agrupa los datos utilizados para consultar y configurar
// las modalidades, horarios y franjas de entrega.
public final class DatosEntrega {

    // Impide crear instancias de la clase contenedora.
    private DatosEntrega() {
    }

    // Información pública de una modalidad de entrega.
    public record Modalidad(
        Long idConfiguracionEntrega,
        ModalidadEntrega modalidad,
        BigDecimal tarifaEntrega,
        BigDecimal valorMinimoPedido,
        Integer anticipacionMinimaMinutos,
        Integer anticipacionMaximaDias
    ) {
    }

    // Información pública de los horarios semanales.
    public record Horario(
        Long idHorario,
        Short numeroDiaSemana,
        LocalTime horaDeApertura,
        LocalTime horaDeCierre,
        Boolean estaActivo
    ) {
    }

    // Disponibilidad de una franja para una fecha específica.
    public record Franja(
        Long idFranjaEntrega,
        ModalidadEntrega modalidad,
        LocalDate fecha,
        LocalTime horaInicio,
        LocalTime horaFin,
        Integer cuposDisponibles
    ) {
    }

    // Datos seleccionados por el cliente para recibir su pedido.
    public record Seleccion(
        ModalidadEntrega modalidad,
        Long idFranjaEntrega,
        LocalDate fechaEntrega,
        String nombreReceptor,
        String telefonoReceptor,
        String municipio,
        String barrio,
        String direccion,
        String referenciasEntrega
    ) {
    }

    // Datos del receptor después de aplicar las validaciones.
    public record Receptor(
        String nombreReceptor,
        String telefonoReceptor,
        String municipio,
        String barrio,
        String direccion,
        String referenciasEntrega
    ) {
    }
}