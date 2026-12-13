package com.panclick.reportes.service;

import java.time.LocalDate;
import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.catalogo.service.ActorCatalogo;
import com.panclick.reportes.dto.DatosReporte.*;
import com.panclick.reportes.repository.ConsultaReporteRepository;

// Coordina la generación de reportes comerciales.
//
// El acceso está restringido al administrador
// y las operaciones son exclusivamente de lectura.
@Service
@PreAuthorize("hasRole('ADMINISTRADOR')")
@Transactional(
        readOnly = true,
        isolation = Isolation.REPEATABLE_READ
)
public class ReporteService {

    // MONEDA COMERCIAL

    private static final String MONEDA = "COP";

    // DEPENDENCIAS

    private final ActorCatalogo actor;
    private final PeriodoReporteService periodos;
    private final ConsultaReporteRepository consultas;
    private final ConsolidacionReporteService consolidacion;

    // Constructor para integrar los componentes
    // encargados de generar el reporte.
    public ReporteService(
            ActorCatalogo actor,
            PeriodoReporteService periodos,
            ConsultaReporteRepository consultas,
            ConsolidacionReporteService consolidacion) {

        this.actor = actor;
        this.periodos = periodos;
        this.consultas = consultas;
        this.consolidacion = consolidacion;
    }

    // GENERACION DEL REPORTE

    // Consulta y consolida las operaciones comerciales
    // correspondientes al periodo seleccionado.
    public Reporte generar(
            TipoPeriodo tipo,
            LocalDate fechaReferencia,
            LocalDate fechaInicial,
            LocalDate fechaFinal) {

        // Verifica que el administrador autenticado
        // conserve su cuenta activa y su rol vigente.
        actor.administrador(false);

        // Calcula los límites temporales del reporte.
        var intervalo = periodos.calcular(
                tipo,
                fechaReferencia,
                fechaInicial,
                fechaFinal
        );

        // Consulta las ventas comerciales válidas.
        List<VentaReportada> ventas = consultas
                .consultarVentasValidas(
                        intervalo.inicioInclusivo(),
                        intervalo.finExclusivo()
                )
                .stream()
                .map(consolidacion::convertirVenta)
                .toList();

        // Consulta los pagos confirmados.
        List<PagoReportado> pagos = consultas
                .consultarPagosConfirmados(
                        intervalo.inicioInclusivo(),
                        intervalo.finExclusivo()
                )
                .stream()
                .map(consolidacion::convertirPago)
                .toList();

        // Consulta las devoluciones realizadas.
        List<DevolucionReportada> devoluciones = consultas
                .consultarDevolucionesRealizadas(
                        intervalo.inicioInclusivo(),
                        intervalo.finExclusivo()
                )
                .stream()
                .map(consolidacion::convertirDevolucion)
                .toList();

        // Consulta las anulaciones comerciales.
        List<AnulacionReportada> anulaciones = consultas
                .consultarVentasAnuladas(
                        intervalo.inicioInclusivo(),
                        intervalo.finExclusivo()
                )
                .stream()
                .map(consolidacion::convertirAnulacion)
                .toList();

        // Calcula los indicadores generales.
        ResumenComercial resumen =
                consolidacion.consolidar(
                        ventas,
                        pagos,
                        devoluciones,
                        anulaciones
                );

        // Construye el resultado que posteriormente
        // podrá consultarse o exportarse a PDF y Excel.
        return new Reporte(
                intervalo.periodo(),
                periodos.fechaGeneracion(),
                MONEDA,
                periodos.zonaHoraria(),
                resumen,
                ventas,
                pagos,
                devoluciones,
                anulaciones
        );
    }
}