// Paquete de los DTO del módulo de usuarios.
package com.panclick.usuarios.dto;

// Importa el tipo de dato para manejar fechas y horas.
import java.time.LocalDateTime;

// Record que transporta la información del usuario hacia el frontend.
public record UsuarioRespuestaDTO(

    // Identificador único del usuario.
    Long idUsuario,

    // Datos personales y de contacto.
    String nombre,
    String apellido,
    String correo,
    String telefono,

    // Rol asignado: ADMINISTRADOR, VENDEDOR o CLIENTE.
    String rol,

    // Indican el estado de la cuenta, la verificación del correo
    // y la declaración de mayoría de edad.
    Boolean estaActivo,
    Boolean correoVerificado,
    Boolean declaraMayoriaDeEdad,

    // Fechas de creación y última actualización de la cuenta.
    LocalDateTime fechaDeCreacion,
    LocalDateTime fechaUltimaActualizacion

) {}