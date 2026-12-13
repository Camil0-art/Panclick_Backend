package com.panclick.ventas.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.panclick.ventas.model.EstadoIncidenciaPago;
import com.panclick.ventas.model.TipoIncidenciaPago;

// Agrupa los datos utilizados durante el registro,
// revisión y resolución de incidencias financieras.
public final class DatosIncidenciaPago {

    // Impide crear instancias de la clase contenedora.
    private DatosIncidenciaPago() {
    }

    // REGISTRO DE INCIDENCIAS

    // Identifica el problema financiero encontrado.
    // Los importes se calculan desde la base de datos.
    public record Registro(
        Long idPagoRelacionado,
        TipoIncidenciaPago tipoIncidencia,
        String motivo,
        String descripcionIncidencia
    ) {
    }

    // REVISIÓN DE INCIDENCIAS

    // Contiene las observaciones realizadas
    // durante el proceso de investigación.
    public record Revision(
        String observacionesRevision
    ) {
    }

    // RESOLUCIÓN DE INCIDENCIAS

    // Describe la solución aplicada al problema.
    // No permite modificar directamente los saldos.
    public record Resolucion(
        String descripcionResolucion
    ) {
    }

    // CONSULTA ADMINISTRATIVA

    // Conserva la situación financiera inicial
    // y la información resultante de la resolución.
    public record IncidenciaRegistrada(
        Long idIncidenciaPago,
        Long idPedido,
        Long idVenta,
        Long idPagoRelacionado,
        TipoIncidenciaPago tipoIncidencia,
        EstadoIncidenciaPago estadoActual,
        BigDecimal totalOperacion,
        BigDecimal valorNetoRecibido,
        BigDecimal valorFaltante,
        String motivo,
        String descripcionIncidencia,
        String observacionesRevision,
        String descripcionResolucion,
        BigDecimal valorNetoAlResolver,
        BigDecimal valorFaltanteAlResolver,
        Long idUsuarioQueRegistra,
        Long idUsuarioQueRevisa,
        Long idUsuarioQueResuelve,
        LocalDateTime fechaRegistro,
        LocalDateTime fechaInicioRevision,
        LocalDateTime fechaResolucion
    ) {
    }
}