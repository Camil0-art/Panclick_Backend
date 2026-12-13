package com.panclick.configuracion.service;

import java.util.List;
import java.util.Comparator;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

import com.panclick.configuracion.model.ConfiguracionEntrega;
import com.panclick.configuracion.repository.ConfiguracionEntregaRepository;
import com.panclick.pedidos.model.ModalidadEntrega;

// Coordina los bloqueos utilizados por la confirmación
// de pedidos y la administración de las entregas.
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class BloqueoEntregaService {

    // DEPENDENCIAS

    private final EntityManager entidades;
    private final ConfiguracionEntregaRepository configuraciones;

    // CONSTRUCTOR

    // Inyecta el administrador de entidades y el repositorio
    // utilizados para adquirir bloqueos transaccionales.
    public BloqueoEntregaService(
            EntityManager entidades,
            ConfiguracionEntregaRepository configuraciones) {

        this.entidades = entidades;
        this.configuraciones = configuraciones;
    }

    // Bloquea todas las modalidades en orden ascendente de ID.
    // Debe utilizarse antes de modificar horarios o cierres especiales.
    public List<ConfiguracionEntrega> bloquearTodas() {

        var identificadores = configuraciones.findAll()
            .stream()
            .map(ConfiguracionEntrega::getIdConfiguracionEntrega)
            .sorted(Comparator.naturalOrder())
            .toList();

        if (identificadores.size() != ModalidadEntrega.values().length) {
            throw new IllegalStateException(
                "Las modalidades de entrega están incompletas"
            );
        }

        return identificadores.stream()
            .map(this::bloquear)
            .toList();
    }

    // Bloquea la configuración correspondiente a una modalidad.
    public ConfiguracionEntrega bloquearModalidad(
            ModalidadEntrega modalidad) {

        if (modalidad == null) {
            throw new IllegalArgumentException(
                "La modalidad es obligatoria"
            );
        }

        ConfiguracionEntrega configuracion =
            configuraciones.findByModalidadEntrega(modalidad)
                .orElseThrow(() -> new IllegalStateException(
                    "No existe la modalidad de entrega"
                ));

        return bloquear(
            configuracion.getIdConfiguracionEntrega()
        );
    }

    // Adquiere el bloqueo exclusivo y actualiza la entidad
    // para utilizar los valores vigentes de MySQL.
    private ConfiguracionEntrega bloquear(Long id) {

        ConfiguracionEntrega configuracion = entidades.find(
            ConfiguracionEntrega.class,
            id,
            LockModeType.PESSIMISTIC_WRITE
        );

        if (configuracion == null) {
            throw new IllegalStateException(
                "La configuración de entrega no existe"
            );
        }

        entidades.refresh(
            configuracion,
            LockModeType.PESSIMISTIC_WRITE
        );

        return configuracion;
    }
}