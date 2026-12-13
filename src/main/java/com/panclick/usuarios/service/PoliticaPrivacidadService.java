// Paquete de los servicios del módulo de usuarios.
package com.panclick.usuarios.service;

// Permite manejar fechas, zonas horarias y listas.
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.nio.charset.StandardCharsets;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.validation.annotation.Validated;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import com.panclick.security.UsuarioAutenticado;
import com.panclick.usuarios.dto.BorradorPoliticaDTO;
import com.panclick.usuarios.dto.EditarPoliticaDTO;
import com.panclick.usuarios.dto.PublicarPoliticaDTO;
import com.panclick.usuarios.dto.PaginaConsulta;
import com.panclick.usuarios.model.Usuario;
import com.panclick.usuarios.repository.UsuarioRepository;
import com.panclick.usuarios.repository.RolRepository;

// Anotaciones para gestionar permisos, servicios y transacciones.
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Importa el DTO, las entidades y el repositorio de políticas.
import com.panclick.usuarios.dto.PoliticaPrivacidadDTO;
import com.panclick.usuarios.model.EstadoPoliticaPrivacidad;
import com.panclick.usuarios.model.PoliticaPrivacidad;
import com.panclick.usuarios.model.TipoCambioPolitica;
import com.panclick.usuarios.repository.PoliticaPrivacidadRepository;

// Servicio encargado de consultar y validar las políticas de privacidad.
// Las transacciones son de solo lectura por defecto.
@Service
@Validated
@Transactional(readOnly = true)
public class PoliticaPrivacidadService {

    // Establece la zona horaria utilizada en Colombia.
    private static final ZoneId ZONA_HORARIA =
            ZoneId.of("America/Bogota");
    // Limita el tamaño de las ediciones antes de enviar contenido a MySQL.
    private static final int MAX_BYTES_CONTENIDO = 1_048_576;

    // Repositorio encargado de consultar las políticas en MySQL.
    private final PoliticaPrivacidadRepository politicaRepository;
    private final UsuarioRepository usuarios;
    private final RolRepository roles;
    private final Clock reloj;

    // Constructor que recibe e inyecta el repositorio.
    public PoliticaPrivacidadService(
            PoliticaPrivacidadRepository politicaRepository, UsuarioRepository usuarios,
            RolRepository roles, Clock reloj) {

        this.politicaRepository = politicaRepository;
        this.usuarios = usuarios;
        this.roles = roles;
        this.reloj = reloj.withZone(ZONA_HORARIA);
    }

    // Busca una política mediante su identificador.
    // Método interno utilizado por otros servicios.
    public PoliticaPrivacidad buscarPorId(Long idPolitica) {

        return politicaRepository.findById(idPolitica)
                .orElseThrow(() ->
                    new RecursoNoEncontradoException(
                        "La política de privacidad no existe"
                    )
                );
    }

    // Busca una política mediante su versión.
    // Método interno que permite consultar versiones específicas.
    public PoliticaPrivacidad buscarPorVersion(String version) {

        return politicaRepository.findByVersion(version)
                .orElseThrow(() ->
                    new IllegalArgumentException(
                        "La versión de la política no existe"
                    )
                );
    }

    // Comprueba si una versión ya se encuentra registrada.
    // Se utilizará durante la administración de políticas.
    public boolean existeVersion(String version) {

        return politicaRepository.existsByVersion(version);
    }

    // Obtiene la política de privacidad actualmente vigente.
    // Se mantiene disponible para el registro público de usuarios.
    public PoliticaPrivacidad obtenerPoliticaVigente() {

        // Obtiene la fecha y hora actual de Colombia.
        return vigenteEn(ahora());
    }

    private LocalDateTime ahora() {
        return LocalDateTime.now(reloj).truncatedTo(ChronoUnit.SECONDS);
    }

    private PoliticaPrivacidad vigenteEn(LocalDateTime fechaActual) {

        // Consulta las políticas publicadas y vigentes.
        List<PoliticaPrivacidad> politicas =
                politicaRepository.buscarPoliticasVigentes(
                    EstadoPoliticaPrivacidad.PUBLICADA,
                    fechaActual
                );

        // Impide continuar si no existe una política vigente.
        if (politicas.isEmpty()) {

            throw new IllegalStateException(
                "No existe una política de privacidad vigente"
            );
        }

        // Impide continuar si existen varias políticas vigentes.
        // El sistema debe tener una única política vigente.
        if (politicas.size() > 1) {

            throw new IllegalStateException(
                "Existe más de una política de privacidad vigente"
            );
        }

        // Devuelve la única política vigente encontrada.
        return politicas.getFirst();
    }

    // Comprueba que la política aceptada por el usuario
    // corresponda a la política actualmente vigente.
    public PoliticaPrivacidad validarPoliticaVigente(
            Long idPolitica) {

        PoliticaPrivacidad politicaVigente =
                obtenerPoliticaVigente();

        // Compara el identificador recibido con el vigente.
        if (!politicaVigente.getIdPolitica().equals(idPolitica)) {

            throw new IllegalArgumentException(
                "Debes aceptar la política de privacidad vigente"
            );
        }

        return politicaVigente;
    }

    // Consulta pública de la política de privacidad vigente.
    // No requiere que el usuario haya iniciado sesión.
    // Devuelve un DTO en lugar de la entidad completa.
    public PoliticaPrivacidadDTO consultarPoliticaVigente() {

        return convertirDTO(
            obtenerPoliticaVigente()
        );
    }

    // Consulta administrativa de una política específica.
    // Permite consultar políticas vigentes, retiradas o borradores.
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public PoliticaPrivacidadDTO consultarPorId(
            Long idPolitica) {

        administradorActual(false);
        return convertirDTO(
            buscarPorId(idPolitica)
        );
    }

    // Consulta el historial completo de políticas de privacidad.
    // Solamente el administrador puede consultar este listado.
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public List<PoliticaPrivacidadDTO> listarPoliticas() {
        return listarPoliticas(0, 20);
    }

    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public List<PoliticaPrivacidadDTO> listarPoliticas(int pagina, int cantidad) {
        administradorActual(false);

        // Ordena las políticas de la más reciente a la más antigua
        // y convierte cada entidad en un DTO de respuesta.
        return politicaRepository
                .findAll(PaginaConsulta.de(pagina, cantidad, "idPolitica"))
                .stream()
                .map(this::convertirDTO)
                .toList();
    }

    // La lectura compartida coordina la aceptación con cualquier retiro simultáneo.
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public PoliticaPrivacidad bloquearParaConsentimiento(Long idPolitica) {
        return politicaRepository.bloquearParaConsentimiento(idPolitica)
                .orElseThrow(() -> new IllegalArgumentException("Política inválida"));
    }

    // La fecha guardada en la evidencia es exactamente la utilizada para evaluar la vigencia.
    public LocalDateTime instanteConsentimiento(Long idPolitica) {
        LocalDateTime fecha = ahora();
        if (!vigenteEn(fecha).getIdPolitica().equals(idPolitica)) {
            throw new IllegalArgumentException("La política ya no está vigente");
        }
        return fecha;
    }

    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public PoliticaPrivacidadDTO crearBorrador(@Valid @NotNull BorradorPoliticaDTO datos) {
        Usuario responsable = administradorActual();
        validarTexto(datos.titulo().strip(), datos.contenido());
        if (existeVersion(datos.version().strip())) {
            throw new ConflictoPrivacidadException("La versión ya existe");
        }
        PoliticaPrivacidad politica = new PoliticaPrivacidad();
        politica.setVersion(datos.version().strip());
        politica.setTitulo(datos.titulo().strip());
        politica.setContenido(datos.contenido());
        politica.setUsuarioResponsable(responsable);
        return convertirDTO(politicaRepository.saveAndFlush(politica));
    }

    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public PoliticaPrivacidadDTO editar(Long id, @Valid @NotNull EditarPoliticaDTO datos) {
        administradorActual();
        String titulo = datos.titulo().strip();
        String contenido = datos.contenido();
        validarTexto(titulo, contenido);
        // Comparte el bloqueo de fila con la publicación del borrador.
        bloquearPolitica(id, EstadoPoliticaPrivacidad.BORRADOR);
        if (politicaRepository.editarBorrador(id, EstadoPoliticaPrivacidad.BORRADOR, titulo, contenido) != 1) {
            throw new ConflictoPrivacidadException("El borrador ya no se puede editar");
        }
        return convertirDTO(buscarPorId(id));
    }

    private boolean esBlanco(String valor) {
        return valor.codePoints().allMatch(c -> Character.isWhitespace(c) || Character.isSpaceChar(c));
    }

    // El mismo límite protege la creación, la edición y la salida de borradores históricos.
    private void validarTexto(String titulo, String contenido) {
        if (esBlanco(titulo) || titulo.codePointCount(0, titulo.length()) > 150
                || contenido.length() > MAX_BYTES_CONTENIDO || esBlanco(contenido)
                || !StandardCharsets.UTF_8.newEncoder().canEncode(contenido)
                || contenido.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES_CONTENIDO) {
            throw new IllegalArgumentException("Título o contenido de política inválido");
        }
    }

    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public PoliticaPrivacidadDTO publicar(Long id, @Valid @NotNull PublicarPoliticaDTO datos) {
        Usuario responsable = administradorActual();
        PoliticaPrivacidad politica = bloquearTransicion(id, EstadoPoliticaPrivacidad.BORRADOR);
        LocalDateTime fecha = ahora();
        LocalDateTime inicio = datos.fechaInicioVigencia() == null ? fecha : datos.fechaInicioVigencia();
        LocalDateTime fin = datos.fechaFinVigencia();
        validarPublicacion(politica, datos, fecha, inicio, fin);
        if (datos.tipoCambio() == TipoCambioPolitica.EDITORIAL) {
            throw new IllegalArgumentException("Un cambio editorial requiere identificar la política anterior");
        }
        if (politicaRepository.contarSolapamientos(EstadoPoliticaPrivacidad.PUBLICADA, inicio, fin) != 0) {
            throw new ConflictoPrivacidadException("La vigencia se superpone a otra versión publicada");
        }
        politica.clasificarConsentimiento(null);
        registrarPublicacion(politica, responsable, fecha, inicio, fin);
        return convertirDTO(politica);
    }

    // Cierra el intervalo anterior y abre el siguiente en una sola transacción.
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public PoliticaPrivacidadDTO sustituir(Long idAnterior, Long idNueva, @Valid @NotNull PublicarPoliticaDTO datos) {
        Usuario responsable = administradorActual();
        if (datos.tipoCambio() == null) {
            throw new IllegalArgumentException("La sustitución requiere clasificar el cambio de tratamiento");
        }
        PoliticaPrivacidad anterior = bloquearTransicion(idAnterior, EstadoPoliticaPrivacidad.PUBLICADA);
        PoliticaPrivacidad nueva = bloquearPolitica(idNueva, EstadoPoliticaPrivacidad.BORRADOR);
        LocalDateTime fecha = ahora();
        LocalDateTime inicio = datos.fechaInicioVigencia() == null ? fecha : datos.fechaInicioVigencia();
        LocalDateTime fin = anterior.getFechaFinVigencia();
        validarPublicacion(nueva, datos, fecha, inicio, fin);
        // La sustitución conserva el final programado y las publicaciones posteriores.
        if ((datos.fechaFinVigencia() != null && !datos.fechaFinVigencia().equals(fin))
                || !inicio.isAfter(anterior.getFechaInicioVigencia())
                || fecha.isBefore(anterior.getFechaInicioVigencia())
                || (fin != null && !inicio.isBefore(fin))
                || politicaRepository.contarAutorizacionesDesde(idAnterior, inicio) != 0
                || politicaRepository.contarSolapamientosExcepto(EstadoPoliticaPrivacidad.PUBLICADA,
                        inicio, fin, idAnterior) != 0) {
            throw new ConflictoPrivacidadException("La sustitución alteraría el historial o la continuidad de vigencia");
        }
        nueva.clasificarConsentimiento(datos.tipoCambio() == TipoCambioPolitica.EDITORIAL ? anterior : null);
        anterior.setFechaFinVigencia(inicio);
        registrarPublicacion(nueva, responsable, fecha, inicio, fin);
        return convertirDTO(nueva);
    }

    private void validarPublicacion(PoliticaPrivacidad politica, PublicarPoliticaDTO datos,
            LocalDateTime fecha, LocalDateTime inicio, LocalDateTime fin) {
        validarTexto(politica.getTitulo(), politica.getContenido());
        if (!datos.aprobadaPorPropietario() || inicio.isBefore(fecha) || !fechaMysql(inicio)
                || (fin != null && (!fin.isAfter(inicio) || !fechaMysql(fin)))
                || politica.getVersion().isBlank()) {
            throw new IllegalArgumentException("Aprobación, contenido o vigencia inválidos");
        }
    }

    private boolean fechaMysql(LocalDateTime fecha) {
        return fecha.getYear() >= 1000 && fecha.getYear() <= 9999 && fecha.getNano() == 0;
    }

    private void registrarPublicacion(PoliticaPrivacidad politica, Usuario responsable, LocalDateTime fecha,
            LocalDateTime inicio, LocalDateTime fin) {
        politica.setEstadoActual(EstadoPoliticaPrivacidad.PUBLICADA);
        politica.setFechaPublicacion(fecha);
        politica.setFechaInicioVigencia(inicio);
        politica.setFechaFinVigencia(fin);
        politica.setUsuarioResponsable(responsable);
    }

    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public PoliticaPrivacidadDTO retirar(Long id) {
        Usuario responsable = administradorActual();
        PoliticaPrivacidad politica = bloquearTransicion(id, EstadoPoliticaPrivacidad.PUBLICADA);
        LocalDateTime fecha = ahora();
        LocalDateTime inicio = politica.getFechaInicioVigencia();
        LocalDateTime fin = politica.getFechaFinVigencia();
        // Impide deshacer mediante retiro un empalme programado entre versiones.
        if ((fecha.isBefore(inicio) && (fin == null
                || politicaRepository.existsByEstadoActualAndFechaFinVigencia(EstadoPoliticaPrivacidad.PUBLICADA, inicio)))
                || (fin != null && fecha.isBefore(fin)
                && politicaRepository.existsByEstadoActualAndFechaInicioVigencia(EstadoPoliticaPrivacidad.PUBLICADA, fin))) {
            throw new ConflictoPrivacidadException("El retiro interrumpiría una vigencia programada");
        }
        // Preserva el periodo original de una versión programada o ya vencida.
        if (!fecha.isBefore(politica.getFechaInicioVigencia())
                && (politica.getFechaFinVigencia() == null || fecha.isBefore(politica.getFechaFinVigencia()))) {
            if (fecha.equals(politica.getFechaInicioVigencia()) || politicaRepository.contarAutorizacionesDesde(id, fecha) != 0) {
                throw new ConflictoPrivacidadException("El cierre debe ser posterior al inicio y a las autorizaciones");
            }
            politica.setFechaFinVigencia(fecha);
        }
        politica.setEstadoActual(EstadoPoliticaPrivacidad.RETIRADA);
        politica.setUsuarioResponsable(responsable);
        return convertirDTO(politica);
    }

    private PoliticaPrivacidad bloquearTransicion(Long id, EstadoPoliticaPrivacidad esperado) {
        roles.bloquearPublicaciones().orElseThrow(() -> new IllegalStateException("Falta el rol administrativo"));
        return bloquearPolitica(id, esperado);
    }

    private PoliticaPrivacidad bloquearPolitica(Long id, EstadoPoliticaPrivacidad esperado) {
        PoliticaPrivacidad politica = politicaRepository.bloquearParaCambio(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("La política no existe"));
        if (politica.getEstadoActual() != esperado) {
            throw new ConflictoPrivacidadException("Transición de política inválida");
        }
        return politica;
    }

    private Usuario administradorActual() {
        return administradorActual(true);
    }

    private Usuario administradorActual(boolean conBloqueo) {
        var autenticacion = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacion == null || !autenticacion.isAuthenticated()
                || !(autenticacion.getPrincipal() instanceof UsuarioAutenticado actor)
                || !"ADMINISTRADOR".equals(actor.getRol())) {
            throw new AccessDeniedException("Se requiere administrador");
        }
        var usuario = conBloqueo ? usuarios.buscarPorIdConBloqueo(actor.getIdUsuario()) : usuarios.findById(actor.getIdUsuario());
        return usuario
                .filter(u -> Boolean.TRUE.equals(u.getEstaActivo()) && Boolean.TRUE.equals(u.getCorreoVerificado())
                        && "ADMINISTRADOR".equals(u.getRol().getNombre()))
                .orElseThrow(() -> new AccessDeniedException("Se requiere administrador"));
    }

    // Convierte una entidad PoliticaPrivacidad en un DTO.
    // Permite controlar la información entregada al frontend.
    private PoliticaPrivacidadDTO convertirDTO(
            PoliticaPrivacidad politica) {

        return new PoliticaPrivacidadDTO(
            politica.getIdPolitica(),
            politica.getVersion(),
            politica.getTitulo(),
            politica.getContenido(),
            politica.getEstadoActual().name(),
            politica.getFechaPublicacion(),
            politica.getFechaInicioVigencia(),
            politica.getFechaFinVigencia()
        );
    }
}
