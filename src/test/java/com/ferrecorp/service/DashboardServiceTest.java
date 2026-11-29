package com.ferrecorp.service;

import com.ferrecorp.dto.DashboardDtos.Periodo;
import com.ferrecorp.model.Rol;
import com.ferrecorp.repository.DashboardRepository;
import com.ferrecorp.repository.DashboardRepository.*;
import com.ferrecorp.repository.SedeRepository;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Sprint 7 (C30): reglas del dashboard del dueño. */
@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    @Mock DashboardRepository repo;
    @Mock SedeRepository sedes;
    @Mock ConfiguracionService configuracion;

    DashboardService servicio;

    /** «Hoy» es 29/11/2026 a las 15:00 en Lima. */
    final Clock reloj = Clock.fixed(Instant.parse("2026-11-29T20:00:00Z"), DashboardService.LIMA);
    final EmpleadoAutenticado general = new EmpleadoAutenticado(1L, "dueno", Rol.ENCARGADO, null);
    final EmpleadoAutenticado deSede = new EmpleadoAutenticado(2L, "enc", Rol.ENCARGADO, 5L);

    @BeforeEach
    void preparar() {
        servicio = new DashboardService(repo, sedes, configuracion, reloj);
        lenient().when(configuracion.decimal(eq(ConfiguracionService.IGV_TASA), any())).thenReturn(new BigDecimal("0.18"));
    }

    private static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    private static Periodo p(String desde, String hasta) {
        return new Periodo(LocalDate.parse(desde), LocalDate.parse(hasta));
    }

    // ---------- Periodos (PS7-4, PS7-5, PS7-6) ----------

    @Test
    void sinFechasEsElMesActualHastaHoy() { // PS7-5
        assertThat(servicio.periodo(null, null)).isEqualTo(p("2026-11-01", "2026-11-29"));
    }

    @Test
    void elMesEnCursoSeComparaConLosMismosDiasDelMesAnterior() { // PS7-4
        assertThat(DashboardService.periodoAnterior(p("2026-11-01", "2026-11-29"))).isEqualTo(p("2026-10-01", "2026-10-29"));
        // Un mes completo de 31 días contra febrero: se recorta al último día.
        assertThat(DashboardService.periodoAnterior(p("2026-03-01", "2026-03-31"))).isEqualTo(p("2026-02-01", "2026-02-28"));
    }

    @Test
    void otrosPeriodosSeComparanConLosMismosDiasJustoAntes() { // PS7-4
        assertThat(DashboardService.periodoAnterior(p("2026-11-29", "2026-11-29"))).isEqualTo(p("2026-11-28", "2026-11-28"));
        assertThat(DashboardService.periodoAnterior(p("2026-11-23", "2026-11-29"))).isEqualTo(p("2026-11-16", "2026-11-22"));
        // Cruza de mes: no aplica la regla mensual.
        assertThat(DashboardService.periodoAnterior(p("2026-10-15", "2026-11-14"))).isEqualTo(p("2026-09-14", "2026-10-14"));
    }

    @Test
    void laTendenciaSeAgrupaSegunLaLongitud() { // PS7-6
        assertThat(DashboardService.tramo(p("2026-11-01", "2026-12-01"))).isEqualTo(Tramo.DIA);      // 31 días
        assertThat(DashboardService.tramo(p("2026-11-01", "2026-12-02"))).isEqualTo(Tramo.SEMANA);   // 32 días
        assertThat(DashboardService.tramo(p("2026-01-01", "2026-12-31"))).isEqualTo(Tramo.MES);
    }

    @Test
    void fechasAlRevesSeRechazan() {
        assertThatThrownBy(() -> servicio.resumen(LocalDate.parse("2026-11-29"), LocalDate.parse("2026-11-01"), null, general))
                .isInstanceOfSatisfying(NegocioException.class, e -> assertThat(e.getEstado()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void variacionFrenteAlAnterior() { // PS7-4
        assertThat(DashboardService.variacion(d("120"), d("100"))).isEqualByComparingTo("20.0");
        assertThat(DashboardService.variacion(d("50"), d("0"))).isNull();          // la pantalla muestra «nuevo»
        assertThat(DashboardService.variacion(d("-50"), d("-100"))).isEqualByComparingTo("50.0"); // una pérdida menor mejora
    }

    // ---------- Resumen (HU7.1, PS7-3) ----------

    @Test
    void elResumenUsaLaMismaFormulaQueFinanzas() { // PS7-3 = PS6-8
        when(repo.cifras(any(), any(), any())).thenReturn(
                new FilaCifras(3, d("1000.00"), d("1180.00"), d("0.41"), d("0.48"), d("1105.6040")),
                new FilaCifras(0, d("0"), d("0"), d("0"), d("0"), d("0")));
        when(repo.anuladas(any(), any(), any())).thenReturn(new FilaAnuladas(1, d("15.34")), new FilaAnuladas(0, d("0")));
        when(repo.gastos(any(), any(), any())).thenReturn(d("25.50"), d("0"));

        var r = servicio.resumen(null, null, null, general);

        var c = r.cifras();
        assertThat(c.ingresos()).isEqualByComparingTo("999.59");     // 1000.00 − 0.41
        assertThat(c.costo()).isEqualByComparingTo("1105.60");       // redondeado como Finanzas
        assertThat(c.margen()).isEqualByComparingTo("-106.01");
        assertThat(c.ganancia()).isEqualByComparingTo("-131.51");    // − 25.50 de gastos
        assertThat(c.ventasConIgv()).isEqualByComparingTo("1179.52"); // 1180.00 − 0.48
        assertThat(c.ticketPromedio()).isEqualByComparingTo("393.17");
        assertThat(c.perdidaPct()).isEqualByComparingTo("1.3");      // (0.48 + 15.34) / (1180 + 15.34)
        assertThat(r.anterior()).isEqualTo(p("2026-10-01", "2026-10-29"));
        assertThat(r.variacion().get("ingresos")).isNull();          // octubre en 0
        assertThat(r.sede()).isEqualTo("Todas las sedes");
    }

    @Test
    void elEncargadoDeSedeSoloVeSuSede() { // PS7-1
        when(repo.grupos(any(), any(), any(), any())).thenReturn(List.of());
        servicio.ingresos(Agrupar.SEDE, null, null, 99L, deSede);           // pide otra sede
        verify(repo).grupos(eq(Agrupar.SEDE), any(), any(), eq(5L));        // pero se consulta la suya

        servicio.ingresos(Agrupar.SEDE, null, null, 99L, general);          // el general sí puede filtrar
        verify(repo).grupos(eq(Agrupar.SEDE), any(), any(), eq(99L));
    }

    @Test
    void losIngresosPorGrupoSeOrdenanYSumanCien() { // HU7.2
        when(repo.grupos(any(), any(), any(), any())).thenReturn(List.of(
                new FilaGrupo("YAPE", "YAPE", 1, d("30.00"), d("25.42"), d("10.00")),
                new FilaGrupo("EFECTIVO", "EFECTIVO", 2, d("90.00"), d("76.27"), d("80.00"))));
        var filas = servicio.ingresos(Agrupar.METODO, null, null, null, general);
        assertThat(filas).extracting(f -> f.clave()).containsExactly("EFECTIVO", "YAPE");
        assertThat(filas.get(0).porcentaje()).isEqualByComparingTo("75.0");
        assertThat(filas.get(0).margen()).isEqualByComparingTo("-3.73");
        assertThat(filas.get(0).ticketPromedio()).isEqualByComparingTo("45.00");
    }

    // ---------- Tendencia (HU7.3) ----------

    @Test
    void laTendenciaRellenaLosDiasSinVentas() {
        var puntos = DashboardService.rellenar(p("2026-11-27", "2026-11-29"), Tramo.DIA,
                List.of(new FilaTendencia(LocalDate.parse("2026-11-28"), 2, d("100.00"), d("60.00"))));
        assertThat(puntos).hasSize(3);
        assertThat(puntos.get(0).ventas()).isZero();
        assertThat(puntos.get(1).margen()).isEqualByComparingTo("40.00");
    }

    @Test
    void lasSemanasEmpiezanEnLunes() {
        var puntos = DashboardService.rellenar(p("2026-11-01", "2026-12-15"), Tramo.SEMANA, List.of());
        assertThat(puntos.get(0).inicio()).isEqualTo(LocalDate.parse("2026-10-26")); // lunes de la semana del 1/11
        assertThat(puntos.get(0).inicio().getDayOfWeek()).isEqualTo(DayOfWeek.MONDAY);
    }

    // ---------- Productos (HU7.5 a HU7.7) ----------

    private void productos() {
        when(repo.productos(any(), any(), any())).thenReturn(List.of(
                new FilaProducto(1L, "P0001", "Cemento", true, 10, d("590.00"), d("510.0000")),   // 500 sin IGV, gana −10
                new FilaProducto(2L, "P0002", "Martillo", true, 2, d("47.20"), d("20.0000")),     // 40 sin IGV, gana 20
                new FilaProducto(3L, "P0003", "Brocha", true, 0, d("0"), d("0")),
                new FilaProducto(4L, "P0004", "Vieja", false, 1, d("11.80"), d("5.0000"))));     // de baja, pero se vendió
    }

    @Test
    void topPorGananciaYPorUnidades() { // HU7.5
        productos();
        var porGanancia = servicio.top(DashboardService.OrdenTop.GANANCIA, null, null, null, general);
        assertThat(porGanancia).extracting(f -> f.codigo()).containsExactly("P0002", "P0004", "P0001"); // sin la de 0 ventas
        var porUnidades = servicio.top(DashboardService.OrdenTop.UNIDADES, null, null, null, general);
        assertThat(porUnidades.get(0).codigo()).isEqualTo("P0001");
        assertThat(porUnidades.get(0).porcentaje()).isEqualByComparingTo("90.9"); // 500 de 550
    }

    @Test
    void menosVendidosIncluyeLosDeCeroVentasYExcluyeLosDeBaja() { // HU7.6
        productos();
        var menos = servicio.menos(null, null, null, general);
        assertThat(menos).extracting(f -> f.codigo()).containsExactly("P0003", "P0002", "P0001");
    }

    @Test
    void margenNegativoDetectaVentasYPreciosBajoElCosto() { // HU7.7, PS4-12
        productos();
        when(repo.precios(any())).thenReturn(List.of(
                new FilaPrecio("P0001", "Cemento", "Esperanza", d("60.21"), d("50.00"), d("51.0000")),  // mayorista bajo costo
                new FilaPrecio("P0002", "Martillo", "Esperanza", d("23.60"), null, d("10.0000"))));      // bien
        var r = servicio.margenNegativo(null, null, null, general);

        assertThat(r.vendidos()).hasSize(1);
        assertThat(r.vendidos().get(0).codigo()).isEqualTo("P0001");
        assertThat(r.vendidos().get(0).perdidaTotal()).isEqualByComparingTo("10.00");
        assertThat(r.vendidos().get(0).perdidaUnidad()).isEqualByComparingTo("1.00");

        assertThat(r.precios()).hasSize(1);
        assertThat(r.precios().get(0).precioMayorista()).isEqualByComparingTo("42.37"); // 50 / 1.18
        assertThat(r.precios().get(0).perdidaUnidad()).isEqualByComparingTo("8.63");
    }

    @Test
    void sinVentasSoloAceptaLosDiasPermitidos() { // PS7-9
        assertThatThrownBy(() -> servicio.sinVentas(45, null, general)).hasMessage("Elija 7, 15, 30, 60 o 90 días");
        when(repo.sinVentas(any(), any())).thenReturn(List.of());
        servicio.sinVentas(30, null, general);
        // 30 días contando hoy: desde el 31/10 a las 00:00.
        verify(repo).sinVentas(eq(LocalDateTime.parse("2026-10-31T00:00")), isNull());
    }

    // ---------- Alertas (HU7.8) ----------

    @Test
    void alertasSoloDeLoQueNecesitaAtencion() { // HU7.8, PS7-10
        when(repo.stockBajo(any())).thenReturn(2);
        when(repo.precios(any())).thenReturn(List.of());
        when(repo.faltantes(any(), any(), any())).thenReturn(new FilaFaltantes(1, d("0.09")));
        when(repo.comprobantesConProblema(eq(3), any())).thenReturn(0);
        when(repo.sedesSinVentas(any(), any(), any())).thenReturn(List.of("Trujillo_Esperanza"));

        var alertas = servicio.alertas(null, null, null, general);

        assertThat(alertas).extracting(a -> a.tipo()).containsExactly("STOCK_BAJO", "FALTANTE_CAJA", "SEDE_SIN_VENTAS");
        assertThat(alertas.get(1).texto()).contains("S/ 0.09");
        assertThat(alertas.get(2).texto()).isEqualTo("Sin ventas hoy: Trujillo_Esperanza");
    }

    @Test
    void elNombreDeLaSedeSaleDeLaBase() {
        var sede = new com.ferrecorp.model.Sede();
        sede.setNombre("Trujillo_Esperanza");
        when(sedes.findById(5L)).thenReturn(Optional.of(sede));
        when(repo.cifras(any(), any(), any())).thenReturn(new FilaCifras(0, d("0"), d("0"), d("0"), d("0"), d("0")));
        when(repo.anuladas(any(), any(), any())).thenReturn(new FilaAnuladas(0, d("0")));
        when(repo.gastos(any(), any(), any())).thenReturn(d("0"));
        assertThat(servicio.resumen(null, null, null, deSede).sede()).isEqualTo("Trujillo_Esperanza");
    }
}
