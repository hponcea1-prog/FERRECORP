package com.ferrecorp.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/** D4 (costo promedio ponderado), C11 (PVP sugerido) y RF07/PS2-3 (nombre similar). */
class ReglasInventarioTest {

    @Test
    void primerIngresoConStockCeroTomaElCostoDelIngreso() {
        assertThat(ReglasInventario.nuevoCostoPromedio(0, BigDecimal.ZERO, 10, new BigDecimal("5.00")))
                .isEqualByComparingTo("5.0000");
    }

    @Test
    void promedioPonderadoSegunD4() {
        // (10 × 5.00 + 30 × 7.00) / 40 = 260 / 40 = 6.50
        assertThat(ReglasInventario.nuevoCostoPromedio(10, new BigDecimal("5.00"), 30, new BigDecimal("7.00")))
                .isEqualByComparingTo("6.5000");
    }

    @Test
    void promedioRedondeaACuatroDecimales() {
        // (1 × 1 + 2 × 2) / 3 = 1.6667
        assertThat(ReglasInventario.nuevoCostoPromedio(1, BigDecimal.ONE, 2, new BigDecimal("2")))
                .isEqualByComparingTo("1.6667");
    }

    @Test
    void pvpSugeridoConUtilidadEIgv() {
        // 10.00 × 1.30 × 1.18 = 15.34
        assertThat(ReglasInventario.pvpSugerido(new BigDecimal("10.00"), new BigDecimal("30"), new BigDecimal("0.18")))
                .isEqualByComparingTo("15.34");
    }

    @Test
    void precioBajoCostoSeComparaSinIgv() { // PS4-12
        BigDecimal igv = new BigDecimal("0.18");
        assertThat(ReglasInventario.bajoCosto(new BigDecimal("50.00"), new BigDecimal("51"), igv)).isTrue();   // 42.37 < 51
        assertThat(ReglasInventario.bajoCosto(new BigDecimal("60.18"), new BigDecimal("51"), igv)).isFalse();  // 51.00 = 51
        assertThat(ReglasInventario.bajoCosto(new BigDecimal("60.17"), new BigDecimal("51"), igv)).isTrue();   // 50.99 < 51
        assertThat(ReglasInventario.bajoCosto(new BigDecimal("0.05"), BigDecimal.ZERO, igv)).isFalse();        // sin costo, sin aviso
        assertThat(ReglasInventario.bajoCosto(null, new BigDecimal("51"), igv)).isFalse();                     // sin precio
    }

    @Test
    void nombresSimilares() {
        assertThat(ReglasInventario.nombresSimilares("Martillo 16oz", "martillo 16 oz")).isTrue();      // 1 espacio
        assertThat(ReglasInventario.nombresSimilares("Cemento Sol", "CEMENTO  SÓL")).isTrue();          // tildes y espacios
        assertThat(ReglasInventario.nombresSimilares("Clavo 2\"", "Clavo 2\" x 100 und")).isTrue();     // uno contiene al otro
        assertThat(ReglasInventario.nombresSimilares("Tornillo", "Tornilla")).isTrue();                 // 1 letra
        assertThat(ReglasInventario.nombresSimilares("Martillo", "Alicate")).isFalse();
        assertThat(ReglasInventario.nombresSimilares("Lija", "Lima")).isTrue();                         // 1 letra, ambos de 4
        assertThat(ReglasInventario.nombresSimilares("Pala", "Pico")).isFalse();
        assertThat(ReglasInventario.nombresSimilares("Ojo", "Ojal")).isFalse();                         // menos de 4 letras
    }
}
