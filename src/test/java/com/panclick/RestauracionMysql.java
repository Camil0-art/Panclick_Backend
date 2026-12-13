package com.panclick;

import java.sql.DriverManager;
import java.sql.SQLException;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

// Verifica el destino efectivo antes de inicializar JPA. Los errores sólo incluyen códigos técnicos.
public class RestauracionMysql implements ApplicationContextInitializer<ConfigurableApplicationContext> {
    @Override
    public void initialize(ConfigurableApplicationContext contexto) {
        var entorno = contexto.getEnvironment();
        String url = entorno.getRequiredProperty("spring.datasource.url");
        String esquema = "panclick_pruebas_restauracion";
        if (!("jdbc:mysql://localhost:3306/" + esquema).equals(url)
                || !"validate".equals(entorno.getRequiredProperty("spring.jpa.hibernate.ddl-auto"))) {
            throw new IllegalStateException("Las pruebas requieren la restauración local con ddl-auto=validate");
        }
        try (var conexion = DriverManager.getConnection(url, entorno.getRequiredProperty("spring.datasource.username"),
                entorno.getRequiredProperty("spring.datasource.password")); var consulta = conexion.createStatement();
                var resultado = consulta.executeQuery("SELECT DATABASE()")) {
            if (!resultado.next() || !esquema.equals(resultado.getString(1))) {
                throw new IllegalStateException("El esquema activo no corresponde a la restauración");
            }
        } catch (SQLException fallo) {
            throw new IllegalStateException("Restauración inaccesible. SQLState " + fallo.getSQLState()
                    + ", código MySQL " + fallo.getErrorCode());
        }
    }
}
