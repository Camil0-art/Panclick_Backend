package com.panclick.catalogo.service;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

// Comprueba los límites de texto, moneda, URL y cantidades de los contratos comerciales.
class CatalogoComercialTest {
    @ParameterizedTest
    @ValueSource(strings={"javascript:alert(1)", "//externo.test/img", "../foto.png", "img/%2e%2e/a", "https://externo.test/a"})
    void rechazaOrigenNoAutorizado(String ruta) {
        assertThrows(IllegalArgumentException.class, () -> ReglasCatalogo.imagen(ruta));
    }

    @Test
    void normalizaTextoYConservaImagenLocal() {
        assertEquals("Pan", ReglasCatalogo.texto(" Pan ", 2, 80));
        assertEquals("img/productos/pan.png", ReglasCatalogo.imagen("img/productos/pan.png"));
        assertNull(ReglasCatalogo.imagen(null));
        assertThrows(IllegalArgumentException.class, () -> ReglasCatalogo.texto(" ", 2, 80));
        assertThrows(IllegalArgumentException.class, () -> ReglasCatalogo.texto("a".repeat(256), 0, 255));
    }

    @ParameterizedTest
    @ValueSource(strings={"0","-1","1.1","10000000000000"})
    void exigePesosEnterosPositivos(String valor) {
        assertThrows(IllegalArgumentException.class, () -> ReglasCatalogo.precio(new BigDecimal(valor)));
    }
}
