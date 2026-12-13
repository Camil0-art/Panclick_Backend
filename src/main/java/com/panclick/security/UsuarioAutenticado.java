package com.panclick.security;

import java.io.Serializable;
import java.security.Principal;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

// Representa al usuario que ha iniciado sesión en Panclick.
// Principal permite que Spring Security reconozca su identidad.
// Serializable permite serializar sus datos para gestionar sesiones.
public final class UsuarioAutenticado
        implements Principal, Serializable {

    // Identificador de versión para la serialización.
    private static final long serialVersionUID = 1L;

    // Define los únicos roles permitidos en Panclick.
    // Set.of crea un conjunto que no permite modificaciones.
    private static final Set<String> ROLES_PERMITIDOS = Set.of(
        "ADMINISTRADOR",
        "VENDEDOR",
        "CLIENTE"
    );

    // Datos necesarios para identificar al usuario autenticado.
    // Final impide modificar estos atributos después de crearlos.
    private final Long idUsuario;
    private final String correo;
    private final String rol;

    // Constructor que recibe los datos del usuario autenticado.
    public UsuarioAutenticado(
            Long idUsuario,
            String correo,
            String rol) {

        // Evita crear usuarios con identificador o correo nulo.
        this.idUsuario = Objects.requireNonNull(idUsuario);
        this.correo = Objects.requireNonNull(correo);

        // Rechaza la creación del usuario si su rol no es válido.
        if (!esRolPermitido(rol)) {
            throw new IllegalArgumentException(
                "Rol no permitido"
            );
        }

        // Almacena el rol después de verificarlo.
        this.rol = rol;
    }

    // Comprueba que el rol no sea nulo y esté permitido.
    // Retorna true si existe dentro del conjunto de roles.
    public static boolean esRolPermitido(String rol) {

        return rol != null && ROLES_PERMITIDOS.contains(rol);
    }

    // Obtiene el identificador del usuario.
    public Long getIdUsuario() {
        return idUsuario;
    }

    // Obtiene el correo electrónico del usuario.
    public String getCorreo() {
        return correo;
    }

    // Obtiene el rol asignado al usuario.
    public String getRol() {
        return rol;
    }

    // Spring Security utiliza el correo como nombre
    // de identificación del usuario autenticado.
    @Override
    public String getName() {
        return correo;
    }

    // Convierte el rol en una autoridad de Spring Security.
    // Ejemplo: ADMINISTRADOR se convierte en ROLE_ADMINISTRADOR.
    public List<GrantedAuthority> getAuthorities() {

        return List.of(
            new SimpleGrantedAuthority("ROLE_" + rol)
        );
    }

    // Compara dos usuarios autenticados mediante su ID.
    // Permite reconocer al mismo usuario aunque sean objetos distintos.
    @Override
    public boolean equals(Object objeto) {

        // Comprueba si ambos objetos son la misma instancia.
        if (this == objeto) {
            return true;
        }

        // Verifica que el objeto pertenezca a la misma clase.
        if (!(objeto instanceof UsuarioAutenticado usuario)) {
            return false;
        }

        // Compara los identificadores de ambos usuarios.
        return idUsuario.equals(usuario.idUsuario);
    }

    // Genera un código basado en el identificador del usuario.
    // Mantiene la coherencia con el método equals.
    @Override
    public int hashCode() {
        return idUsuario.hashCode();
    }
}