package com.panclick;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// Carga el contexto completo y valida las entidades exclusivamente contra la restauración.
@SpringBootTest(properties = "spring.datasource.url=jdbc:mysql://localhost:3306/panclick_pruebas_restauracion")
@org.springframework.test.context.ContextConfiguration(initializers = RestauracionMysql.class)
class PanclickApplicationTests {
    // CP-BD-01. La creación del contexto exige conectividad, mapeos y servicios válidos.
    @Test
    void contextLoads() {}
}
