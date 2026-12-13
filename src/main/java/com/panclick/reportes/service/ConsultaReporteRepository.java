package com.panclick.reportes.repository;

import java.time.LocalDateTime;
import java.util.List;

import jakarta.persistence.EntityManager;

import org.springframework.stereotype.Repository;

import com.panclick.ventas.model.Venta;
import com.panclick.ventas.model.Pago;
import com.panclick.ventas.model.Devolucion;
import com.panclick.ventas.model.EstadoVenta;
import com.panclick.ventas.model.EstadoRegistroPago;
import com.panclick.ventas.model.EstadoDevolucion;

// Centraliza las consultas comerciales utilizadas
// para generar los reportes administrativos.
@Repository
public class ConsultaReporteRepository {

    // DEPENDENCIAS

    private final EntityManager entidades;

    // Constructor para acceder a las entidades
    // persistentes mediante JPA.
    public ConsultaReporteRepository(
            EntityManager entidades) {

        this.entidades = entidades;
    }

    // VENTAS VALIDAS

    // Consulta las ventas que permanecen registradas
    // dentro del intervalo solicitado.
    //
    // Las ventas anuladas quedan excluidas para evitar
    // contabilizar operaciones sustituidas o invalidadas.
    public List<Venta> consultarVentasValidas(
            LocalDateTime inicio,
            LocalDateTime fin) {

        return entidades.createQuery("""
                SELECT v
                FROM Venta v
                LEFT JOIN FETCH v.pedido
                WHERE v.estadoActual = :estado
                  AND v.fechaVenta >= :inicio
                  AND v.fechaVenta < :fin
                ORDER BY v.fechaVenta ASC,
                         v.idVenta ASC
                """, Venta.class)

                .setParameter(
                        "estado",
                        EstadoVenta.REGISTRADA
                )
                .setParameter("inicio", inicio)
                .setParameter("fin", fin)
                .getResultList();
    }

    // PAGOS CONFIRMADOS

    // Consulta los pagos confirmados según su fecha
    // efectiva de confirmación.
    //
    // No depende de la fecha de creación del pedido
    // ni de la fecha de registro de la venta.
    public List<Pago> consultarPagosConfirmados(
            LocalDateTime inicio,
            LocalDateTime fin) {

        return entidades.createQuery("""
                SELECT p
                FROM Pago p
                LEFT JOIN FETCH p.pedido
                LEFT JOIN FETCH p.venta
                WHERE p.estadoActual = :estado
                  AND p.fechaConfirmacion >= :inicio
                  AND p.fechaConfirmacion < :fin
                ORDER BY p.fechaConfirmacion ASC,
                         p.idPago ASC
                """, Pago.class)

                .setParameter(
                        "estado",
                        EstadoRegistroPago.CONFIRMADO
                )
                .setParameter("inicio", inicio)
                .setParameter("fin", fin)
                .getResultList();
    }

    // DEVOLUCIONES REALIZADAS

    // Consulta únicamente el dinero efectivamente
    // devuelto durante el intervalo solicitado.
    //
    // Las obligaciones pendientes y las devoluciones
    // anuladas no se consideran egresos efectivos.
    public List<Devolucion> consultarDevolucionesRealizadas(
            LocalDateTime inicio,
            LocalDateTime fin) {

        return entidades.createQuery("""
                SELECT d
                FROM Devolucion d
                LEFT JOIN FETCH d.pedido
                LEFT JOIN FETCH d.venta
                JOIN FETCH d.pagoOriginal
                WHERE d.estadoActual = :estado
                  AND d.fechaRealizacion >= :inicio
                  AND d.fechaRealizacion < :fin
                ORDER BY d.fechaRealizacion ASC,
                         d.idDevolucion ASC
                """, Devolucion.class)

                .setParameter(
                        "estado",
                        EstadoDevolucion.REALIZADA
                )
                .setParameter("inicio", inicio)
                .setParameter("fin", fin)
                .getResultList();
    }

    // VENTAS ANULADAS

    // Consulta las anulaciones según la fecha
    // en la que se realizó la operación.
    //
    // Una venta puede haber sido registrada
    // en un periodo anterior al de su anulación.
    public List<Venta> consultarVentasAnuladas(
            LocalDateTime inicio,
            LocalDateTime fin) {

        return entidades.createQuery("""
                SELECT v
                FROM Venta v
                LEFT JOIN FETCH v.pedido
                WHERE v.estadoActual = :estado
                  AND v.fechaAnulacion >= :inicio
                  AND v.fechaAnulacion < :fin
                ORDER BY v.fechaAnulacion ASC,
                         v.idVenta ASC
                """, Venta.class)

                .setParameter(
                        "estado",
                        EstadoVenta.ANULADA
                )
                .setParameter("inicio", inicio)
                .setParameter("fin", fin)
                .getResultList();
    }

    // VENTAS SUSTITUTAS

    // Recupera las ventas que sustituyeron una
    // operación comercial anterior.
    //
    // Permite conservar la trazabilidad entre
    // la venta original y la nueva venta.
    public List<Venta> consultarVentasSustitutas(
            LocalDateTime inicio,
            LocalDateTime fin) {

        return entidades.createQuery("""
                SELECT v
                FROM Venta v
                JOIN FETCH v.ventaAnterior
                LEFT JOIN FETCH v.pedido
                WHERE v.fechaVenta >= :inicio
                  AND v.fechaVenta < :fin
                ORDER BY v.fechaVenta ASC,
                         v.idVenta ASC
                """, Venta.class)

                .setParameter("inicio", inicio)
                .setParameter("fin", fin)
                .getResultList();
    }
}