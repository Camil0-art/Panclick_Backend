package com.panclick.configuracion.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.panclick.configuracion.dto.DatosEntrega;
import com.panclick.configuracion.dto.DatosAdministracionEntrega.*;

import com.panclick.configuracion.service.AdministracionEntregaService;
import com.panclick.configuracion.service.AdministracionTributariaService;

import com.panclick.pedidos.model.ModalidadEntrega;

// Expone las operaciones administrativas de configuración
// de atención, entregas y condiciones tributarias.
@RestController
@RequestMapping("/api/admin/configuracion")
@PreAuthorize("hasRole('ADMINISTRADOR')")
public class AdministracionConfiguracionController {

    // DEPENDENCIAS

    private final AdministracionEntregaService entregas;
    private final AdministracionTributariaService tributarias;

    // CONSTRUCTOR

    // Inyecta los servicios responsables de administrar
    // las configuraciones de entrega y tributación.
    public AdministracionConfiguracionController(
            AdministracionEntregaService entregas,
            AdministracionTributariaService tributarias) {

        this.entregas = entregas;
        this.tributarias = tributarias;
    }

    // HORARIOS

    // Consulta los horarios semanales de atención.
    @GetMapping("/horarios")
    public List<DatosEntrega.Horario> consultarHorarios() {

        return entregas.consultarHorarios();
    }

    // Actualiza un horario semanal existente.
    @PutMapping("/horarios/{id}")
    public DatosEntrega.Horario actualizarHorario(
            @PathVariable Long id,
            @RequestBody HorarioEntrada datos) {

        return entregas.actualizarHorario(id, datos);
    }

    // MODALIDADES

    // Consulta las modalidades activas e inactivas.
    @GetMapping("/modalidades")
    public List<ModalidadSalida> consultarModalidades() {

        return entregas.consultarModalidades();
    }

    // Actualiza los parámetros de una modalidad de entrega.
    @PutMapping("/modalidades/{modalidad}")
    public ModalidadSalida actualizarModalidad(
            @PathVariable ModalidadEntrega modalidad,
            @RequestBody ModalidadEntrada datos) {

        return entregas.actualizarModalidad(
            modalidad, datos
        );
    }

    // FRANJAS

    // Consulta todas las franjas semanales.
    @GetMapping("/franjas")
    public List<FranjaSalida> consultarFranjas() {

        return entregas.consultarFranjas();
    }

    // Registra una nueva franja de entrega.
    @PostMapping("/franjas")
    @ResponseStatus(HttpStatus.CREATED)
    public FranjaSalida crearFranja(
            @RequestBody FranjaEntrada datos) {

        return entregas.crearFranja(datos);
    }

    // Actualiza una franja de entrega existente.
    @PutMapping("/franjas/{id}")
    public FranjaSalida actualizarFranja(
            @PathVariable Long id,
            @RequestBody FranjaEntrada datos) {

        return entregas.actualizarFranja(id, datos);
    }

    // CIERRES ESPECIALES

    // Consulta los cierres especiales registrados.
    @GetMapping("/cierres")
    public List<CierreSalida> consultarCierres() {

        return entregas.consultarCierres();
    }

    // Registra un cierre especial de atención o entrega.
    @PostMapping("/cierres")
    @ResponseStatus(HttpStatus.CREATED)
    public CierreSalida crearCierre(
            @RequestBody CierreEntrada datos) {

        return entregas.crearCierre(datos);
    }

    // Actualiza un cierre especial existente.
    @PutMapping("/cierres/{id}")
    public CierreSalida actualizarCierre(
            @PathVariable Long id,
            @RequestBody CierreEntrada datos) {

        return entregas.actualizarCierre(id, datos);
    }

    // CONFIGURACIONES TRIBUTARIAS

    // Consulta todas las versiones tributarias registradas.
    @GetMapping("/tributarias")
    public List<TributariaSalida> consultarTributarias() {

        return tributarias.consultarTodas();
    }

    // Consulta una configuración tributaria específica.
    @GetMapping("/tributarias/{id}")
    public TributariaSalida consultarTributaria(
            @PathVariable Long id) {

        return tributarias.consultarPorId(id);
    }

    // Registra una nueva versión tributaria.
    @PostMapping("/tributarias")
    @ResponseStatus(HttpStatus.CREATED)
    public TributariaSalida crearTributaria(
            @RequestBody TributariaEntrada datos) {

        return tributarias.crear(datos);
    }

    // Activa o desactiva una configuración tributaria
    // conservando sus condiciones originales.
    @PatchMapping("/tributarias/{id}/activacion")
    public TributariaSalida cambiarActivacionTributaria(
            @PathVariable Long id,
            @RequestBody ActivacionTributaria datos) {

        return tributarias.cambiarActivacion(id, datos);
    }
}