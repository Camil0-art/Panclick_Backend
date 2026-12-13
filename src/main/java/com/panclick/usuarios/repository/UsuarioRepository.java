// Paquete de los repositorios del módulo de usuarios.
package com.panclick.usuarios.repository;

// Permite manejar listas y resultados que pueden no existir.
import java.util.List;
import java.util.Optional;

// Importa los tipos de bloqueo de JPA.
import jakarta.persistence.LockModeType;

// Herramientas para realizar consultas y gestionar bloqueos.
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

// Importa la entidad Usuario.
import com.panclick.usuarios.model.Usuario;

// Repositorio que hereda las operaciones CRUD de JpaRepository.
public interface UsuarioRepository
        extends JpaRepository<Usuario, Long> {

    // Serializa login, emisión de tokens y cambios de seguridad sobre la misma fila.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM Usuario u WHERE u.correo = :correo")
    Optional<Usuario> buscarPorCorreoConBloqueo(
            @Param("correo") String correo);

    // Consulta ordinaria para operaciones de lectura.
    Optional<Usuario> findByCorreo(String correo);

    // Comprueba si un correo ya está registrado.
    boolean existsByCorreo(String correo);

    // Busca los usuarios que tienen el teléfono indicado.
    List<Usuario> findByTelefono(String telefono);

    // Consulta los usuarios según el estado de su cuenta.
    List<Usuario> findByEstaActivo(Boolean estaActivo);

    // Busca los usuarios según el nombre de su rol.
    List<Usuario> findByRol_Nombre(String nombre);

    // Comprueba si otro usuario tiene registrado el mismo correo.
    boolean existsByCorreoAndIdUsuarioNot(
            String correo, Long idUsuario);

    // Bloquea el registro del usuario durante operaciones críticas.
    // Evita modificaciones simultáneas mientras dura la transacción.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT u FROM Usuario u
        WHERE u.idUsuario = :idUsuario
        """)
    Optional<Usuario> buscarPorIdConBloqueo(
            @Param("idUsuario") Long idUsuario);
}