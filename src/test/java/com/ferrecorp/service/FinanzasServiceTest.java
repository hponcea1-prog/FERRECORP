package com.ferrecorp.service;

import com.ferrecorp.dto.FinanzasDtos.FilaReporteResponse;
import com.ferrecorp.dto.FinanzasDtos.ReporteMensualResponse;
import com.ferrecorp.model.*;
import com.ferrecorp.repository.*;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

/** RF32 / D4 / PS6-8 (ganancia) y C17 / PS6-9 (reporte en CSV). */
@ExtendWith(MockitoExtension.class)
class FinanzasServiceTest {

    @Mock VentaRepository ventas;
    @Mock DevolucionRepository devoluciones;
    @Mock GastoRepository gastos;
    @Mock SedeRepository sedes;

    final EmpleadoAutenticado general = new EmpleadoAutenticado(1L, "admin", Rol.ENCARGADO, null);

    private static Venta venta(String subtotal, int cantidad, int devuelta, String costo) {
        VentaDetalle d = new VentaDetalle();
        d.setCantidad(cantidad);
        d.setCostoUnitario(new BigDecimal(costo));
        d.registrarDevolucion(devuelta);
        Venta v = new Venta();
        v.setSubtotal(new BigDecimal(subtotal));
        v.setFechaLimiteDevolucion(LocalDateTime.now().minusHours(1)); // ya fuera de plazo
        v.agregarDetalle(d);
        return v;
    }

    @Test
    void gananciaSinIgvConDevolucionesYGastos() {
        FinanzasService servicio = new FinanzasService(ventas, devoluciones, gastos, sedes);
        // Venta 1: 10 u, costo 40, subtotal 500; se devolvieron 3 u (subtotal 150).  Venta 2: 5 u, costo 10, subtotal 100.
        when(ventas.completadasEnPeriodo(any(), any(), isNull())).thenReturn(List.of(venta("500.00", 10, 3, "40"), venta("100.00", 5, 0, "10")));
        when(devoluciones.sumarSubtotal(any(), any(), isNull())).thenReturn(new BigDecimal("150.00"));
        when(gastos.sumarPorCategoria(any(), any(), isNull())).thenReturn(List.<Object[]>of(
                new Object[]{Gasto.Categoria.ALQUILER, new BigDecimal("100.00")},
                new Object[]{Gasto.Categoria.SUELDOS, new BigDecimal("50.00")}));

        var r = servicio.resumen(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), null, general);

        assertThat(r.ingresos()).isEqualByComparingTo("600.00");
        assertThat(r.ingresosNetos()).isEqualByComparingTo("450.00");          // 600 − 150
        assertThat(r.costoVendido()).isEqualByComparingTo("330.00");           // 7 × 40 + 5 × 10
        assertThat(r.margenBruto()).isEqualByComparingTo("120.00");
        assertThat(r.gastos()).isEqualByComparingTo("150.00");
        assertThat(r.gastosPorCategoria().get(Gasto.Categoria.OTROS)).isEqualByComparingTo("0");
        assertThat(r.ganancia()).isEqualByComparingTo("-30.00");               // 120 − 150
        assertThat(r.ventasEnPlazo()).isZero();
    }

    @Test
    void csvParaExcelEnEspanol() {
        ReporteMensualService servicio = new ReporteMensualService(null, null, null, null);
        var r = new ReporteMensualResponse(2026, 11, "Todas las sedes", List.of(
                new FilaReporteResponse(LocalDateTime.of(2026, 11, 26, 13, 17), "FACTURA", "F001-00000001", null, "Trujillo; Centro",
                        "RUC 20000000001", "PRUEBA \"Empresa\"", new BigDecimal("11.02"), new BigDecimal("1.98"),
                        new BigDecimal("13.00"), "ANULADO", "PENDIENTE_ENVIO"),
                new FilaReporteResponse(LocalDateTime.of(2026, 11, 26, 13, 52), "NOTA_CREDITO", "FC01-00000001", "F001-00000001",
                        "Trujillo; Centro", "RUC 20000000001", "PRUEBA \"Empresa\"", new BigDecimal("-11.02"), new BigDecimal("-1.98"),
                        new BigDecimal("-13.00"), "EMITIDO", "PENDIENTE_ENVIO")),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

        String csv = new String(servicio.csv(r), StandardCharsets.UTF_8);

        assertThat(csv).startsWith("﻿Fecha;Tipo;Número");                   // BOM + cabecera
        assertThat(csv).contains("26/11/2026 13:17;FACTURA;F001-00000001;;\"Trujillo; Centro\"");
        assertThat(csv).contains("\"PRUEBA \"\"Empresa\"\"\"");                   // comillas escapadas
        assertThat(csv).contains(";11,02;1,98;13,00;").contains(";-13,00;");      // coma decimal
        assertThat(csv).contains("TOTAL;0,00;0,00;0,00");                         // anulada + nota se netean
    }
}
