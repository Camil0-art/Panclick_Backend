package com.panclick.ventas.service;

import java.util.List;
import java.util.Objects;

import jakarta.persistence.EntityNotFoundException;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.catalogo.service.ActorCatalogo;
import com.panclick.configuracion.service.ReglasConfiguracion;
import com.panclick.usuarios.model.Usuario;

import com.panclick.ventas.dto.DatosHistorialVenta;
import com.panclick.ventas.model.HistorialEstadoVenta;
import com.panclick.ventas.model.Venta;
import com.panclick.ventas.repository.HistorialEstadoVentaRepository;
import com.panclick.ventas.repository.VentaRepository;

// Gestiona la consulta de la trazabilidad comercial
// de las ventas registradas en Panclick.
//
// Recupera los cambios históricos sin modificar
// los estados ni recalcular valores comerciales.
@Service
@PreAuthorize("hasAnyRole('ADMINISTRADOR','VENDEDOR')")
@Transactional(
    readOnly = true,
    isolation = Isolation.REPEATABLE_READ
)
public class ConsultaHistorialVentaService {

    // DEPENDENCIAS

    private final ActorCatalogo actores;

    private final VentaRepository ventas;

    private final HistorialEstadoVentaRepository
        historiales;

    // CONSTRUCTOR

    // Inyecta los componentes utilizados para consultar
    // las ventas y sus registros históricos.
    public ConsultaHistorialVentaService(
            ActorCatalogo actores,
            VentaRepository ventas,
            HistorialEstadoVentaRepository historiales) {

        this.actores = actores;
        this.ventas = ventas;
        this.historiales = historiales;
    }

    // CONSULTA DEL HISTORIAL

    // Recupera los cambios de estado de una venta
    // después de verificar los permisos del usuario.
    public DatosHistorialVenta.Consulta consultar(
            Long idVenta) {

        Usuario responsable =
            actores.participantePedidos(false);

        Long identificador =
            ReglasConfiguracion.identificador(
                idVenta,
                "Venta"
            );

        Venta venta =
            ventas.findById(identificador)
                .orElseThrow(() ->
                    new EntityNotFoundException(
                        "Venta no encontrada"
                    )
                );

        verificarAcceso(
            responsable,
            venta
        );

        // Recupera los registros en orden cronológico.
        // El identificador permite desempatar cambios
        // registrados durante el mismo segundo.
        List<DatosHistorialVenta.Cambio> cambios =
            historiales
                .findByVenta_IdVentaOrderByFechaCambioAscIdHistorialEstadoVentaAsc(
                    venta.getIdVenta()
                )
                .stream()
                .map(historial ->
                    convertir(
                        historial,
                        responsable
                    )
                )
                .toList();

        return new DatosHistorialVenta.Consulta(
            venta.getIdVenta(),

            venta.getPedido() == null
                ? null
                : venta.getPedido().getIdPedido(),

            venta.getTipoVenta(),

            venta.getEstadoActual(),

            venta.getVentaAnterior() == null
                ? null
                : venta.getVentaAnterior().getIdVenta(),

            venta.getFechaVenta(),

            venta.getFechaAnulacion(),

            cambios
        );
    }

    // CONVERSIÓN DEL HISTORIAL

    // Conserva los datos registrados durante el cambio,
    // incluyendo el rol histórico del responsable.
    private DatosHistorialVenta.Cambio convertir(
            HistorialEstadoVenta historial,
            Usuario actor) {

        boolean administrador =
            "ADMINISTRADOR".equals(
                actor.getRol().getNombre()
            );

        // Las observaciones internas y los motivos
        // administrativos se reservan al administrador.
        String observaciones =
            administrador
                ? historial.getObservacionesInternas()
                : null;

        String motivo =
            administrador
                ? historial.getMotivo()
                : null;

        return new DatosHistorialVenta.Cambio(
            historial.getIdHistorialEstadoVenta(),

            historial.getEstadoAnterior(),

            historial.getEstadoNuevo(),

            historial.getTipoCambio(),

            administrador
                ? historial.getUsuarioResponsable()
                    .getIdUsuario()
                : null,

            historial.getRolResponsable(),

            historial.getVentaAnterior() == null
                ? null
                : historial.getVentaAnterior()
                    .getIdVenta(),

            motivo,

            observaciones,

            historial.getFechaCambio()
        );
    }

    // CONTROL DE ACCESO

    // El administrador consulta cualquier historial.
    // El vendedor consulta las ventas registradas
    // bajo su responsabilidad comercial.
    private void verificarAcceso(
            Usuario responsable,
            Venta venta) {

        String rol =
            responsable.getRol().getNombre();

        if ("ADMINISTRADOR".equals(rol)) {

            return;
        }

        if ("VENDEDOR".equals(rol)
                && venta.getUsuarioResponsable() != null
                && Objects.equals(
                    venta.getUsuarioResponsable()
                        .getIdUsuario(),
                    responsable.getIdUsuario())) {

            return;
        }

        // Evita revelar la existencia de operaciones
        // comerciales que pertenecen a otros usuarios.
        throw new EntityNotFoundException(
            "Venta no encontrada"
        );
    }
}