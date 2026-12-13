// Paquete de los DTO del módulo de usuarios.
package com.panclick.usuarios.dto;

// Importa el tipo de dato para manejar fechas y horas.
import java.time.LocalDateTime;

// Record que devuelve la información de la política de privacidad.
public record PoliticaPrivacidadDTO(

    // Identificador único y versión de la política.
    Long idPolitica,
    String version,

    // Título y contenido de la política de privacidad.
    String titulo,
    String contenido,

    // Estado de la política: BORRADOR, PUBLICADA o RETIRADA.
    String estadoActual,

    // Fechas de publicación, inicio y fin de vigencia.
    LocalDateTime fechaPublicacion,
    LocalDateTime fechaInicioVigencia,
    LocalDateTime fechaFinVigencia

) {}