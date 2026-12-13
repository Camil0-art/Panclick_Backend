package com.panclick.usuarios.model;

// Anotaciones utilizadas para relacionar la entidad con MySQL.
import jakarta.persistence.*;

// Permite manejar fechas y horas.
import java.time.LocalDateTime;

// Representa la tabla autorizaciones_tratamiento.
//
// Conserva la evidencia histórica de las autorizaciones
// otorgadas por los usuarios de Panclick.
//
// Una autorización existente no debe sobrescribirse.
// Las revocaciones se registran mediante una operación
// específica y condicional del repositorio.
@Entity
@Table(name = "autorizaciones_tratamiento")
public class AutorizacionTratamiento {

    // =========================================================
    // IDENTIFICADOR
    // =========================================================

    // Identificador único de la autorización.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(
            name = "id_autorizacion",
            updatable = false
    )
    private Long idAutorizacion;

    // =========================================================
    // EVIDENCIA ORIGINAL DE LA AUTORIZACIÓN
    // =========================================================

    // Usuario titular de los datos personales.
    //
    // No puede sustituirse mediante una actualización
    // ordinaria de la entidad.
    @ManyToOne(
            fetch = FetchType.LAZY,
            optional = false
    )
    @JoinColumn(
            name = "id_usuario",
            nullable = false,
            updatable = false
    )
    private Usuario usuario;

    // Versión de la política de privacidad aceptada.
    //
    // Debe conservarse la política original, incluso
    // cuando se publiquen versiones posteriores.
    @ManyToOne(
            fetch = FetchType.LAZY,
            optional = false
    )
    @JoinColumn(
            name = "id_politica",
            nullable = false,
            updatable = false
    )
    private PoliticaPrivacidad politica;

    // Fecha y hora en que se otorgó la autorización.
    //
    // El servicio establece el instante utilizado
    // para comprobar la vigencia de la política.
    @Column(
            name = "fecha_autorizacion",
            nullable = false,
            updatable = false
    )
    private LocalDateTime fechaAutorizacion;

    // Medio por el cual se otorgó la autorización.
    //
    // REGISTRO_WEB o ACTUALIZACION_WEB.
    @Enumerated(EnumType.STRING)
    @Column(
            name = "medio_autorizacion",
            nullable = false,
            updatable = false
    )
    private MedioAutorizacion medioAutorizacion;

    // Texto exacto de la autorización aceptada.
    //
    // Debe conservarse como evidencia histórica
    // del consentimiento otorgado por el usuario.
    @Column(
            name = "texto_autorizacion",
            nullable = false,
            columnDefinition = "TEXT",
            updatable = false
    )
    private String textoAutorizacion;


    // EVIDENCIA DE REVOCACIÓN

    // Fecha y hora en que se revocó la autorización.
    //
    // Su actualización se realiza mediante la consulta
    // condicional del repositorio, no mediante save().
    @Column(
            name = "fecha_revocacion",
            updatable = false
    )
    private LocalDateTime fechaRevocacion;

    // Motivo por el cual se revocó la autorización.
    //
    // Debe conservarse el motivo original registrado.
    @Column(
            name = "motivo_revocacion",
            length = 500,
            updatable = false
    )
    private String motivoRevocacion;

    // Usuario responsable de registrar la revocación.
    //
    // Puede corresponder al titular o a un administrador
    // autorizado por las reglas del servicio.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "id_usuario_que_registra_revocacion",
            updatable = false
    )
    private Usuario usuarioQueRegistraRevocacion;


    // CONSTRUCTOR

    // Constructor requerido por JPA.
    public AutorizacionTratamiento() {
    }

    // GETTERS Y SETTERS

    // Obtiene el identificador de la autorización.
    public Long getIdAutorizacion() {
        return idAutorizacion;
    }

    // Establece el identificador.
    public void setIdAutorizacion(Long idAutorizacion) {
        this.idAutorizacion = idAutorizacion;
    }

    // Obtiene el usuario titular.
    public Usuario getUsuario() {
        return usuario;
    }

    // Establece el usuario durante la creación.
    public void setUsuario(Usuario usuario) {
        this.usuario = usuario;
    }

    // Obtiene la política de privacidad aceptada.
    public PoliticaPrivacidad getPolitica() {
        return politica;
    }

    // Establece la política durante la creación.
    public void setPolitica(PoliticaPrivacidad politica) {
        this.politica = politica;
    }

    // Obtiene la fecha original de autorización.
    public LocalDateTime getFechaAutorizacion() {
        return fechaAutorizacion;
    }

    // Establece la fecha durante la creación.
    public void setFechaAutorizacion(
            LocalDateTime fechaAutorizacion) {

        this.fechaAutorizacion = fechaAutorizacion;
    }

    // Obtiene el medio de autorización.
    public MedioAutorizacion getMedioAutorizacion() {
        return medioAutorizacion;
    }

    // Establece el medio durante la creación.
    public void setMedioAutorizacion(
            MedioAutorizacion medioAutorizacion) {

        this.medioAutorizacion = medioAutorizacion;
    }

    // Obtiene el texto original de consentimiento.
    public String getTextoAutorizacion() {
        return textoAutorizacion;
    }

    // Establece el texto durante la creación.
    public void setTextoAutorizacion(
            String textoAutorizacion) {

        this.textoAutorizacion = textoAutorizacion;
    }

    // Obtiene la fecha de revocación.
    public LocalDateTime getFechaRevocacion() {
        return fechaRevocacion;
    }

    // Conservado por compatibilidad con las pruebas
    // y los componentes existentes.
    //
    // No permite persistir cambios ordinarios
    // sobre una autorización existente.
    public void setFechaRevocacion(
            LocalDateTime fechaRevocacion) {

        this.fechaRevocacion = fechaRevocacion;
    }

    // Obtiene el motivo de revocación.
    public String getMotivoRevocacion() {
        return motivoRevocacion;
    }

    // Conservado por compatibilidad con las pruebas.
    public void setMotivoRevocacion(
            String motivoRevocacion) {

        this.motivoRevocacion = motivoRevocacion;
    }

    // Obtiene el responsable de la revocación.
    public Usuario getUsuarioQueRegistraRevocacion() {
        return usuarioQueRegistraRevocacion;
    }

    // Conservado por compatibilidad con los
    // componentes existentes del proyecto.
    public void setUsuarioQueRegistraRevocacion(
            Usuario usuarioQueRegistraRevocacion) {

        this.usuarioQueRegistraRevocacion =
                usuarioQueRegistraRevocacion;
    }
}