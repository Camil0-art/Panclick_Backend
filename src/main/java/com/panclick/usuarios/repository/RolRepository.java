package com.panclick.usuarios.repository;

import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;
import com.panclick.usuarios.model.Rol;

// Operaciones de acceso a datos de roles
public interface RolRepository extends JpaRepository<Rol, Long> {

    // Buscar un rol por su nombre
    Optional<Rol> findByNombre(String nombre);

    // Una fila estable serializa la publicación aunque aún no haya políticas publicadas.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Rol r where r.nombre = 'ADMINISTRADOR'")
    Optional<Rol> bloquearPublicaciones();

    // Comprobar si existe un rol
    boolean existsByNombre(String nombre);
}
