package com.panclick.ventas.service;

import java.util.Comparator;
import java.util.List;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.LockModeType;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.catalogo.service.ActorCatalogo;
import com.panclick.configuracion.service.ReglasConfiguracion;

import com.panclick.usuarios.model.Usuario;

import com.panclick.ventas.dto.DatosMetodoPago;
import com.panclick.ventas.model.MetodoPago;
import com.panclick.ventas.model.TipoMetodoPago;
import com.panclick.ventas.repository.MetodoPagoRepository;

// Gestiona la configuración administrativa
// de los métodos de pago de Panclick.
@Service
@PreAuthorize("hasRole('ADMINISTRADOR')")
@Transactional(
    readOnly = true,
    isolation = Isolation.READ_COMMITTED
)
public class AdministracionMetodoPagoService {

    // DEPENDENCIAS

    private final ActorCatalogo actores;
    private final MetodoPagoRepository metodos;
    private final EntityManager entidades;

    // CONSTRUCTOR

    // Inyecta los componentes necesarios para administrar
    // los métodos de pago y controlar sus modificaciones.
    public AdministracionMetodoPagoService(
            ActorCatalogo actores,
            MetodoPagoRepository metodos,
            EntityManager entidades) {

        this.actores = actores;
        this.metodos = metodos;
        this.entidades = entidades;
    }

    // CONSULTA ADMINISTRATIVA

    // Devuelve todos los métodos de pago,
    // incluyendo los métodos desactivados.
    public List<DatosMetodoPago.Administrativo> listar() {

        actores.administrador(false);

        return metodos.findAll()
            .stream()
            .sorted(
                Comparator.comparing(
                    MetodoPago::getIdMetodoPago
                )
            )
            .map(this::convertir)
            .toList();
    }

    // CONSULTA INDIVIDUAL

    // Recupera la configuración de un método específico.
    public DatosMetodoPago.Administrativo consultar(
            Long idMetodoPago) {

        actores.administrador(false);

        Long id = ReglasConfiguracion.identificador(
            idMetodoPago,
            "Método de pago"
        );

        MetodoPago metodo = metodos.findById(id)
            .orElseThrow(() ->
                new EntityNotFoundException(
                    "Método de pago no encontrado"
                )
            );

        return convertir(metodo);
    }

    // REGISTRO DE MÉTODOS

    // Registra un nuevo método de pago.
    // No crea pagos ni movimientos financieros.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DatosMetodoPago.Administrativo registrar(
            DatosMetodoPago.Configuracion datos) {

        Usuario responsable =
            actores.administrador(true);

        MetodoPago metodo = new MetodoPago();

        aplicarConfiguracion(
            metodo,
            datos,
            responsable
        );

        metodo = metodos.saveAndFlush(metodo);

        entidades.refresh(metodo);

        return convertir(metodo);
    }

    // ACTUALIZACIÓN DE MÉTODOS

    // Modifica la configuración actual sin alterar
    // los registros financieros históricos.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DatosMetodoPago.Administrativo actualizar(
            Long idMetodoPago,
            DatosMetodoPago.Configuracion datos) {

        Usuario responsable =
            actores.administrador(true);

        MetodoPago metodo =
            bloquearMetodo(idMetodoPago);

        // El tipo del método se conserva para evitar
        // reinterpretar operaciones financieras anteriores.
        if (datos == null
                || datos.tipoMetodo() != metodo.getTipoMetodo()) {

            throw new IllegalArgumentException(
                "No se permite cambiar el tipo del método de pago"
            );
        }

        aplicarConfiguracion(
            metodo,
            datos,
            responsable
        );

        metodos.saveAndFlush(metodo);

        entidades.refresh(metodo);

        return convertir(metodo);
    }

    // ACTIVACIÓN Y DESACTIVACIÓN

    // Cambia la disponibilidad general del método.
    // No elimina pagos, devoluciones ni pedidos asociados.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DatosMetodoPago.Administrativo cambiarEstado(
            Long idMetodoPago,
            DatosMetodoPago.Activacion datos) {

        Usuario responsable =
            actores.administrador(true);

        if (datos == null) {

            throw new IllegalArgumentException(
                "El estado del método es obligatorio"
            );
        }

        MetodoPago metodo =
            bloquearMetodo(idMetodoPago);

        boolean activo = ReglasConfiguracion.indicador(
            datos.estaActivo(),
            "Estado del método"
        );

        validarDisponibilidad(
            activo,
            metodo.getDisponiblePresencial(),
            metodo.getDisponibleRecogida(),
            metodo.getDisponibleDomicilio()
        );

        metodo.setEstaActivo(activo);

        metodo.setUsuarioResponsable(responsable);

        metodos.saveAndFlush(metodo);

        entidades.refresh(metodo);

        return convertir(metodo);
    }

    // VALIDACIÓN DE CONFIGURACIÓN

    // Comprueba y normaliza los datos proporcionados
    // antes de almacenarlos en la base de datos.
    private void aplicarConfiguracion(
            MetodoPago metodo,
            DatosMetodoPago.Configuracion datos,
            Usuario responsable) {

        if (datos == null || datos.tipoMetodo() == null) {

            throw new IllegalArgumentException(
                "La configuración del método es obligatoria"
            );
        }

        String nombre = ReglasConfiguracion.texto(
            datos.nombre(),
            2,
            80,
            "Nombre del método"
        );

        String descripcion =
            ReglasConfiguracion.textoOpcional(
                datos.descripcion(),
                500,
                "Descripción"
            );

        String titular =
            ReglasConfiguracion.textoOpcional(
                datos.nombreTitular(),
                150,
                "Nombre del titular"
            );

        String identificador =
            ReglasConfiguracion.textoOpcional(
                datos.identificadorReceptor(),
                150,
                "Identificador del receptor"
            );

        String instrucciones =
            ReglasConfiguracion.textoOpcional(
                datos.instruccionesPago(),
                1000,
                "Instrucciones de pago"
            );

        boolean presencial =
            ReglasConfiguracion.indicador(
                datos.disponiblePresencial(),
                "Disponibilidad presencial"
            );

        boolean recogida =
            ReglasConfiguracion.indicador(
                datos.disponibleRecogida(),
                "Disponibilidad para recogida"
            );

        boolean domicilio =
            ReglasConfiguracion.indicador(
                datos.disponibleDomicilio(),
                "Disponibilidad para domicilio"
            );

        boolean activo =
            ReglasConfiguracion.indicador(
                datos.estaActivo(),
                "Estado del método"
            );

        validarDisponibilidad(
            activo,
            presencial,
            recogida,
            domicilio
        );

        // Los métodos en efectivo no requieren
        // identificadores de cuentas electrónicas.
        if (datos.tipoMetodo() == TipoMetodoPago.EFECTIVO
                && (titular != null || identificador != null)) {

            throw new IllegalArgumentException(
                "El efectivo no requiere datos "
                + "de un receptor electrónico"
            );
        }

        // Verifica la unicidad del nombre.
        // MySQL también protege esta condición.
        metodos.findByNombre(nombre)
            .ifPresent(existente -> {

                if (!existente.getIdMetodoPago()
                        .equals(metodo.getIdMetodoPago())) {

                    throw new IllegalStateException(
                        "Ya existe un método con ese nombre"
                    );
                }
            });

        metodo.setNombre(nombre);
        metodo.setDescripcion(descripcion);
        metodo.setTipoMetodo(datos.tipoMetodo());

        metodo.setNombreTitular(titular);
        metodo.setIdentificadorReceptor(identificador);
        metodo.setInstruccionesPago(instrucciones);

        metodo.setDisponiblePresencial(presencial);
        metodo.setDisponibleRecogida(recogida);
        metodo.setDisponibleDomicilio(domicilio);

        metodo.setEstaActivo(activo);
        metodo.setUsuarioResponsable(responsable);
    }

    // VALIDACIÓN DE DISPONIBILIDAD

    // Un método activo debe estar habilitado
    // para al menos una modalidad comercial.
    private void validarDisponibilidad(
            boolean activo,
            boolean presencial,
            boolean recogida,
            boolean domicilio) {

        if (activo
                && !presencial
                && !recogida
                && !domicilio) {

            throw new IllegalArgumentException(
                "Un método activo debe estar disponible "
                + "para al menos una modalidad"
            );
        }
    }

    // BLOQUEO TRANSACCIONAL

    // Impide modificar simultáneamente
    // la configuración del mismo método.
    private MetodoPago bloquearMetodo(Long idMetodoPago) {

        Long id = ReglasConfiguracion.identificador(
            idMetodoPago,
            "Método de pago"
        );

        MetodoPago metodo = entidades.find(
            MetodoPago.class,
            id,
            LockModeType.PESSIMISTIC_WRITE
        );

        if (metodo == null) {

            throw new EntityNotFoundException(
                "Método de pago no encontrado"
            );
        }

        return metodo;
    }

    // CONVERSIÓN A DTO

    // Devuelve la configuración administrativa
    // sin exponer directamente la entidad JPA.
    private DatosMetodoPago.Administrativo convertir(
            MetodoPago metodo) {

        return new DatosMetodoPago.Administrativo(
            metodo.getIdMetodoPago(),
            metodo.getNombre(),
            metodo.getDescripcion(),
            metodo.getTipoMetodo(),
            metodo.getNombreTitular(),
            metodo.getIdentificadorReceptor(),
            metodo.getInstruccionesPago(),
            metodo.getDisponiblePresencial(),
            metodo.getDisponibleRecogida(),
            metodo.getDisponibleDomicilio(),
            metodo.getEstaActivo(),
            metodo.getFechaDeCreacion(),
            metodo.getFechaUltimaActualizacion()
        );
    }
}