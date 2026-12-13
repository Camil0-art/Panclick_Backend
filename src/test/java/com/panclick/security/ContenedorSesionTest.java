package com.panclick.security;

import java.net.URI;
import java.net.http.*;
import jakarta.servlet.ServletContext;
import jakarta.servlet.SessionTrackingMode;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.support.TransactionOperations;
import com.panclick.config.SecurityConfig;
import com.panclick.usuarios.controller.AutenticacionController;
import com.panclick.usuarios.service.AutenticacionService;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

// Comprueba la configuración efectiva del contenedor embebido en un puerto local temporal.
class ContenedorSesionTest {
    // Esta configuración aislada solo sirve la cadena HTTP de autenticación, sin persistencia.
    @TestConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration(excludeName = "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration")
    @Import({SecurityConfig.class, AutenticacionController.class, GestionSesionesService.class,
            ControlIntentosService.class, ControlIntentosIpService.class, ProveedorAutenticacion.class, RegistroSesiones.class})
    static class AplicacionPrueba {
        // Reemplaza la consulta de credenciales para probar exclusivamente el contenedor.
        @Bean AutenticacionService autenticacion() { return mock(AutenticacionService.class); }
        // Esta petición obtiene CSRF sin abrir transacciones.
        @Bean TransactionOperations transacciones() { return TransactionOperations.withoutTransaction(); }
    }

    // CP-HTTP-23. Tomcat aplica 30 minutos, seguimiento por cookie y atributos en Set-Cookie.
    @Test void verificaCookieYTiempoRealDelContenedor() throws Exception {
        try (var contexto = new SpringApplicationBuilder(AplicacionPrueba.class).web(WebApplicationType.SERVLET)
                .run("--server.port=0", "--server.address=127.0.0.1", "--server.servlet.session.cookie.secure=true")) {
            var servlet = contexto.getBean(ServletContext.class);
            assertEquals(30, servlet.getSessionTimeout());
            assertEquals(java.util.Set.of(SessionTrackingMode.COOKIE), servlet.getEffectiveSessionTrackingModes());
            int puerto = ((WebServerApplicationContext) contexto).getWebServer().getPort();
            var peticion = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + "/api/autenticacion/csrf")).GET().build();
            var respuesta = HttpClient.newHttpClient().send(peticion, HttpResponse.BodyHandlers.discarding());
            assertEquals(200, respuesta.statusCode());
            String cookie = respuesta.headers().firstValue("Set-Cookie").orElseThrow();
            // Las aserciones booleanas evitan imprimir el valor secreto de la cookie.
            assertTrue(cookie.startsWith("JSESSIONID="));
            assertTrue(cookie.contains("HttpOnly"));
            assertTrue(cookie.contains("SameSite=Lax"));
            assertTrue(cookie.contains("Secure"));
            assertTrue(respuesta.headers().firstValue("Cache-Control").orElseThrow().contains("no-store"));
        }
    }
}
