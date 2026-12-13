package com.panclick.usuarios.repository;

// Herramientas para manejar fechas y resultados.
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

// Herramienta para gestionar consultas paginadas.
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageRequest;

// Componentes de Spring Data JPA.
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

// Entidades del módulo de usuarios.
import com.panclick.usuarios.model.AutorizacionTratamiento;
import com.panclick.usuarios.model.Usuario;
import com.panclick.usuarios.model.PoliticaPrivacidad;

// DTO utilizado para consultar evidencias históricas.
import com.panclick.usuarios.dto.HistorialAutorizacionDTO;

// Repositorio encargado de gestionar las autorizaciones
// del tratamiento de datos personales.
//
// Conserva las evidencias históricas y permite registrar
// revocaciones mediante una actualización condicional.
//
// Las validaciones de identidad, permisos y consentimiento
// se realizan en la capa de servicios.
public interface AutorizacionTratamientoRepository
        extends JpaRepository<AutorizacionTratamiento, Long> {


    // CONSULTAS HISTÓRICAS

    // Consulta el historial de autorizaciones de un usuario.
    //
    // Incluye autorizaciones activas y revocadas.
    // Ordena los resultados desde la fecha más reciente.
    List<AutorizacionTratamiento>
            findByUsuario_IdUsuarioOrderByFechaAutorizacionDesc(
                    Long idUsuario
            );

    // Consulta únicamente los datos necesarios para
    // presentar la evidencia histórica de autorización.
    //
    // Evita cargar información innecesaria de las cuentas
    // y el contenido completo de las políticas.
    @Query("""
            SELECT new com.panclick.usuarios.dto.HistorialAutorizacionDTO(
                a.idAutorizacion,
                p.idPolitica,
                p.version,
                a.fechaAutorizacion,
                a.medioAutorizacion,
                a.textoAutorizacion,
                a.fechaRevocacion,
                a.motivoRevocacion,
                r.idUsuario
            )
            FROM AutorizacionTratamiento a
            JOIN a.politica p
            LEFT JOIN a.usuarioQueRegistraRevocacion r
            WHERE a.usuario.idUsuario = :idUsuario
            """)
    List<HistorialAutorizacionDTO> consultarEvidencia(
            @Param("idUsuario") Long idUsuario,
            Pageable pagina
    );

    // Consulta las autorizaciones relacionadas con
    // una versión específica de la política de privacidad.
    List<AutorizacionTratamiento> findByPolitica_IdPolitica(
            Long idPolitica
    );


    // CONSULTAS DE AUTORIZACIONES ACTIVAS

    // Consulta las autorizaciones que todavía
    // no han sido revocadas por el usuario.
    //
    // Una autorización no revocada no necesariamente
    // corresponde a la política actualmente vigente.
    List<AutorizacionTratamiento>
            findByUsuario_IdUsuarioAndFechaRevocacionIsNull(
                    Long idUsuario
            );

    // Busca la autorización más reciente de un usuario
    // para una versión específica de la política.
    //
    // Utiliza el identificador como segundo criterio
    // para resolver coincidencias de fecha y hora.
    Optional<AutorizacionTratamiento>
            findFirstByUsuario_IdUsuarioAndPolitica_IdPoliticaOrderByFechaAutorizacionDescIdAutorizacionDesc(
                    Long idUsuario,
                    Long idPolitica
            );

    // Comprueba si existe una autorización sin revocar
    // para el usuario y la política indicados.
    //
    // Permite evitar consentimientos activos duplicados.
    //
    // También sirve como base para comprobar si existe
    // la autorización requerida para nuevas operaciones.
    boolean existsByUsuario_IdUsuarioAndPolitica_IdPoliticaAndFechaRevocacionIsNull(
            Long idUsuario,
            Long idPolitica
    );

    // La última evidencia incluye las revocadas para impedir volver a una aceptación anterior.
    @Query("""
            select a from AutorizacionTratamiento a join a.politica p
            where a.usuario.idUsuario = :usuario
            and (p.idPolitica = :base or (:equivalentes = true and p.idPoliticaBaseConsentimiento = :base))
            order by a.fechaAutorizacion desc, a.idAutorizacion desc
            """)
    List<AutorizacionTratamiento> buscarDecisiones(Long usuario, Long base, boolean equivalentes, Pageable limite);

    default Optional<AutorizacionTratamiento> ultimaDecision(Long usuario, Long base, boolean equivalentes) {
        return buscarDecisiones(usuario, base, equivalentes, PageRequest.of(0, 1)).stream().findFirst();
    }

    default boolean tieneConsentimientoEfectivo(Long usuario, PoliticaPrivacidad politica) {
        return ultimaDecision(usuario, politica.obtenerAmbitoConsentimiento(),
                politica.getIdPoliticaBaseConsentimiento() != null)
                .filter(evidencia -> evidencia.getFechaRevocacion() == null)
                .isPresent();
    }

    // =========================================================
    // REVOCACIÓN CONTROLADA
    // =========================================================

    // Registra la revocación de una autorización.
    //
    // Conserva intactos los siguientes datos:
    //
    // - Usuario titular.
    // - Política aceptada.
    // - Fecha original de autorización.
    // - Medio de autorización.
    // - Texto original del consentimiento.
    //
    // La actualización solamente se permite cuando:
    //
    // - Existe la autorización.
    // - No ha sido revocada anteriormente.
    // - No contiene evidencia previa de revocación.
    // - La fecha de revocación no es anterior
    //   a la fecha de autorización.
    //
    // Retorna la cantidad de registros actualizados.
    //
    // 1: revocación registrada correctamente.
    // 0: no se cumplieron las condiciones.
    @Modifying(
            flushAutomatically = true,
            clearAutomatically = true
    )
    @Query("""
            UPDATE AutorizacionTratamiento a
            SET a.fechaRevocacion = :fecha,
                a.motivoRevocacion = :motivo,
                a.usuarioQueRegistraRevocacion = :responsable
            WHERE a.idAutorizacion = :idAutorizacion
              AND a.fechaRevocacion IS NULL
              AND a.motivoRevocacion IS NULL
              AND a.usuarioQueRegistraRevocacion IS NULL
              AND a.fechaAutorizacion <= :fecha
            """)
    int revocarAutorizacion(
            @Param("idAutorizacion") Long idAutorizacion,
            @Param("fecha") LocalDateTime fecha,
            @Param("motivo") String motivo,
            @Param("responsable") Usuario responsable
    );
}
