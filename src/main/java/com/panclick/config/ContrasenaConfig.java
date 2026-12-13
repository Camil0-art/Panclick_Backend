// Paquete de configuraciones generales de Panclick.
package com.panclick.config;

// Anotaciones para definir configuraciones y componentes de Spring.
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Importa las herramientas para generar y verificar hashes de contraseñas.
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

// Identifica la clase como una configuración de Spring.
@Configuration
public class ContrasenaConfig {

    // @Bean: permite que Spring gestione y reutilice el PasswordEncoder.
    @Bean
    public PasswordEncoder passwordEncoder() {

        // Configura BCrypt con un factor de coste de 12.
        return new BCryptPasswordEncoder(12);
    }
}