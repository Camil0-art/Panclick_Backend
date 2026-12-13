package com.panclick.catalogo.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

import com.panclick.catalogo.dto.DatosPromocion.Elegible;
import com.panclick.catalogo.dto.DatosPromocion.Oferta;
import com.panclick.catalogo.service.MotorPromociones.Linea;

// Pruebas de las reglas comerciales relacionadas con
// promociones, descuentos, cantidades y vigencias.
class MotorPromocionesTest {

    // DATOS DE PRUEBA

    // El orden comercial se conserva incluso si reservar otro producto permitiría un descuento mayor.
    @ParameterizedTest
    @CsvSource({"2,2,1,2000", "2,2,2,1800", "20,1,1,2000", "20,1,2,1800"})
    void distribuyeSobrantesPorIdentificador(long idSegunda, int prioridadSegunda, long compartido, int esperado) {
        var precio = BigDecimal.valueOf(500);
        var lineas = List.of(new Linea(3L, 1, precio), new Linea(2L, 2, precio), new Linea(1L, 2, precio));
        var primera = oferta(10, 3, 500, 1000, 2L, 1L);
        var segunda = ofertaConPrioridad(idSegunda, prioridadSegunda, 2, 500, 800, 3L, compartido);
        var calculo = MotorPromociones.distribuir(lineas, List.of(segunda, primera));

        assertEquals(esperado, calculo.total().intValueExact());
        var aplicada = calculo.aplicaciones().getFirst();
        assertEquals(10L, aplicada.idPromocion());
        assertEquals(List.of(1L, 2L), aplicada.detalles().stream().map(d -> d.idProducto()).toList());
        assertEquals(List.of(2, 1), aplicada.detalles().stream().map(d -> d.unidades()).toList());
        if (compartido == 1) {
            assertEquals(1, calculo.aplicaciones().size());
            assertEquals(List.of(new Linea(2L, 1, precio), new Linea(3L, 1, precio)), calculo.sobrantes());
        } else {
            assertEquals(2, calculo.aplicaciones().size());
            assertEquals(idSegunda, calculo.aplicaciones().getLast().idPromocion());
            assertTrue(calculo.sobrantes().isEmpty());
        }
    }

    // Crear una promoción ficticia sin utilizar MySQL.

    private static Oferta oferta(
            long id,
            int cantidad,
            int base,
            int fijo,
            Long... ids) {

        return ofertaConPrioridad(id, 1, cantidad, base, fijo, ids);
    }

    private static Oferta ofertaConPrioridad(long id, int prioridad, int cantidad, int base, int fijo, Long... ids) {
        return new Oferta(
                id,
                "Promoción ficticia",
                cantidad,
                BigDecimal.valueOf(base),
                BigDecimal.valueOf(fijo),
                BigDecimal.valueOf(cantidad * base - fijo),
                prioridad,
                Arrays.stream(ids)
                        .map(i -> new Elegible(i, "Pan", true))
                        .toList());
    }

    // CÁLCULOS COMERCIALES

    // Verificar los 31 escenarios monetarios de Panclick.
    // Cada caso comprueba grupos completos y unidades sobrantes.
    @ParameterizedTest
    @CsvSource({

        // Panes grandes: $2.000 individual, 3 por $5.000.
        "1,0,0,2000",
        "2,0,0,4000",
        "3,0,0,5000",
        "4,0,0,7000",
        "5,0,0,9000",
        "6,0,0,10000",
        "7,0,0,12000",
        "8,0,0,14000",
        "9,0,0,15000",
        "10,0,0,17000",

        // Panes pequeños: $500 individual, 3 por $1.000.
        "0,1,0,500",
        "0,2,0,1000",
        "0,3,0,1000",
        "0,4,0,1500",
        "0,5,0,2000",
        "0,6,0,2000",
        "0,7,0,2500",
        "0,8,0,3000",
        "0,9,0,3000",
        "0,10,0,3500",

        // Pan de la abuela: $3.000 individual, 2 por $5.000.
        "0,0,1,3000",
        "0,0,2,5000",
        "0,0,3,8000",
        "0,0,4,10000",
        "0,0,5,13000",
        "0,0,6,15000",

        // Combinaciones de los tres grupos promocionales.
        "3,3,0,6000",
        "4,4,0,8500",
        "6,6,0,12000",
        "3,3,2,11000",
        "4,4,3,16500"
    })
    void cobraGruposCompletosYSobrantes(
            int grandes,
            int pequenos,
            int abuela,
            int esperado) {

        var lineas = new ArrayList<Linea>();

        // Agregar las cantidades de panes grandes.
        if (grandes > 0) {

            lineas.add(new Linea(
                    1L,
                    grandes,
                    BigDecimal.valueOf(2000)));
        }

        // Agregar las cantidades de panes pequeños.
        if (pequenos > 0) {

            lineas.add(new Linea(
                    2L,
                    pequenos,
                    BigDecimal.valueOf(500)));
        }

        // Agregar las cantidades de pan de la abuela.
        if (abuela > 0) {

            lineas.add(new Linea(
                    3L,
                    abuela,
                    BigDecimal.valueOf(3000)));
        }

        // Aplicar las tres promociones comerciales.
        var resultado = MotorPromociones.distribuir(
                lineas,
                List.of(
                        oferta(1, 3, 2000, 5000, 1L),
                        oferta(2, 3, 500, 1000, 2L),
                        oferta(3, 2, 3000, 5000, 3L)));

        // Comprobar que el total coincida con el valor esperado.
        assertEquals(
                esperado,
                resultado.total().intValueExact());
    }

    // DISTRIBUCIÓN DE DESCUENTOS

    // Verificar que las unidades utilizadas por una promoción
    // no puedan ser utilizadas nuevamente por otra.
    @Test
    void reparteElDescuentoSinPerderCentavosNiDuplicarUnidades() {

        var ids = List.of(3L, 2L, 1L);

        var lineas = ids.stream()
                .map(id -> new Linea(
                        id,
                        1,
                        BigDecimal.valueOf(500)))
                .toList();

        var resultado = MotorPromociones.distribuir(
                lineas,
                List.of(
                        oferta(2, 2, 500, 700, 1L, 2L),
                        oferta(1, 3, 500, 1000, 3L, 2L, 1L)));

        // Solo debe aplicarse la primera promoción
        // según el orden de prioridad e identificador.
        assertEquals(
                1,
                resultado.aplicaciones().size());

        // Conservar la distribución monetaria original.
        assertEquals(
                List.of("166.67", "166.67", "166.66"),
                resultado.aplicaciones()
                        .getFirst()
                        .detalles()
                        .stream()
                        .map(d -> d.descuento().toPlainString())
                        .toList());

        // Comprobar que el descuento total sea exacto.
        assertEquals(
                500,
                resultado.aplicaciones()
                        .getFirst()
                        .descuento()
                        .intValueExact());

        // Verificar que el total comercial sea $1.000.
        assertEquals(
                1000,
                resultado.total().intValueExact());

        // No deben quedar unidades sin utilizar.
        assertTrue(resultado.sobrantes().isEmpty());
    }

    // VALIDACIÓN DE VIGENCIAS

    // DC-02: permitir guardar promociones activas
    // cuya fecha de inicio todavía no ha llegado.
    @Test
    void permiteProgramarPromocionActivaFutura() {

        var ahora = LocalDateTime.of(
                2026, 12, 11, 12, 0);

        var inicio = ahora.plusDays(1);
        var fin = inicio.plusDays(7);

        assertDoesNotThrow(() ->
                PromocionesService.validarVigencia(
                        inicio, fin, true, ahora));
    }

    // Permitir guardar una promoción actualmente vigente.
    @Test
    void permitePromocionActivaVigente() {

        var ahora = LocalDateTime.of(
                2026, 12, 11, 12, 0);

        assertDoesNotThrow(() ->
                PromocionesService.validarVigencia(
                        ahora.minusDays(1),
                        ahora.plusDays(1),
                        true,
                        ahora));
    }

    // Una promoción vencida puede conservar su estado
    // administrativo sin aparecer en el catálogo público.
    @Test
    void permiteConservarPromocionActivaVencida() {

        var ahora = LocalDateTime.of(
                2026, 12, 11, 12, 0);

        assertDoesNotThrow(() ->
                PromocionesService.validarVigencia(
                        ahora.minusDays(7),
                        ahora.minusDays(1),
                        true,
                        ahora));
    }

    // Permitir promociones sin fecha de finalización.
    @Test
    void permitePromocionSinFechaFinal() {

        var ahora = LocalDateTime.of(
                2026, 12, 11, 12, 0);

        assertDoesNotThrow(() ->
                PromocionesService.validarVigencia(
                        ahora, null, true, ahora));
    }

    // Permitir configurar promociones inactivas.
    @Test
    void permitePromocionInactivaProgramada() {

        var ahora = LocalDateTime.of(
                2026, 12, 11, 12, 0);

        assertDoesNotThrow(() ->
                PromocionesService.validarVigencia(
                        ahora.plusDays(1),
                        ahora.plusDays(7),
                        false,
                        ahora));
    }

    // RECHAZO DE VIGENCIAS INVÁLIDAS

    // La fecha de inicio siempre es obligatoria.
    @Test
    void rechazaFechaInicialNula() {

        var ahora = LocalDateTime.of(
                2026, 12, 11, 12, 0);

        assertThrows(
                IllegalArgumentException.class,
                () -> PromocionesService.validarVigencia(
                        null, null, true, ahora));
    }

    // La fecha final debe ser posterior a la inicial.
    @Test
    void rechazaFechaFinalAnteriorAlInicio() {

        var inicio = LocalDateTime.of(
                2026, 12, 11, 12, 0);

        assertThrows(
                IllegalArgumentException.class,
                () -> PromocionesService.validarVigencia(
                        inicio,
                        inicio.minusSeconds(1),
                        true,
                        inicio));
    }

    // Impedir promociones con duración igual a cero.
    @Test
    void rechazaFechasIguales() {

        var inicio = LocalDateTime.of(
                2026, 12, 11, 12, 0);

        assertThrows(
                IllegalArgumentException.class,
                () -> PromocionesService.validarVigencia(
                        inicio, inicio, true, inicio));
    }

    // Impedir fechas con una precisión que no corresponde
    // a las columnas DATETIME actuales de MySQL.
    @Test
    void rechazaFraccionesDeSegundo() {

        var inicio = LocalDateTime.of(
                2026, 12, 11, 12, 0);

        assertThrows(
                IllegalArgumentException.class,
                () -> PromocionesService.validarVigencia(
                        inicio.withNano(1),
                        inicio.plusDays(1),
                        true,
                        inicio));

        assertThrows(
                IllegalArgumentException.class,
                () -> PromocionesService.validarVigencia(
                        inicio,
                        inicio.plusDays(1).withNano(1),
                        true,
                        inicio));
    }

    // Impedir fechas fuera del rango admitido por MySQL.
    @Test
    void rechazaFechasFueraDelRangoMysql() {

        var ahora = LocalDateTime.of(
                2026, 12, 11, 12, 0);

        assertThrows(
                IllegalArgumentException.class,
                () -> PromocionesService.validarVigencia(
                        LocalDateTime.of(999, 1, 1, 0, 0),
                        null,
                        true,
                        ahora));

        assertThrows(
                IllegalArgumentException.class,
                () -> PromocionesService.validarVigencia(
                        ahora,
                        LocalDateTime.of(10000, 1, 1, 0, 0),
                        true,
                        ahora));
    }
}
