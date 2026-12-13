package com.panclick.usuarios.dto;

import java.time.LocalDateTime;
import com.panclick.usuarios.model.MedioAutorizacion;

// Proyección del historial. Expone la evidencia y evita serializar los usuarios relacionados.
public record HistorialAutorizacionDTO(Long idAutorizacion, Long idPolitica, String version,
        LocalDateTime fechaAutorizacion, MedioAutorizacion medioAutorizacion, String textoAutorizacion,
        LocalDateTime fechaRevocacion, String motivoRevocacion, Long idResponsableRevocacion) {}
