package com.panclick.security;

import com.panclick.exception.ManejadorExcepciones;
import com.panclick.usuarios.controller.UsuarioController;
import com.panclick.usuarios.controller.PrivacidadController;
import com.panclick.usuarios.dto.ActualizarPerfilDTO;
import com.panclick.usuarios.dto.PublicarPoliticaDTO;
import com.panclick.usuarios.service.AutorizacionTratamientoService;
import com.panclick.usuarios.dto.SolicitudRecuperacionDTO;
import com.panclick.usuarios.service.EntregaCorreo;
import com.panclick.usuarios.service.PoliticaPrivacidadService;
import com.panclick.usuarios.service.RecuperacionContrasenaService;
import com.panclick.usuarios.service.SolicitudesRecuperacion;
import com.panclick.usuarios.service.UsuarioService;
import com.panclick.usuarios.service.VerificacionCorreoService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.core.convert.ConversionService;

import org.springframework.context.annotation.Bean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

import org.springframework.http.MediaType;

import org.springframework.mock.web.MockHttpSession;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.web.csrf.CsrfToken;

import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.context.web.WebAppConfiguration;

import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import com.panclick.config.SecurityConfig;
import com.panclick.usuarios.controller.AutenticacionController;
import com.panclick.usuarios.dto.InicioSesionDTO;
import com.panclick.usuarios.dto.UsuarioRespuestaDTO;
import com.panclick.usuarios.service.AutenticacionService;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import static org.springframework.security.test.web.servlet.setup
        .SecurityMockMvcConfigurers.springSecurity;

import static org.springframework.test.web.servlet.request
        .MockMvcRequestBuilders.*;

import static org.springframework.test.web.servlet.result
        .MockMvcResultMatchers.*;

// Pruebas de integración HTTP de la gestión de sesiones
@SpringJUnitConfig(GestionSesionesHttpTest.ConfiguracionPruebas.class)
@WebAppConfiguration
class GestionSesionesHttpTest {

    private static final String BASE =
            "/api/autenticacion";

    private static final String CORREO =
            "cliente@example.com";

    private static final String CREDENCIALES_VALIDAS = """
            {
                "correo": "cliente@example.com",
                "contrasena": "ClavePrueba123!"
            }
            """;

    private static final String CREDENCIALES_INVALIDAS = """
            {
                "correo": "cliente@example.com",
                "contrasena": "ClaveIncorrecta123!"
            }
            """;

    @Autowired
    private WebApplicationContext contexto;

    @Autowired
    private AutenticacionService autenticacionService;

    @Autowired
    private RelojPruebas reloj;

    @MockitoBean
    private UsuarioService usuarios;
    @MockitoBean
    private VerificacionCorreoService verificaciones;
    @MockitoBean
    private RecuperacionContrasenaService recuperacion;
    @MockitoBean
    private SolicitudesRecuperacion solicitudes;
    @MockitoBean
    private EntregaCorreo entrega;
    @MockitoBean
    private PoliticaPrivacidadService politicas;
    @MockitoBean private AutorizacionTratamientoService autorizaciones;
    @Autowired private ControlIntentosIpService ips;

    @MockitoBean private com.panclick.catalogo.service.AdministracionCatalogoService catalogo;
    @MockitoBean private com.panclick.catalogo.service.PromocionesService promociones;
    @MockitoBean private com.panclick.catalogo.service.InventarioService inventario;
    @MockitoBean private com.panclick.carrito.service.CarritoService carrito;
    @MockitoBean private com.panclick.ventas.service.ConsultaComprobanteService consultaComprobante;
    @MockitoBean private com.panclick.ventas.service.DescargaComprobanteService descargaComprobante;
    @MockitoBean private com.panclick.ventas.service.ReintentoComprobanteService reintentos;

    private MockMvc mockMvc;

    // Configuración aislada para las pruebas de integración
    @TestConfiguration(proxyBeanMethods = false)
    @EnableWebMvc
    @Import({
            SecurityConfig.class,
            com.panclick.catalogo.controller.AdministracionCatalogoController.class,
            com.panclick.catalogo.controller.PromocionesController.class,
            com.panclick.catalogo.controller.InventarioController.class,
            com.panclick.carrito.controller.CarritoController.class,
            com.panclick.ventas.controller.ComprobanteController.class,
            com.panclick.catalogo.controller.ErroresCatalogo.class,
            ProveedorAutenticacion.class,
            GestionSesionesService.class,
            AutenticacionController.class,
            UsuarioController.class,
            PrivacidadController.class,
            ManejadorExcepciones.class,
            ControlIntentosIpService.class,
            RegistroSesiones.class,
            ControlIntentosService.class
    })
    static class ConfiguracionPruebas {

        // Habilitar la conversión de propiedades de Spring Boot
        @Bean
        static ConversionService conversionService() {

            return new ApplicationConversionService();
        }

        // La integración HTTP sustituye la persistencia; la suite MySQL usa transacciones reales.
        @Bean
        TransactionOperations transacciones() {
            return TransactionOperations.withoutTransaction();
        }

        // Simular únicamente la validación de credenciales
        @Bean
        AutenticacionService autenticacionService() {

            return mock(AutenticacionService.class);
        }

        // Controlar el tiempo sin esperar horas reales
        @Bean
        @Primary
        RelojPruebas relojPruebas() {

            return new RelojPruebas(
                    Instant.parse("2026-12-08T17:00:00Z"));
        }
    }

    // Representar una sesión junto con su token CSRF
    private record SesionCsrf(
            MockHttpSession sesion,
            String token) {
    }

    // Preparar MockMvc con la cadena real de Spring Security
    @BeforeEach
    void prepararPruebas() {

        mockMvc = MockMvcBuilders
                .webAppContextSetup(contexto)
                .apply(springSecurity())
                .build();

        // Cada caso comienza fuera de las ventanas de intentos del caso anterior.
        reloj.avanzar(Duration.ofMinutes(16));
        reset(autenticacionService);

        // Crear un usuario ficticio para las pruebas
        UsuarioRespuestaDTO usuario =
                new UsuarioRespuestaDTO(
                        1L,
                        "Cliente",
                        "Prueba",
                        CORREO,
                        "3001234567",
                        "CLIENTE",
                        true,
                        true,
                        true,
                        null,
                        null);

        // Simular la validación de las credenciales
        when(autenticacionService.autenticar(
                any(InicioSesionDTO.class)))
                .thenAnswer(invocacion -> {

                    InicioSesionDTO datos =
                            invocacion.getArgument(0);

                    if (CORREO.equals(datos.correo())
                            && "ClavePrueba123!"
                                    .equals(datos.contrasena())) {

                        return usuario;
                    }

                    throw new BadCredentialsException(
                            "Correo o contraseña incorrectos");
                });
    }

    // Obtener un token CSRF mediante una petición pública
    private SesionCsrf obtenerCsrf() throws Exception {

        MvcResult resultado = mockMvc.perform(
                        get(BASE + "/csrf"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();

        MockHttpSession sesion =
                (MockHttpSession) resultado.getRequest()
                        .getSession(false);

        CsrfToken token = (CsrfToken)
                resultado.getRequest().getAttribute(
                        CsrfToken.class.getName());

        assertNotNull(sesion);
        assertNotNull(token);

        return new SesionCsrf(sesion, token.getToken());
    }

    // Obtener un token CSRF para una sesión existente
    private SesionCsrf obtenerCsrf(
            MockHttpSession sesion) throws Exception {

        MvcResult resultado = mockMvc.perform(
                        get(BASE + "/csrf")
                                .session(sesion))
                .andExpect(status().isOk())
                .andReturn();

        CsrfToken token = (CsrfToken)
                resultado.getRequest().getAttribute(
                        CsrfToken.class.getName());

        assertNotNull(token);

        return new SesionCsrf(
                (MockHttpSession) resultado.getRequest()
                        .getSession(false),
                token.getToken());
    }

    // Iniciar sesión utilizando un token CSRF válido
    private MockHttpSession iniciarSesion(
            SesionCsrf datosCsrf) throws Exception {
        return iniciarSesion(datosCsrf, "CLIENTE");
    }

    private MockHttpSession iniciarSesion(SesionCsrf datosCsrf, String rolEsperado) throws Exception {

        MvcResult resultado = mockMvc.perform(
                        post(BASE + "/iniciar-sesion")
                                .session(datosCsrf.sesion())
                                .header(
                                        "X-CSRF-TOKEN",
                                        datosCsrf.token())
                                .with(request -> {

                                    request.setRequestedSessionId(
                                            datosCsrf.sesion().getId());

                                    request.setRequestedSessionIdValid(
                                            true);

                                    return request;
                                })
                                .contentType(
                                        MediaType.APPLICATION_JSON)
                                .content(CREDENCIALES_VALIDAS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rol").value(rolEsperado))
                .andReturn();

        MockHttpSession sesion =
                (MockHttpSession) resultado.getRequest()
                        .getSession(false);

        assertNotNull(sesion);

        return sesion;
    }

    // CP-01: Permitir la obtención pública del token CSRF
    @Test
    void debePermitirConsultaPublicaCsrf() throws Exception {

        mockMvc.perform(get(BASE + "/csrf"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.headerName")
                        .value("X-CSRF-TOKEN"))
                .andExpect(jsonPath("$.parameterName")
                        .value("_csrf"))
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    // CP-02: Rechazar el inicio de sesión sin token CSRF
    @Test
    void debeRechazarInicioSinCsrf() throws Exception {

        mockMvc.perform(
                        post(BASE + "/iniciar-sesion")
                                .contentType(
                                        MediaType.APPLICATION_JSON)
                                .content(CREDENCIALES_VALIDAS))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo")
                        .value("CSRF_INVALIDO"));

        verifyNoInteractions(autenticacionService);
    }

    // CP-03: Rechazar un token CSRF incorrecto
    @Test
    void debeRechazarTokenIncorrecto() throws Exception {

        SesionCsrf datosCsrf = obtenerCsrf();

        mockMvc.perform(
                        post(BASE + "/iniciar-sesion")
                                .session(datosCsrf.sesion())
                                .header(
                                        "X-CSRF-TOKEN",
                                        "token-incorrecto")
                                .contentType(
                                        MediaType.APPLICATION_JSON)
                                .content(CREDENCIALES_VALIDAS))
                .andExpect(status().isForbidden());

        verifyNoInteractions(autenticacionService);
    }

    // CP-04: Rechazar credenciales incorrectas
    @Test
    void debeRechazarCredencialesIncorrectas() throws Exception {

        SesionCsrf datosCsrf = obtenerCsrf();

        mockMvc.perform(
                        post(BASE + "/iniciar-sesion")
                                .session(datosCsrf.sesion())
                                .header(
                                        "X-CSRF-TOKEN",
                                        datosCsrf.token())
                                .contentType(
                                        MediaType.APPLICATION_JSON)
                                .content(CREDENCIALES_INVALIDAS))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo")
                        .value("AUTENTICACION_INVALIDA"));
    }

    // CP-05: Iniciar sesión con credenciales correctas
    @Test
    void debeIniciarSesionCorrectamente() throws Exception {

        MockHttpSession sesion =
                iniciarSesion(obtenerCsrf());

        assertNotNull(
                sesion.getAttribute("SPRING_SECURITY_CONTEXT"));
    }

    // CP-06: Renovar el identificador al iniciar sesión
    @Test
    void debeRenovarIdentificadorDeSesion() throws Exception {

        SesionCsrf datosCsrf = obtenerCsrf();

        String identificadorAnterior =
                datosCsrf.sesion().getId();

        MockHttpSession sesion = iniciarSesion(datosCsrf);

        assertNotEquals(
                identificadorAnterior,
                sesion.getId());
    }

    // CP-07: Conservar la autenticación entre peticiones
    @Test
    void debeConservarSesionEntrePeticiones() throws Exception {

        MockHttpSession sesion =
                iniciarSesion(obtenerCsrf());

        mockMvc.perform(
                        get(BASE + "/sesion")
                                .session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idUsuario").value(1))
                .andExpect(jsonPath("$.correo").value(CORREO))
                .andExpect(jsonPath("$.rol").value("CLIENTE"))
                .andExpect(jsonPath("$.contrasena").doesNotExist())
                .andExpect(jsonPath("$.hashContrasena").doesNotExist());
    }

    // CP-08: Impedir consultas sin autenticación
    @Test
    void debeRechazarConsultaSinSesion() throws Exception {

        mockMvc.perform(get(BASE + "/sesion"))
                .andExpect(status().isUnauthorized());
    }

    // CP-09: Registrar el momento de inicio de sesión
    @Test
    void debeRegistrarInicioDeSesion() throws Exception {

        MockHttpSession sesion =
                iniciarSesion(obtenerCsrf());

        assertEquals(
                reloj.instant(),
                sesion.getAttribute(
                        ControlSesionFilter.ATRIBUTO_INICIO_SESION));
    }

    // CP-10: Invalidar el token CSRF anterior a la autenticación
    @Test
    void debeInvalidarTokenAnterior() throws Exception {

        SesionCsrf datosCsrf = obtenerCsrf();

        MockHttpSession sesion = iniciarSesion(datosCsrf);

        mockMvc.perform(
                        post(BASE + "/cerrar-sesion")
                                .session(sesion)
                                .header(
                                        "X-CSRF-TOKEN",
                                        datosCsrf.token()))
                .andExpect(status().isForbidden());
    }

    // CP-11: Rechazar el cierre de sesión sin token CSRF
    @Test
    void debeRechazarCierreSinCsrf() throws Exception {

        MockHttpSession sesion =
                iniciarSesion(obtenerCsrf());

        mockMvc.perform(
                        post(BASE + "/cerrar-sesion")
                                .session(sesion))
                .andExpect(status().isForbidden());

        assertFalse(sesion.isInvalid());
    }

    // CP-12: Cerrar sesión con un token CSRF actualizado
    @Test
    void debeCerrarSesionCorrectamente() throws Exception {

        MockHttpSession sesion =
                iniciarSesion(obtenerCsrf());

        SesionCsrf nuevoCsrf = obtenerCsrf(sesion);

        mockMvc.perform(
                        post(BASE + "/cerrar-sesion")
                                .session(sesion)
                                .header(
                                        "X-CSRF-TOKEN",
                                        nuevoCsrf.token()))
                .andExpect(status().isNoContent());

        assertTrue(sesion.isInvalid());
    }

    // CP-13: Impedir consultas después del cierre de sesión
    @Test
    void debeImpedirConsultaDespuesDelCierre() throws Exception {

        MockHttpSession sesion =
                iniciarSesion(obtenerCsrf());

        SesionCsrf nuevoCsrf = obtenerCsrf(sesion);

        mockMvc.perform(
                        post(BASE + "/cerrar-sesion")
                                .session(sesion)
                                .header(
                                        "X-CSRF-TOKEN",
                                        nuevoCsrf.token()))
                .andExpect(status().isNoContent());

        assertTrue(sesion.isInvalid());

        mockMvc.perform(get(BASE + "/sesion"))
                .andExpect(status().isUnauthorized());
    }

    // CP-14: Permitir una sesión antes de alcanzar las 24 horas
    @Test
    void debePermitirSesionAntesDeExpirar() throws Exception {

        MockHttpSession sesion =
                iniciarSesion(obtenerCsrf());

        reloj.avanzar(
                Duration.ofHours(24).minusSeconds(1));

        mockMvc.perform(
                        get(BASE + "/sesion")
                                .session(sesion))
                .andExpect(status().isOk());

        assertFalse(sesion.isInvalid());
    }

    // CP-15: Invalidar la sesión al alcanzar las 24 horas
    @Test
    void debeInvalidarSesionAlExpirar() throws Exception {

        MockHttpSession sesion =
                iniciarSesion(obtenerCsrf());

        reloj.avanzar(Duration.ofHours(24));

        mockMvc.perform(
                        get(BASE + "/sesion")
                                .session(sesion))
                .andExpect(status().isUnauthorized());

        assertTrue(sesion.isInvalid());
    }

    // CP-16: Denegar rutas que todavía no están autorizadas
    @Test
    void debeDenegarRutasNoAutorizadas() throws Exception {

        mockMvc.perform(get("/"))
                .andExpect(status().isForbidden());
    }

    // CP-17: Impedir el almacenamiento en caché de la sesión
    @Test
    void debeImpedirCacheDeSesion() throws Exception {

        MockHttpSession sesion =
                iniciarSesion(obtenerCsrf());

        mockMvc.perform(
                        get(BASE + "/sesion")
                                .session(sesion))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        "Cache-Control",
                        "no-store"));
    }

    // CP-18: Rechazar un token perteneciente a otra sesión
    @Test
    void debeRechazarTokenDeOtraSesion() throws Exception {

        SesionCsrf primeraSesion = obtenerCsrf();
        SesionCsrf segundaSesion = obtenerCsrf();

        mockMvc.perform(
                        post(BASE + "/iniciar-sesion")
                                .session(segundaSesion.sesion())
                                .header(
                                        "X-CSRF-TOKEN",
                                        primeraSesion.token())
                                .contentType(
                                        MediaType.APPLICATION_JSON)
                                .content(CREDENCIALES_VALIDAS))
                .andExpect(status().isForbidden());

        verifyNoInteractions(autenticacionService);
    }

    // CP-HTTP-19. Una IP ya restringida no llega al servicio que comprueba las credenciales.
    @Test void rechazarIpRestringida() throws Exception {
        String ip = "192.0.2.20";
        for (int i = 0; i < 50; i++) assertTrue(ips.permitirAutenticacion(ip));
        var csrf = obtenerCsrf();
        mockMvc.perform(post(BASE + "/iniciar-sesion").session(csrf.sesion())
                .header("X-CSRF-TOKEN", csrf.token()).header("X-Forwarded-For", "192.0.2.21")
                .with(r -> { r.setRemoteAddr(ip); return r; })
                .contentType(MediaType.APPLICATION_JSON).content(CREDENCIALES_VALIDAS))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(autenticacionService);
    }

    // CP-HTTP-20. Recuperación toma la dirección del socket y devuelve un acuse vacío.
    @Test void aceptarRecuperacion() throws Exception {
        var csrf = obtenerCsrf();
        mockMvc.perform(post("/api/usuarios/recuperacion").session(csrf.sesion())
                .header("X-CSRF-TOKEN", csrf.token()).header("X-Forwarded-For", "192.0.2.22")
                .with(r -> { r.setRemoteAddr("192.0.2.23"); return r; })
                .contentType(MediaType.APPLICATION_JSON).content("{\"correo\":\"  Cliente@example.invalid  \"}"))
                .andExpect(status().isAccepted()).andExpect(content().string(""));
        verify(solicitudes).solicitar(new SolicitudRecuperacionDTO("cliente@example.invalid"),
                "192.0.2.23");
    }

    // CP-HTTP-21. CSRF protege también las operaciones públicas de recuperación.
    @Test void exigirCsrfParaRecuperacion() throws Exception {
        mockMvc.perform(post("/api/usuarios/recuperacion").contentType(MediaType.APPLICATION_JSON)
                .content("{\"correo\":\"cliente@example.invalid\"}")).andExpect(status().isForbidden());
        verifyNoInteractions(solicitudes);
    }

    // Contrasta permisos con sesiones reales y comprueba CSRF antes de llegar a los servicios.
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"ADMINISTRADOR", "VENDEDOR", "CLIENTE"})
    void protegeCatalogoPromocionesEInventario(String rol) throws Exception {
        var sesion = sesionRol(rol);
        boolean administra = rol.equals("ADMINISTRADOR");
        for (var ruta : java.util.List.of("/api/admin/catalogo/categorias", "/api/admin/catalogo/productos",
                "/api/admin/promociones", "/api/inventario/movimientos")) {
            mockMvc.perform(get(ruta).session(sesion.sesion())).andExpect(administra ? status().isOk() : status().isForbidden());
            mockMvc.perform(post(ruta).session(sesion.sesion())).andExpect(status().isForbidden());
            if (!administra) mockMvc.perform(post(ruta).session(sesion.sesion()).header("X-CSRF-TOKEN", sesion.token()))
                    .andExpect(status().isForbidden());
        }
        for (var ruta : java.util.List.of("existencias", "agotados", "bajo")) {
            mockMvc.perform(get("/api/inventario/" + ruta).session(sesion.sesion()))
                    .andExpect(rol.equals("CLIENTE") ? status().isForbidden() : status().isOk());
        }
    }

    @Test
    void permiteOfertasPublicasYProtegeLaEscrituraDeExistencias() throws Exception {
        mockMvc.perform(get("/api/promociones")).andExpect(status().isOk());
mockMvc.perform(get("/api/inventario/existencias")).andExpect(status().isForbidden());
        var admin = sesionRol("ADMINISTRADOR");
        mockMvc.perform(put("/api/admin/catalogo/productos/2").session(admin.sesion())
                .header("X-CSRF-TOKEN", admin.token()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"cantidadDisponible\":20}")).andExpect(status().isBadRequest());
        verify(catalogo, never()).editar(any(),any());
    }

    // RF-15. La cadena real exige sesión de cliente y CSRF antes de toda mutación.
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"CLIENTE", "ADMINISTRADOR", "VENDEDOR"})
    void comprobantesRespetanRolesSesionYCsrf(String rol) throws Exception {
        var sesion = sesionRol(rol);
        String raiz = "/api/comprobantes";
        when(descargaComprobante.descargar(7L)).thenReturn(
            new com.panclick.ventas.dto.DatosComprobante.Descarga("PC7.pdf", new byte[]{1}));
        for (String ruta : java.util.List.of(raiz, raiz + "/7", raiz + "/7/pdf")) {
            mockMvc.perform(get(ruta)).andExpect(status().isForbidden());
            mockMvc.perform(get(ruta).session(sesion.sesion())).andExpect(status().isOk());
        }
        boolean admin = "ADMINISTRADOR".equals(rol);
        mockMvc.perform(get(raiz + "/7/administracion").session(sesion.sesion()))
            .andExpect(admin ? status().isOk() : status().isForbidden());
        mockMvc.perform(post(raiz + "/7/reintentar").session(sesion.sesion())).andExpect(status().isForbidden());
        mockMvc.perform(post(raiz + "/7/reintentar").session(sesion.sesion()).header("X-CSRF-TOKEN", sesion.token()))
            .andExpect(admin ? status().isOk() : status().isForbidden());
        mockMvc.perform(get(raiz + "/7/ruta-desconocida").session(sesion.sesion())).andExpect(status().isForbidden());
    }

    // Solo el cliente autenticado puede modificar su carrito con CSRF válido.
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"CLIENTE", "ADMINISTRADOR", "VENDEDOR"})
    void carritoPermisosYCsrf(String rol) throws Exception {
        mockMvc.perform(get("/api/carrito")).andExpect(status().isForbidden());
        var sesion = sesionRol(rol);
        boolean cliente = "CLIENTE".equals(rol);
        mockMvc.perform(get("/api/carrito").session(sesion.sesion())).andExpect(cliente ? status().isOk() : status().isForbidden());
        String linea = "/api/carrito/productos/9";
        for (var peticion : java.util.List.of(post(linea),put(linea),delete(linea),delete("/api/carrito"))) {
            mockMvc.perform(peticion.session(sesion.sesion())).andExpect(status().isForbidden());
            peticion.header("X-CSRF-TOKEN",sesion.token());
            if (!peticion.buildRequest(contexto.getServletContext()).getMethod().equals("DELETE"))
                peticion.contentType(MediaType.APPLICATION_JSON).content("{\"cantidad\":1}");
            mockMvc.perform(peticion).andExpect(cliente ? status().isOk() : status().isForbidden());
        }
        mockMvc.perform(get("/api/carrito/123").session(sesion.sesion())).andExpect(status().isForbidden());
    }

    // P-16. El JSON conserva los importes como cadenas exactas incluso en el carrito vacío.
    @Test
    void carritoPublicaImportesDecimalesExactos() throws Exception {
        var sesion = sesionRol("CLIENTE");
        var cero = java.math.BigDecimal.ZERO.setScale(2);
        var importes = new com.panclick.carrito.dto.DatosCarrito.Importes(cero, cero, cero,
                java.util.List.of(), java.util.List.of());
        when(carrito.consultar()).thenReturn(new com.panclick.carrito.dto.DatosCarrito.Resumen(java.util.List.of(), importes));
        mockMvc.perform(get("/api/carrito").session(sesion.sesion()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.importes.total").isString())
                .andExpect(jsonPath("$.importes.total").value("0.00"));
    }

    // El contrato rechaza importes y titulares propuestos por el cliente.
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"precio","descuento","total","idUsuario","idCarrito"})
    void carritoRechazaAtributosAjenos(String campo) throws Exception {
        var sesion = sesionRol("CLIENTE");
        mockMvc.perform(post("/api/carrito/productos/9").session(sesion.sesion()).header("X-CSRF-TOKEN",sesion.token())
                .contentType(MediaType.APPLICATION_JSON).content("{\"cantidad\":1,\"" + campo + "\":1}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(carrito);
    }

    // Utiliza el flujo real de login para probar las rutas con cada rol oficial.
    private SesionCsrf sesionRol(String rol) throws Exception {
        when(autenticacionService.autenticar(any())).thenReturn(new UsuarioRespuestaDTO(
                1L, "Cuenta", "Prueba", CORREO, "3000000000", rol, true, true, true, null, null));
        return obtenerCsrf(iniciarSesion(obtenerCsrf(), rol));
    }

    @Test
    void perfilUsaPrincipalYExponeSoloElDto() throws Exception {
        var sesion = sesionRol("CLIENTE");
        when(usuarios.consultarPerfil(1L)).thenReturn(new UsuarioRespuestaDTO(
                1L, "Cuenta", "Prueba", CORREO, "3000000000", "CLIENTE", true, true, true, null, null));
        mockMvc.perform(get("/api/usuarios/mi-perfil").session(sesion.sesion()).param("idUsuario", "9"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.idUsuario").value(1))
                .andExpect(jsonPath("$.hashContrasena").doesNotExist()).andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(jsonPath("$.sesion").doesNotExist());
        verify(usuarios).consultarPerfil(1L);
    }

    @Test
    void perfilPermiteSoloLosTresCamposPersonales() throws Exception {
        var sesion = sesionRol("CLIENTE");
        String campos = "\"nombre\":\"Ana\",\"apellido\":\"Prueba\",\"telefono\":\"3000000000\"";
        for (String campo : java.util.List.of("idUsuario", "rol", "estado", "correo", "correoVerificado",
                "contrasena", "fechaDeCreacion", "autorizaciones")) {
            mockMvc.perform(put("/api/usuarios/mi-perfil").session(sesion.sesion()).header("X-CSRF-TOKEN", sesion.token())
                            .contentType(MediaType.APPLICATION_JSON).content("{" + campos + ",\"" + campo + "\":1}"))
                    .andExpect(status().isBadRequest()).andExpect(content().string(""));
        }
        verifyNoInteractions(usuarios);
        mockMvc.perform(put("/api/usuarios/mi-perfil").session(sesion.sesion()).header("X-CSRF-TOKEN", sesion.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{" + campos + "}"))
                .andExpect(status().isOk());
        verify(usuarios).actualizarPerfil(1L, new ActualizarPerfilDTO("Ana", "Prueba", "3000000000"));
    }

    @Test
    void perfilSinSesionSinCsrfOConJsonInvalido() throws Exception {
        mockMvc.perform(get("/api/usuarios/mi-perfil")).andExpect(status().isForbidden());
        var sesion = sesionRol("CLIENTE");
        mockMvc.perform(put("/api/usuarios/mi-perfil").session(sesion.sesion())).andExpect(status().isForbidden());
        mockMvc.perform(put("/api/usuarios/mi-perfil").session(sesion.sesion()).header("X-CSRF-TOKEN", "incorrecto"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/usuarios/mi-perfil").session(sesion.sesion()).header("X-CSRF-TOKEN", sesion.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest()).andExpect(content().string(""));
        verifyNoInteractions(usuarios);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"CLIENTE", "VENDEDOR"})
    void deniegaConsultarCuentasYPublicarSinRolAdministrativo(String rol) throws Exception {
        var sesion = sesionRol(rol);
        for (String ruta : java.util.List.of("", "/9", "/9/autorizaciones", "/politicas", "/roles")) {
            mockMvc.perform(get("/api/usuarios" + ruta).session(sesion.sesion())).andExpect(status().isForbidden());
        }
        mockMvc.perform(patch("/api/usuarios/politicas/9/publicar").session(sesion.sesion())
                        .header("X-CSRF-TOKEN", sesion.token()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"aprobadaPorPropietario\":true}")).andExpect(status().isForbidden());
        verificarEscriturasPoliticaDenegadas(sesion);
        verifyNoInteractions(usuarios, politicas, autorizaciones);
    }

    // Proporciona CSRF válido para aislar el rechazo por sesión o rol.
    private void verificarEscriturasPoliticaDenegadas(SesionCsrf sesion) throws Exception {
        mockMvc.perform(put("/api/usuarios/politicas/9").session(sesion.sesion())
                .header("X-CSRF-TOKEN", sesion.token()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"titulo\":\"Editado\",\"contenido\":\"Ficticio\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/usuarios/politicas/9/sustituir/10").session(sesion.sesion())
                .header("X-CSRF-TOKEN", sesion.token()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"aprobadaPorPropietario\":true}")).andExpect(status().isForbidden());
    }

    @Test
    void deniegaEscriturasPoliticaSinAutenticacion() throws Exception {
        verificarEscriturasPoliticaDenegadas(obtenerCsrf());
        verifyNoInteractions(politicas);
    }

    @Test
    void permiteEditarSoloTituloYContenidoConCsrf() throws Exception {
        var sesion = sesionRol("ADMINISTRADOR");
        String ruta = "/api/usuarios/politicas/9";
        mockMvc.perform(put(ruta).session(sesion.sesion())).andExpect(status().isForbidden());
        for (String cuerpo : java.util.List.of(
                "{\"titulo\":\"Editado\",\"contenido\":\"Ficticio\",\"version\":\"OTRA\"}",
                "{\"titulo\":\"Editado\",\"contenido\":\" \"}",
                "{\"titulo\":\" \",\"contenido\":\"Ficticio\"}")) {
            mockMvc.perform(put(ruta).session(sesion.sesion()).header("X-CSRF-TOKEN", sesion.token())
                    .contentType(MediaType.APPLICATION_JSON).content(cuerpo)).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(politicas);
        mockMvc.perform(put(ruta).session(sesion.sesion()).header("X-CSRF-TOKEN", sesion.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"titulo\":\"Editado\",\"contenido\":\"Ficticio\"}")).andExpect(status().isOk());
        verify(politicas).editar(9L, new com.panclick.usuarios.dto.EditarPoliticaDTO("Editado", "Ficticio"));
    }

    @Test
    void permiteSustituirConAprobacionYCsrf() throws Exception {
        var sesion = sesionRol("ADMINISTRADOR");
        String ruta = "/api/usuarios/politicas/9/sustituir/10";
        mockMvc.perform(patch(ruta).session(sesion.sesion())).andExpect(status().isForbidden());
        mockMvc.perform(patch(ruta).session(sesion.sesion()).header("X-CSRF-TOKEN", sesion.token())
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
        mockMvc.perform(patch(ruta).session(sesion.sesion()).header("X-CSRF-TOKEN", sesion.token())
                .contentType(MediaType.APPLICATION_JSON).content("{\"aprobadaPorPropietario\":true,\"tipoCambio\":1}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(politicas);
        mockMvc.perform(patch(ruta).session(sesion.sesion()).header("X-CSRF-TOKEN", sesion.token())
                .contentType(MediaType.APPLICATION_JSON).content("{\"aprobadaPorPropietario\":true,\"tipoCambio\":\"EDITORIAL\"}"))
                .andExpect(status().isOk());
        verify(politicas).sustituir(9L, 10L, new PublicarPoliticaDTO(true, null, null, com.panclick.usuarios.model.TipoCambioPolitica.EDITORIAL));
    }

    // Mientras el perfil carezca de un contrato de imagen, la entrada se rechaza antes de escribir.
    @Test
    void perfilRechazaImagenFueraDelContratoActual() throws Exception {
        var sesion = sesionRol("CLIENTE");
        mockMvc.perform(put("/api/usuarios/mi-perfil").session(sesion.sesion())
                .header("X-CSRF-TOKEN", sesion.token()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"nombre":"Ana","apellido":"Prueba","telefono":"3000000000",
                         "imagenUrl":"https://example.invalid/avatar.png"}
                        """))
                .andExpect(status().isBadRequest()).andExpect(content().string(""));
        verifyNoInteractions(usuarios);
    }

    @Test
    void administradorPuedeConsultarYPublicarSoloConAprobacion() throws Exception {
        var sesion = sesionRol("ADMINISTRADOR");
        mockMvc.perform(get("/api/usuarios").session(sesion.sesion()).param("pagina","2")).andExpect(status().isOk());
        verify(usuarios).listarUsuarios(1L, 2, 20);
        mockMvc.perform(get("/api/usuarios/0").session(sesion.sesion())).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/usuarios/9").session(sesion.sesion())).andExpect(status().isOk());
        verify(usuarios).consultarCuenta(1L, 9L);
        mockMvc.perform(patch("/api/usuarios/politicas/9/publicar").session(sesion.sesion())
                .header("X-CSRF-TOKEN", sesion.token()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/usuarios/politicas/9/publicar").session(sesion.sesion())
                .header("X-CSRF-TOKEN", sesion.token()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"aprobadaPorPropietario\":true}")).andExpect(status().isOk());
        verify(politicas).publicar(9L, new PublicarPoliticaDTO(true, null, null));
    }

    @Test
    void autorizacionRequiereAceptacionExpresaYActorDeSesion() throws Exception {
        var sesion = sesionRol("VENDEDOR");
        mockMvc.perform(post("/api/usuarios/mis-autorizaciones").session(sesion.sesion()).header("X-CSRF-TOKEN", sesion.token())
                .contentType(MediaType.APPLICATION_JSON).content("{\"idPolitica\":4}")).andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/usuarios/mis-autorizaciones").session(sesion.sesion()).header("X-CSRF-TOKEN", sesion.token())
                .contentType(MediaType.APPLICATION_JSON).content("{\"idPolitica\":4,\"autorizaTratamientoDatos\":true}"))
                .andExpect(status().isCreated());
        verify(autorizaciones).actualizarAutorizacion(1L, 4L, true);
        mockMvc.perform(patch("/api/usuarios/autorizaciones/3/revocar").session(sesion.sesion()).header("X-CSRF-TOKEN", sesion.token())
                .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Solicitud ficticia\"}"))
                .andExpect(status().isNoContent());
        verify(autorizaciones).revocarAutorizacion(3L, 1L, "Solicitud ficticia");
    }

    @Test
    void unaSesionVencidaNoConsultaElPerfil() throws Exception {
        var sesion = sesionRol("CLIENTE");
        reloj.avanzar(Duration.ofHours(24));
        mockMvc.perform(get("/api/usuarios/mi-perfil").session(sesion.sesion())).andExpect(status().isUnauthorized());
        assertTrue(sesion.sesion().isInvalid());
        verifyNoInteractions(usuarios);
    }

    @Test
    void sesionRevocadaNoRecuperaElHistorial() throws Exception {
        var sesion = sesionRol("CLIENTE");
        var registro = contexto.getBean(RegistroSesiones.class);
        org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
        try {
            registro.revocarAlConfirmar(1L);
            org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations()
                    .forEach(org.springframework.transaction.support.TransactionSynchronization::afterCommit);
        } finally {
            org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization();
        }
        assertTrue(sesion.sesion().isInvalid());
        mockMvc.perform(get("/api/usuarios/mis-autorizaciones").cookie(new jakarta.servlet.http.Cookie("JSESSIONID",
                sesion.sesion().getId()))).andExpect(status().isForbidden());
        verifyNoInteractions(autorizaciones);
    }

    @Test
    void registroNuevoYDuplicadoDevuelvenElMismoAcuse() throws Exception {
        var csrf = obtenerCsrf();
        String clave = java.util.UUID.randomUUID().toString();
        String datos = """
                {"nombre":"Cuenta","apellido":"Prueba","correo":"registro@example.invalid","telefono":"3000000000",
                 "contrasena":"%s","confirmarContrasena":"%s","declaraMayoriaDeEdad":true,
                 "autorizaTratamientoDatos":true,"idPolitica":2}
                """.formatted(clave, clave);
        var respuesta = new UsuarioRespuestaDTO(1L, "Cuenta", "Prueba", "registro@example.invalid", "3000000000",
                "CLIENTE", true, false, true, null, null);
        var resultado = new UsuarioService.ResultadoRegistro(respuesta, java.util.UUID.randomUUID().toString());
        when(usuarios.registrarUsuario(any())).thenReturn(resultado).thenThrow(new UsuarioService.CorreoRegistradoException());
        for (int intento = 0; intento < 2; intento++) {
            mockMvc.perform(post("/api/usuarios/registro").session(csrf.sesion()).header("X-CSRF-TOKEN", csrf.token())
                            .contentType(MediaType.APPLICATION_JSON).content(datos))
                    .andExpect(status().isAccepted()).andExpect(content().string(""));
        }
        verify(entrega, times(1)).entregar(eq(respuesta.correo()), eq(EntregaCorreo.Motivo.VERIFICACION), anyString());
    }

    @Test
    void borradorRetiroYErroresAdministrativosSinDetallesInternos() throws Exception {
        var sesion = sesionRol("ADMINISTRADOR");
        mockMvc.perform(post("/api/usuarios/politicas").session(sesion.sesion()).header("X-CSRF-TOKEN", sesion.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":\"E06\",\"titulo\":\"Prueba\",\"contenido\":\" \"}"))
                .andExpect(status().isBadRequest()).andExpect(content().string(""));
        mockMvc.perform(post("/api/usuarios/politicas").session(sesion.sesion()).header("X-CSRF-TOKEN", sesion.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":\"E06\",\"titulo\":\"Prueba\",\"contenido\":\"Ficticio\"}"))
                .andExpect(status().isCreated());
        verify(politicas).crearBorrador(new com.panclick.usuarios.dto.BorradorPoliticaDTO("E06","Prueba","Ficticio"));
        when(politicas.consultarPorId(99L)).thenThrow(new com.panclick.usuarios.service.RecursoNoEncontradoException("Detalle interno"));
        mockMvc.perform(get("/api/usuarios/politicas/99").session(sesion.sesion()))
                .andExpect(status().isNotFound()).andExpect(content().string(""));
        when(politicas.retirar(12L)).thenReturn(null).thenThrow(new com.panclick.usuarios.service.ConflictoPrivacidadException("Detalle interno"));
        mockMvc.perform(patch("/api/usuarios/politicas/12/retirar").session(sesion.sesion()).header("X-CSRF-TOKEN", sesion.token()))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/usuarios/politicas/12/retirar").session(sesion.sesion()).header("X-CSRF-TOKEN", sesion.token()))
                .andExpect(status().isConflict()).andExpect(content().string(""));
    }

    // CP-HTTP-22. Una sesión cliente y su token CSRF no conceden permisos administrativos.
    @Test void denegarCambioRolACliente() throws Exception {
        var csrf = obtenerCsrf(iniciarSesion(obtenerCsrf()));
        mockMvc.perform(patch("/api/usuarios/2/rol").session(csrf.sesion())
                .header("X-CSRF-TOKEN", csrf.token()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"idRol\":1}")).andExpect(status().isForbidden());
        verifyNoInteractions(usuarios);
    }
}
