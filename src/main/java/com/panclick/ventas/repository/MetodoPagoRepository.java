package com.panclick.ventas.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import com.panclick.ventas.model.MetodoPago;
import com.panclick.ventas.model.TipoMetodoPago;

// Gestiona el acceso a los datos de los métodos de pago.
public interface MetodoPagoRepository
        extends JpaRepository<MetodoPago, Long> {

    // Consulta todos los métodos de pago activos.
    List<MetodoPago> findByEstaActivoTrue();

    // Busca un método de pago por su nombre.
    Optional<MetodoPago> findByNombre(String nombre);

    // Verifica si ya existe un método con el nombre indicado.
    boolean existsByNombre(String nombre);

    // Consulta métodos activos según su tipo: efectivo o electrónico.
    List<MetodoPago> findByTipoMetodoAndEstaActivoTrue(
            TipoMetodoPago tipoMetodo);

    // Consulta métodos activos disponibles para ventas presenciales.
    List<MetodoPago> findByEstaActivoTrueAndDisponiblePresencialTrue();

    // Consulta métodos activos disponibles para recogida.
    List<MetodoPago> findByEstaActivoTrueAndDisponibleRecogidaTrue();

    // Consulta métodos activos disponibles para domicilio.
    List<MetodoPago> findByEstaActivoTrueAndDisponibleDomicilioTrue();
}