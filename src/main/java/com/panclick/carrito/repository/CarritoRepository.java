package com.panclick.carrito.repository;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.panclick.carrito.model.Carrito;
import com.panclick.carrito.model.EstadoCarrito;

// Operaciones de acceso a datos de carritos
public interface CarritoRepository
        extends JpaRepository<Carrito, Long> {

    // Buscar el carrito activo de un usuario
    Optional<Carrito> findByUsuarioConCarritoActivo(
            Long idUsuario);

    // Consultar carritos por usuario y estado
    List<Carrito> findByUsuario_IdUsuarioAndEstadoActual(
            Long idUsuario, EstadoCarrito estadoActual);

    // Consultar historial de carritos
    List<Carrito> findByUsuario_IdUsuarioOrderByFechaDeCreacionDesc(
            Long idUsuario);

    // Buscar un carrito de su propietario
    Optional<Carrito> findByIdCarritoAndUsuario_IdUsuario(
            Long idCarrito, Long idUsuario);

    // Verificar si existe un carrito activo
    boolean existsByUsuarioConCarritoActivo(Long idUsuario);

    // Bloquear el carrito durante una operación
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT c FROM Carrito c
        WHERE c.idCarrito = :idCarrito
        """)
    Optional<Carrito> buscarPorIdConBloqueo(
            @Param("idCarrito") Long idCarrito);
}