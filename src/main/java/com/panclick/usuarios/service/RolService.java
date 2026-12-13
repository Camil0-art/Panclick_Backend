// Paquete de los servicios del módulo de usuarios.
package com.panclick.usuarios.service;

// Permite manejar listas de objetos.
import java.util.List;

// Anotaciones para gestionar permisos, servicios y transacciones.
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Importa la clase que define los roles permitidos.
import com.panclick.security.UsuarioAutenticado;

// Importa la entidad Rol y su repositorio.
import com.panclick.usuarios.model.Rol;
import com.panclick.usuarios.repository.RolRepository;

// Servicio encargado de consultar los roles de Panclick.
// Las transacciones son de solo lectura por defecto.
@Service
@Transactional(readOnly = true)
public class RolService {

    // Repositorio encargado de consultar los roles en MySQL.
    private final RolRepository rolRepository;

    // Constructor que recibe e inyecta el repositorio.
    public RolService(RolRepository rolRepository) {
        this.rolRepository = rolRepository;
    }

    // Busca un rol mediante su identificador.
    // Es un método interno utilizado por otros servicios.
    public Rol buscarPorId(Long idRol) {

        // Consulta el rol y genera una excepción si no existe.
        Rol rol = rolRepository.findById(idRol)
                .orElseThrow(() ->
                    new IllegalArgumentException(
                        "El rol no existe"
                    )
                );

        // Comprueba que sea un rol oficial de Panclick.
        validarRolPermitido(rol.getNombre());

        return rol;
    }

    // Busca un rol mediante su nombre.
    // Se mantiene disponible para el registro público de clientes.
    public Rol buscarPorNombre(String nombre) {

        // Rechaza nombres que no correspondan a roles oficiales.
        validarRolPermitido(nombre);

        return rolRepository.findByNombre(nombre)
                .orElseThrow(() ->
                    new IllegalArgumentException(
                        "El rol no existe"
                    )
                );
    }

    // Devuelve los roles oficiales registrados en MySQL.
    // Solamente un administrador puede consultar este listado.
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public List<Rol> listarRoles() {

        // Filtra cualquier rol que no esté permitido en Panclick.
        return rolRepository.findAll()
                .stream()
                .filter(rol ->
                    UsuarioAutenticado.esRolPermitido(
                        rol.getNombre()
                    )
                )
                .toList();
    }

    // Comprueba que el nombre corresponda a un rol oficial.
    private void validarRolPermitido(String nombre) {

        // Los roles permitidos se encuentran centralizados
        // en la clase UsuarioAutenticado.
        if (!UsuarioAutenticado.esRolPermitido(nombre)) {

            throw new IllegalArgumentException(
                "El rol solicitado no está permitido"
            );
        }
    }
}