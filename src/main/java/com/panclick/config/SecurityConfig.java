package com.panclick.config;

import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.time.Clock;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;

import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;

import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;

import org.springframework.security.web.context.DelegatingSecurityContextRepository;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.context.SecurityContextRepository;

import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;

import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

import com.panclick.security.ControlSesionFilter;
import com.panclick.security.ManejadorCsrf;
import com.panclick.security.ProveedorAutenticacion;

// Configuración central de seguridad de Panclick.
// Define la autenticación, sesiones, protección CSRF
// y permisos de acceso a los endpoints del sistema.
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    // RECUPERACIÓN DE CONTRASEÑA

    // Desacopla la respuesta pública del tiempo empleado
    // por MySQL y el canal de correo.
    @Bean
    public ThreadPoolTaskExecutor tareasRecuperacion() {

        var tareas = new ThreadPoolTaskExecutor();

        tareas.setCorePoolSize(2);
        tareas.setMaxPoolSize(2);
        tareas.setQueueCapacity(100);
        tareas.setThreadNamePrefix("recuperacion-");

        return tareas;
    }

    // AUTENTICACIÓN

    // Configura el proveedor encargado de autenticar usuarios.
    @Bean
    public AuthenticationManager authenticationManager(
            ProveedorAutenticacion proveedorAutenticacion) {

        return new ProviderManager(
            proveedorAutenticacion
        );
    }

    // RELOJ DEL SISTEMA

    // Proporciona el reloj utilizado por los servicios
    // de seguridad y las operaciones comerciales.
    @Bean
    public Clock relojSeguridad() {

        return Clock.systemUTC();
    }

    // CONTEXTO DE SEGURIDAD

    // Conserva el contexto de seguridad entre peticiones HTTP.
    @Bean
    public SecurityContextRepository securityContextRepository() {

        return new DelegatingSecurityContextRepository(
            new RequestAttributeSecurityContextRepository(),
            new HttpSessionSecurityContextRepository()
        );
    }

    // PROTECCIÓN CSRF

    // Almacena los tokens CSRF dentro de la sesión HTTP.
    @Bean
    public CsrfTokenRepository csrfTokenRepository() {

        HttpSessionCsrfTokenRepository repositorio =
            new HttpSessionCsrfTokenRepository();

        repositorio.setHeaderName("X-CSRF-TOKEN");

        repositorio.setParameterName("_csrf");

        return repositorio;
    }

    // Protege la representación del token CSRF.
    @Bean
    public XorCsrfTokenRequestAttributeHandler
            csrfTokenRequestHandler() {

        return new XorCsrfTokenRequestAttributeHandler();
    }

    // Gestiona los errores de acceso y protección CSRF.
    @Bean
    public ManejadorCsrf manejadorCsrf() {

        return new ManejadorCsrf();
    }

    // AUTENTICACIÓN Y SESIONES

    // Configura las acciones realizadas después
    // de autenticar correctamente al usuario.
    @Bean
    public SessionAuthenticationStrategy
            sessionAuthenticationStrategy(
                Clock relojSeguridad,
                CsrfTokenRepository csrfTokenRepository,
                XorCsrfTokenRequestAttributeHandler
                    csrfTokenRequestHandler) {

        // Evita ataques de fijación de sesión.
        ChangeSessionIdAuthenticationStrategy estrategiaSesion =
            new ChangeSessionIdAuthenticationStrategy();

        // Renueva la protección CSRF después
        // de autenticar al usuario.
        CsrfAuthenticationStrategy estrategiaCsrf =
            new CsrfAuthenticationStrategy(
                csrfTokenRepository
            );

        estrategiaCsrf.setRequestHandler(
            csrfTokenRequestHandler
        );

        return (authentication, request, response) -> {

            // Renueva el identificador de una sesión existente.
            estrategiaSesion.onAuthentication(
                authentication,
                request,
                response
            );

            // Registra el momento de inicio de la sesión.
            request.getSession(true).setAttribute(
                ControlSesionFilter.ATRIBUTO_INICIO_SESION,
                relojSeguridad.instant()
            );

            // Invalida el token CSRF utilizado
            // antes de autenticar al usuario.
            estrategiaCsrf.onAuthentication(
                authentication,
                request,
                response
            );
        };
    }

    // CADENA DE FILTROS DE SEGURIDAD

    // Configura las reglas de seguridad aplicadas
    // a las peticiones HTTP recibidas por Panclick.
    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            AuthenticationManager authenticationManager,
            SecurityContextRepository securityContextRepository,
            SessionAuthenticationStrategy sessionAuthenticationStrategy,
            CsrfTokenRepository csrfTokenRepository,
            XorCsrfTokenRequestAttributeHandler csrfTokenRequestHandler,
            ManejadorCsrf manejadorCsrf,
            Clock relojSeguridad,
            @Value("${panclick.seguridad.sesion.duracion-maxima:24h}")
            Duration duracionMaxima) throws Exception {

        // Controla el tiempo máximo permitido para una sesión.
        ControlSesionFilter controlSesionFilter =
            new ControlSesionFilter(
                duracionMaxima,
                relojSeguridad
            );

        http

            // PROVEEDOR DE AUTENTICACIÓN

            .authenticationManager(
                authenticationManager
            )

            // CONTEXTO DE SEGURIDAD

            .securityContext(context -> context
                .securityContextRepository(
                    securityContextRepository
                )
                .requireExplicitSave(true)
            )

            // ADMINISTRACIÓN DE SESIONES

            .sessionManagement(session -> session
                .sessionCreationPolicy(
                    SessionCreationPolicy.IF_REQUIRED
                )
                .sessionAuthenticationStrategy(
                    sessionAuthenticationStrategy
                )
            )

            // Verifica la duración máxima de las sesiones.
            .addFilterAfter(
                controlSesionFilter,
                SecurityContextHolderFilter.class
            )

            // Mantiene activa la protección CSRF.
            .csrf(csrf -> csrf
                .csrfTokenRepository(
                    csrfTokenRepository
                )
                .csrfTokenRequestHandler(
                    csrfTokenRequestHandler
                )
            )

            // MANEJO DE ERRORES DE SEGURIDAD

            .exceptionHandling(exception -> exception

                // Responde 401 al consultar una sesión
                // sin autenticación.
                .defaultAuthenticationEntryPointFor(
                    new HttpStatusEntryPoint(
                        HttpStatus.UNAUTHORIZED
                    ),
                    PathPatternRequestMatcher.withDefaults()
                        .matcher(
                            "/api/autenticacion/sesion"
                        )
                )

                // Responde 401 al intentar cerrar
                // una sesión sin autenticación.
                .defaultAuthenticationEntryPointFor(
                    new HttpStatusEntryPoint(
                        HttpStatus.UNAUTHORIZED
                    ),
                    PathPatternRequestMatcher.withDefaults()
                        .matcher(
                            "/api/autenticacion/cerrar-sesion"
                        )
                )

                // Conserva la respuesta 403 para
                // las demás rutas restringidas.
                .defaultAuthenticationEntryPointFor(
                    new HttpStatusEntryPoint(
                        HttpStatus.FORBIDDEN
                    ),
                    request -> true
                )

                // Gestiona errores de acceso y protección CSRF.
                .accessDeniedHandler(manejadorCsrf)
            )

            // REGLAS DE AUTORIZACIÓN

            .authorizeHttpRequests(auth -> auth

                // CATÁLOGO PÚBLICO

                // Permite consultar categorías y productos
                // sin necesidad de iniciar sesión.
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/categorias",
                    "/api/productos",
                    "/api/productos/buscar"
                )
                .permitAll()

                // TOKEN CSRF

                .requestMatchers(
                    HttpMethod.GET,
                    "/api/autenticacion/csrf"
                )
                .permitAll()

                // AUTENTICACIÓN Y REGISTRO

                .requestMatchers(
                    HttpMethod.POST,
                    "/api/autenticacion/iniciar-sesion",
                    "/api/usuarios/registro",
                    "/api/usuarios/verificar-correo",
                    "/api/usuarios/recuperacion",
                    "/api/usuarios/restablecer-contrasena"
                )
                .permitAll()

                // Consulta de la sesión actual.
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/autenticacion/sesion"
                )
                .authenticated()

                // Cierre de sesión.
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/autenticacion/cerrar-sesion"
                )
                .authenticated()

                // CREDENCIALES DEL USUARIO

                // Solamente el titular autenticado
                // puede modificar sus credenciales.
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/usuarios/mi-contrasena",
                    "/api/usuarios/mi-correo"
                )
                .authenticated()

                // ADMINISTRACIÓN DE USUARIOS

                .requestMatchers(
                    HttpMethod.PATCH,
                    "/api/usuarios/*/rol",
                    "/api/usuarios/*/estado"
                )
                .hasRole("ADMINISTRADOR")

                // POLÍTICA DE PRIVACIDAD PÚBLICA

                .requestMatchers(
                    HttpMethod.GET,
                    "/api/usuarios/politica-vigente"
                )
                .permitAll()

                // PERFIL Y AUTORIZACIONES PROPIAS

                .requestMatchers(
                    HttpMethod.GET,
                    "/api/usuarios/mi-perfil",
                    "/api/usuarios/mis-autorizaciones"
                )
                .authenticated()

                .requestMatchers(
                    HttpMethod.PUT,
                    "/api/usuarios/mi-perfil"
                )
                .authenticated()

                .requestMatchers(
                    HttpMethod.POST,
                    "/api/usuarios/mis-autorizaciones"
                )
                .authenticated()

                .requestMatchers(
                    HttpMethod.PATCH,
                    "/api/usuarios/autorizaciones/{id:[0-9]+}/revocar"
                )
                .authenticated()

                // CONSULTAS ADMINISTRATIVAS DE USUARIOS

                .requestMatchers(
                    HttpMethod.GET,
                    "/api/usuarios",
                    "/api/usuarios/roles",
                    "/api/usuarios/{id:[0-9]+}",
                    "/api/usuarios/{id:[0-9]+}/autorizaciones",
                    "/api/usuarios/politicas",
                    "/api/usuarios/politicas/{id:[0-9]+}"
                )
                .hasRole("ADMINISTRADOR")

                // ADMINISTRACIÓN DE POLÍTICAS DE PRIVACIDAD

                .requestMatchers(
                    HttpMethod.POST,
                    "/api/usuarios/politicas"
                )
                .hasRole("ADMINISTRADOR")

                .requestMatchers(
                    HttpMethod.PUT,
                    "/api/usuarios/politicas/{id:[0-9]+}"
                )
                .hasRole("ADMINISTRADOR")

                .requestMatchers(
                    HttpMethod.PATCH,
                    "/api/usuarios/politicas/{id:[0-9]+}/publicar",
                    "/api/usuarios/politicas/{id:[0-9]+}/sustituir/{idNueva:[0-9]+}",
                    "/api/usuarios/politicas/{id:[0-9]+}/retirar"
                )
                .hasRole("ADMINISTRADOR")

                // CARRITO DE COMPRAS

                // El cliente solamente puede gestionar
                // su propio carrito mediante la sesión.
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/carrito"
                )
                .hasRole("CLIENTE")

                .requestMatchers(
                    HttpMethod.POST,
                    "/api/carrito/productos/{id:[0-9]+}"
                )
                .hasRole("CLIENTE")

                .requestMatchers(
                    HttpMethod.PUT,
                    "/api/carrito/productos/{id:[0-9]+}"
                )
                .hasRole("CLIENTE")

                .requestMatchers(
                    HttpMethod.DELETE,
                    "/api/carrito",
                    "/api/carrito/productos/{id:[0-9]+}"
                )
                .hasRole("CLIENTE")

                // PROMOCIONES PÚBLICAS

                .requestMatchers(
                    HttpMethod.GET,
                    "/api/promociones"
                )
                .permitAll()

                // CONSULTAS DE INVENTARIO

                // El administrador y vendedor pueden
                // consultar existencias y alertas.
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/inventario/existencias",
                    "/api/inventario/bajo",
                    "/api/inventario/agotados"
                )
                .hasAnyRole(
                    "ADMINISTRADOR",
                    "VENDEDOR"
                )

                // ADMINISTRACIÓN DEL CATÁLOGO

                .requestMatchers(
                    HttpMethod.GET,
                    "/api/admin/catalogo/categorias",
                    "/api/admin/catalogo/productos",
                    "/api/admin/promociones",
                    "/api/inventario/movimientos"
                )
                .hasRole("ADMINISTRADOR")

                .requestMatchers(
                    HttpMethod.POST,
                    "/api/admin/catalogo/categorias",
                    "/api/admin/catalogo/productos",
                    "/api/admin/promociones",
                    "/api/inventario/movimientos"
                )
                .hasRole("ADMINISTRADOR")

                .requestMatchers(
                    HttpMethod.PUT,
                    "/api/admin/catalogo/categorias/{id:[0-9]+}",
                    "/api/admin/catalogo/productos/{id:[0-9]+}",
                    "/api/admin/promociones/{id:[0-9]+}"
                )
                .hasRole("ADMINISTRADOR")

                // CONSULTAS PÚBLICAS DE ENTREGA

                // Permite consultar las modalidades,
                // horarios y disponibilidad de franjas.
                // No permite reservar cupos ni crear pedidos.
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/entregas/modalidades",
                    "/api/entregas/horarios",
                    "/api/entregas/franjas"
                )
                .permitAll()

                // COTIZACIÓN Y CONFIRMACIÓN DE PEDIDOS

                // Solamente los clientes autenticados
                // pueden cotizar y confirmar su carrito.
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/pedidos/cotizaciones",
                    "/api/pedidos"
                )
                .hasRole("CLIENTE")

                // CONSULTAS DE PEDIDOS

                // Los tres roles pueden consultar pedidos.
                // El servicio verifica la propiedad
                // y las restricciones correspondientes.
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/pedidos",
                    "/api/pedidos/{idPedido:[0-9]+}",
                    "/api/pedidos/{idPedido:[0-9]+}/historial"
                )
                .hasAnyRole(
                    "CLIENTE",
                    "VENDEDOR",
                    "ADMINISTRADOR"
                )

                // Operaciones comerciales. Los servicios vuelven a verificar rol y propiedad.
                .requestMatchers(HttpMethod.GET,
                    "/api/metodos-pago",
                    "/api/pedidos/{id:[0-9]+}/pagos",
                    "/api/pedidos/{id:[0-9]+}/devoluciones",
                    "/api/comprobantes",
                    "/api/comprobantes/{id:[0-9]+}",
                    "/api/comprobantes/{id:[0-9]+}/pdf")
                .hasAnyRole("ADMINISTRADOR", "VENDEDOR", "CLIENTE")

                .requestMatchers(HttpMethod.GET,
                    "/api/ventas",
                    "/api/ventas/{id:[0-9]+}",
                    "/api/ventas/{id:[0-9]+}/historial",
                    "/api/ventas/{id:[0-9]+}/devoluciones",
                    "/api/pedidos/{id:[0-9]+}/incidencias")
                .hasAnyRole("ADMINISTRADOR", "VENDEDOR")

                .requestMatchers(HttpMethod.POST,
                    "/api/pedidos/{id:[0-9]+}/transiciones",
                    "/api/ventas/presenciales",
                    "/api/ventas/presenciales/cotizaciones",
                    "/api/pedidos/{id:[0-9]+}/pagos",
                    "/api/pedidos/{id:[0-9]+}/pagos/{pago:[0-9]+}/confirmacion",
                    "/api/pedidos/{id:[0-9]+}/devoluciones",
                    "/api/pedidos/{id:[0-9]+}/devoluciones/{dev:[0-9]+}/confirmacion",
                    "/api/pedidos/{id:[0-9]+}/incidencias",
                    "/api/pedidos/{id:[0-9]+}/incidencias/{inc:[0-9]+}/revision",
                    "/api/ventas/{id:[0-9]+}/devoluciones/{dev:[0-9]+}/confirmacion")
                .hasAnyRole("ADMINISTRADOR", "VENDEDOR")

                .requestMatchers(HttpMethod.GET,
                    "/api/comprobantes/{id:[0-9]+}/administracion",
                    "/api/admin/incidencias-pago",
                    "/api/admin/metodos-pago",
                    "/api/admin/metodos-pago/{id:[0-9]+}",
                    "/api/admin/configuracion/horarios",
                    "/api/admin/configuracion/modalidades",
                    "/api/admin/configuracion/franjas",
                    "/api/admin/configuracion/cierres",
                    "/api/admin/configuracion/tributarias",
                    "/api/admin/configuracion/tributarias/{id:[0-9]+}")
                .hasRole("ADMINISTRADOR")

                .requestMatchers(HttpMethod.POST,
                    "/api/pedidos/{id:[0-9]+}/pagos/{pago:[0-9]+}/confirmacion-sin-referencia",
                    "/api/comprobantes/{id:[0-9]+}/reintentar",
                    "/api/admin/ventas/{id:[0-9]+}/anulacion",
                    "/api/pedidos/{id:[0-9]+}/incidencias/{inc:[0-9]+}/resolucion",
                    "/api/admin/metodos-pago",
                    "/api/admin/configuracion/franjas",
                    "/api/admin/configuracion/cierres",
                    "/api/admin/configuracion/tributarias")
                .hasRole("ADMINISTRADOR")

                .requestMatchers(HttpMethod.PUT,
                    "/api/admin/metodos-pago/{id:[0-9]+}",
                    "/api/admin/configuracion/horarios/{id:[0-9]+}",
                    "/api/admin/configuracion/modalidades/{modalidad:RECOGIDA|DOMICILIO}",
                    "/api/admin/configuracion/franjas/{id:[0-9]+}",
                    "/api/admin/configuracion/cierres/{id:[0-9]+}")
                .hasRole("ADMINISTRADOR")

                .requestMatchers(HttpMethod.PATCH,
                    "/api/admin/metodos-pago/{id:[0-9]+}/estado",
                    "/api/admin/configuracion/tributarias/{id:[0-9]+}/activacion")
                .hasRole("ADMINISTRADOR")

                .requestMatchers(HttpMethod.POST, "/api/pedidos/{id:[0-9]+}/cancelacion")
                .hasAnyRole("CLIENTE", "VENDEDOR", "ADMINISTRADOR")

                // CONTACTO PÚBLICO

                // Permite preparar mensajes de contacto
                // a visitantes y usuarios autenticados.
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/contacto/whatsapp"
                )
                .permitAll()

                // DENEGACIÓN PREDETERMINADA

                // REPORTES ADMINISTRATIVOS

                // Solamente el administrador puede consultar
                // y descargar los reportes comerciales.
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/admin/reportes",
                    "/api/admin/reportes/descarga"
                )
                .hasRole("ADMINISTRADOR")

                // MODIFICACIONES DE PEDIDOS

                // Los tres roles pueden solicitar una
                // cotización para modificar un pedido.
                // El servicio verifica la propiedad,
                // el estado y los permisos correspondientes.
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/pedidos/{idPedido:[0-9]+}/modificaciones/cotizaciones"
                )
                .hasAnyRole(
                    "CLIENTE",
                    "VENDEDOR",
                    "ADMINISTRADOR"
                )

                // Solamente el cliente puede consultar
                // las propuestas de modificación propias.
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/pedidos/{idPedido:[0-9]+}/modificaciones/cotizaciones"
                )
                .hasRole("CLIENTE")

                // Solamente el cliente titular puede
                // aceptar o rechazar una modificación.
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/pedidos/{idPedido:[0-9]+}/modificaciones/aceptacion",
                    "/api/pedidos/{idPedido:[0-9]+}/modificaciones/rechazo"
                )
                .hasRole("CLIENTE")

                // REAPERTURA DE PEDIDOS

                // Solamente el administrador puede realizar
                // reaperturas excepcionales de pedidos.
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/pedidos/{idPedido:[0-9]+}/reapertura"
                )
                .hasRole("ADMINISTRADOR")
                
                // Impide acceder a rutas que todavía
                // no han sido autorizadas expresamente.
                .anyRequest()
                .denyAll()
            )

            // Evita almacenar solicitudes anteriores.
            .requestCache(cache -> cache.disable())

            // Deshabilita el formulario predeterminado.
            .formLogin(form -> form.disable())

            // Deshabilita la autenticación HTTP Basic.
            .httpBasic(basic -> basic.disable())

            // Utiliza el controlador propio de cierre de sesión.
            .logout(logout -> logout.disable());

        return http.build();
    }
}
