package com.panclick.configuracion.controller;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.panclick.configuracion.dto.DatosEntrega;
import com.panclick.configuracion.service.EntregaService;
import com.panclick.pedidos.model.ModalidadEntrega;

// Expone las consultas necesarias para seleccionar
// una modalidad, horario y franja de entrega.
@RestController
@RequestMapping("/api/entregas")
public class EntregaController {

    // DEPENDENCIAS

    private final EntregaService entregas;

    // CONSTRUCTOR

    // Inyecta el servicio responsable de las consultas de entrega.
    public EntregaController(EntregaService entregas) {

        this.entregas = entregas;
    }

    // Consulta las modalidades habilitadas.
    @GetMapping("/modalidades")
    public List<DatosEntrega.Modalidad> modalidades() {

        return entregas.modalidades();
    }

    // Consulta los horarios semanales de atención.
    @GetMapping("/horarios")
    public List<DatosEntrega.Horario> horarios() {

        return entregas.horarios();
    }

    // Consulta las franjas con cupos disponibles
    // para una fecha y modalidad determinadas.
    @GetMapping("/franjas")
    public List<DatosEntrega.Franja> disponibilidad(
            @RequestParam ModalidadEntrega modalidad,
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate fecha) {

        return entregas.disponibilidad(
            modalidad,
            fecha
        );
    }
}