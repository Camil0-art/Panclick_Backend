package com.panclick.usuarios.dto;

import java.time.LocalDateTime;
import jakarta.validation.constraints.AssertTrue;
import com.panclick.usuarios.model.TipoCambioPolitica;

// PP-12 exige la aprobación previa del propietario. Las fechas usan la hora de Bogotá.
public record PublicarPoliticaDTO(@AssertTrue boolean aprobadaPorPropietario,
        LocalDateTime fechaInicioVigencia, LocalDateTime fechaFinVigencia, TipoCambioPolitica tipoCambio) {

    // La publicación independiente establece su propia base aunque omita la clasificación.
    public PublicarPoliticaDTO(boolean aprobadaPorPropietario, LocalDateTime inicio, LocalDateTime fin) {
        this(aprobadaPorPropietario, inicio, fin, null);
    }
}
