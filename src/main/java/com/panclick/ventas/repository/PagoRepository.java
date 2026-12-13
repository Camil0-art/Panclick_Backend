package com.panclick.ventas.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import com.panclick.ventas.model.Pago;
import com.panclick.ventas.model.EstadoRegistroPago;

// Operaciones de acceso a datos de pagos
public interface PagoRepository extends JpaRepository<Pago, Long> {

    // Consultar pagos de una venta
    List<Pago> findByVenta_IdVenta(Long idVenta);

    // Consultar pagos de un pedido
    List<Pago> findByPedido_IdPedido(Long idPedido);

    // Consultar pagos por estado
    List<Pago> findByEstadoActual(EstadoRegistroPago estadoActual);

    // Consultar pagos de un pedido por estado
    List<Pago> findByPedido_IdPedidoAndEstadoActual(
            Long idPedido, EstadoRegistroPago estadoActual);

    // Consultar pagos de una venta por estado
    List<Pago> findByVenta_IdVentaAndEstadoActual(
            Long idVenta, EstadoRegistroPago estadoActual);

    // Verificar referencias confirmadas
    boolean existsByMetodoPago_IdMetodoPagoAndReferenciaConfirmada(
            Long idMetodoPago, String referenciaConfirmada);

    // Consultar el pago que sustituye a otro
    Optional<Pago> findByPagoAnterior_IdPago(Long idPago);
}