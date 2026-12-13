package com.panclick.usuarios.dto;

// Permite seleccionar un rol oficial sin serializar la entidad de persistencia.
public record RolRespuestaDTO(Long idRol, String nombre) {}
