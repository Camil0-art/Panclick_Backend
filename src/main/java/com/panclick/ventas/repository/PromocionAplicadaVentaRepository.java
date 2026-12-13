package com.panclick.ventas.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.panclick.ventas.model.PromocionAplicadaVenta;

// Gestiona las promociones históricas aplicadas a las ventas.
public interface PromocionAplicadaVentaRepository
        extends JpaRepository<PromocionAplicadaVenta, Long> {

    // Consulta las promociones de una venta respetando su prioridad.
    List<PromocionAplicadaVenta>
        findByVenta_IdVentaOrderByPrioridadAplicadaAscIdPromocionAplicadaVentaAsc(
            Long idVenta
        );

    // Consulta las aplicaciones de una promoción del catálogo.
    List<PromocionAplicadaVenta> findByPromocion_IdPromocion(
        Long idPromocion
    );

    // Consulta las aplicaciones de venta originadas
    // por una promoción histórica de un pedido.
    List<PromocionAplicadaVenta>
        findByPromocionAplicadaPedido_IdPromocionAplicada(
            Long idPromocionAplicada
        );
}