package com.panclick.ventas.service;

import java.util.Objects;

import jakarta.persistence.EntityNotFoundException;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.panclick.catalogo.service.ActorCatalogo;

import com.panclick.ventas.dto.DatosComprobante;
import com.panclick.ventas.model.ComprobanteVenta;
import com.panclick.ventas.model.EstadoComprobante;
import com.panclick.ventas.model.EstadoVenta;
import com.panclick.ventas.model.Venta;
import com.panclick.ventas.repository.ComprobanteVentaRepository;

// Gestiona las consultas autorizadas de comprobantes
// según el rol y la propiedad de la venta.
@Service
@PreAuthorize(
    "hasAnyRole('ADMINISTRADOR', 'VENDEDOR', 'CLIENTE')"
)
@Transactional(readOnly = true)
public class ConsultaComprobanteService {

    // CONSTANTES

    private static final int LIMITE_MAXIMO = 100;

    // DEPENDENCIAS

    private final ActorCatalogo actor;

    private final ComprobanteVentaRepository comprobantes;

    // CONSTRUCTOR

    // Inyecta los componentes de autorización
    // y recuperación de comprobantes.
    public ConsultaComprobanteService(

            ActorCatalogo actor,

            ComprobanteVentaRepository comprobantes) {

        this.actor = actor;

        this.comprobantes = comprobantes;
    }

    // IDENTIDAD AUTORIZADA

    // Conserva el identificador y rol utilizados
    // durante la consulta de comprobantes.
    public record Identidad(

        Long idUsuario,

        String rol

    ) {
    }

    // CONSULTA PAGINADA

    // Recupera únicamente los comprobantes que
    // el usuario autenticado tiene permiso de consultar.
    public DatosComprobante.Pagina listar(
            int pagina,
            int limite) {

        validarPaginacion(pagina, limite);

        Identidad identidad =
            identificarUsuario(false);

        Pageable paginacion = PageRequest.of(

            pagina,

            limite,

            Sort.by(

                Sort.Order.desc("fechaDeCreacion"),

                Sort.Order.desc("idComprobante")
            )
        );

        Page<ComprobanteVenta> resultado =
            switch (identidad.rol()) {

                case "ADMINISTRADOR" ->
                    comprobantes.findAll(paginacion);

                case "VENDEDOR" ->
                    comprobantes
                        .findByVenta_UsuarioResponsable_IdUsuario(

                            identidad.idUsuario(),

                            paginacion
                        );

                case "CLIENTE" ->
                    comprobantes
                        .findByVenta_UsuarioCliente_IdUsuario(

                            identidad.idUsuario(),

                            paginacion
                        );

                default ->
                    throw new AccessDeniedException(
                        "Acceso no autorizado"
                    );
            };

        return new DatosComprobante.Pagina(

            resultado.getContent()
                .stream()
                .map(this::convertirResumen)
                .toList(),

            resultado.getNumber(),

            resultado.getSize(),

            resultado.getTotalElements(),

            resultado.getTotalPages(),

            resultado.isFirst(),

            resultado.isLast()
        );
    }

    // CONSULTA INDIVIDUAL

    // Recupera el resumen de un comprobante
    // aplicando las restricciones de propiedad.
    public DatosComprobante.Resumen consultar(
            Long idComprobante) {

        Identidad identidad =
            identificarUsuario(false);

        ComprobanteVenta comprobante =
            buscarAutorizado(

                idComprobante,

                identidad
            );

        return convertirResumen(comprobante);
    }

    // CONSULTA ADMINISTRATIVA

    // Permite consultar los intentos, errores y huellas
    // de integridad exclusivamente al administrador.
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public DatosComprobante.Administracion
            consultarAdministracion(
                Long idComprobante) {

        Identidad identidad =
            identificarUsuario(false);

        if (!"ADMINISTRADOR".equals(
                identidad.rol())) {

            throw new AccessDeniedException(
                "Acceso administrativo requerido"
            );
        }

        ComprobanteVenta comprobante =
            buscarAutorizado(

                idComprobante,

                identidad
            );

        return new DatosComprobante.Administracion(

            convertirResumen(comprobante),

            comprobante.getCantidadIntentos(),

            comprobante.getFechaUltimoIntento(),

            comprobante.getUltimoErrorGeneracion(),

            comprobante.getHashArchivoPdf(),

            comprobante.getMotivoAnulacion()
        );
    }

    // IDENTIFICACIÓN DEL USUARIO

    // Verifica la cuenta autenticada mediante
    // el componente de autorización existente.
    public Identidad identificarUsuario(
            boolean escritura) {

        var usuario =
            actor.participantePedidos(escritura);

        Authentication autenticacion =
            SecurityContextHolder.getContext()
                .getAuthentication();

        if (autenticacion == null
                || !autenticacion.isAuthenticated()) {

            throw new AccessDeniedException(
                "Autenticación requerida"
            );
        }

        String rol;

        if (tieneRol(
                autenticacion,
                "ADMINISTRADOR")) {

            rol = "ADMINISTRADOR";

        } else if (tieneRol(
                autenticacion,
                "VENDEDOR")) {

            rol = "VENDEDOR";

        } else if (tieneRol(
                autenticacion,
                "CLIENTE")) {

            rol = "CLIENTE";

        } else {

            throw new AccessDeniedException(
                "Rol no autorizado"
            );
        }

        return new Identidad(

            usuario.getIdUsuario(),

            rol
        );
    }

    // VALIDACIÓN DE AUTORIDADES

    // Comprueba el rol concedido por Spring Security.
    private boolean tieneRol(
            Authentication autenticacion,
            String rol) {

        return autenticacion.getAuthorities()
            .stream()
            .anyMatch(autoridad ->

                ("ROLE_" + rol).equals(
                    autoridad.getAuthority()
                )
            );
    }

    // BÚSQUEDA AUTORIZADA

    // Aplica las restricciones directamente en
    // la consulta de persistencia.
    public ComprobanteVenta buscarAutorizado(
            Long idComprobante,
            Identidad identidad) {

        validarIdentificador(idComprobante);

        if (identidad == null) {

            throw new AccessDeniedException(
                "Identidad no autorizada"
            );
        }

        var resultado =
            switch (identidad.rol()) {

                case "ADMINISTRADOR" ->
                    comprobantes.findById(
                        idComprobante
                    );

                case "VENDEDOR" ->
                    comprobantes
                        .findByIdComprobanteAndVenta_UsuarioResponsable_IdUsuario(

                            idComprobante,

                            identidad.idUsuario()
                        );

                case "CLIENTE" ->
                    comprobantes
                        .findByIdComprobanteAndVenta_UsuarioCliente_IdUsuario(

                            idComprobante,

                            identidad.idUsuario()
                        );

                default ->
                    throw new AccessDeniedException(
                        "Acceso no autorizado"
                    );
            };

        return resultado.orElseThrow(() ->
            new EntityNotFoundException(
                "Comprobante no encontrado"
            )
        );
    }

    // REVALIDACIÓN DE PROPIEDAD

    // Comprueba nuevamente los permisos después
    // de adquirir los bloqueos de una descarga.
    public void validarPropiedad(
            Venta venta,
            Identidad identidad) {

        if (venta == null || identidad == null) {

            throw new AccessDeniedException(
                "Acceso no autorizado"
            );
        }

        boolean autorizado =
            switch (identidad.rol()) {

                case "ADMINISTRADOR" -> true;

                case "VENDEDOR" ->

                    venta.getUsuarioResponsable() != null

                    && Objects.equals(

                        venta.getUsuarioResponsable()
                            .getIdUsuario(),

                        identidad.idUsuario()
                    );

                case "CLIENTE" ->

                    venta.getUsuarioCliente() != null

                    && Objects.equals(

                        venta.getUsuarioCliente()
                            .getIdUsuario(),

                        identidad.idUsuario()
                    );

                default -> false;
            };

        if (!autorizado) {

            throw new EntityNotFoundException(
                "Comprobante no encontrado"
            );
        }
    }

    // DISPONIBILIDAD COMERCIAL

    // Comprueba si el estado y los metadatos
    // permiten solicitar la descarga del documento.
    //
    // La integridad física se verificará posteriormente.
    public boolean permiteDescarga(
            ComprobanteVenta comprobante) {

        return comprobante.getEstadoActual()
                    == EstadoComprobante.GENERADO

            && comprobante.getVenta().getEstadoActual()
                    == EstadoVenta.REGISTRADA

            && comprobante.getRutaArchivoPdf() != null

            && !comprobante.getRutaArchivoPdf().isBlank()

            && comprobante.getHashArchivoPdf() != null

            && comprobante.getHashArchivoPdf()
                .matches("[0-9a-f]{64}")

            && comprobante.getFechaGeneracion() != null;
    }

    // CONVERSIÓN DEL RESUMEN

    // Construye la respuesta comercial sin divulgar
    // rutas físicas ni referencias financieras privadas.
    private DatosComprobante.Resumen convertirResumen(
            ComprobanteVenta comprobante) {

        Venta venta = comprobante.getVenta();

        return new DatosComprobante.Resumen(

            comprobante.getIdComprobante(),

            venta.getIdVenta(),

            venta.getPedido() == null
                ? null
                : venta.getPedido().getIdPedido(),

            comprobante.getNumeroComprobante(),

            venta.getTipoVenta(),

            venta.getEstadoActual(),

            comprobante.getEstadoActual(),

            venta.getTotalVenta(),

            venta.getFechaVenta(),

            comprobante.getFechaGeneracion(),

            comprobante.getFechaAnulacion(),

            permiteDescarga(comprobante)
        );
    }

    // VALIDACIÓN DE PAGINACIÓN

    // Limita el número de registros recuperados
    // durante una misma solicitud.
    private void validarPaginacion(
            int pagina,
            int limite) {

        if (pagina < 0) {

            throw new IllegalArgumentException(
                "La página no puede ser negativa"
            );
        }

        if (limite < 1 || limite > LIMITE_MAXIMO) {

            throw new IllegalArgumentException(
                "El límite debe estar entre 1 y 100"
            );
        }
    }

    // VALIDACIÓN DEL IDENTIFICADOR

    private void validarIdentificador(
            Long idComprobante) {

        if (idComprobante == null
                || idComprobante <= 0) {

            throw new IllegalArgumentException(
                "El identificador del comprobante no es válido"
            );
        }
    }
}