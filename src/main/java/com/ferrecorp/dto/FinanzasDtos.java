package com.ferrecorp.dto;

import com.ferrecorp.model.Gasto;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** Objetos de entrada y salida del módulo de Finanzas (Sprint 6). */
public final class FinanzasDtos {

    private FinanzasDtos() {
    }

    // ---------- Gastos (C15, PS6-7) ----------

    public record GastoRequest(
            Long sedeId,
            @NotNull(message = "Ingrese la fecha del gasto") LocalDate fecha,
            @NotNull(message = "Seleccione la categoría") Gasto.Categoria categoria,
            @NotNull(message = "Ingrese el monto")
            @DecimalMin(value = "0.01", message = "El monto debe ser mayor que cero")
            @Digits(integer = 8, fraction = 2, message = "El monto admite 2 decimales")
            BigDecimal monto,
            @NotBlank(message = "Ingrese la descripción")
            @Size(max = 200, message = "La descripción admite como máximo 200 caracteres")
            String descripcion,
            Long empleadoPagadoId) {
    }

    public record GastoResponse(Long id, String sede, LocalDate fecha, Gasto.Categoria categoria, BigDecimal monto,
                                String descripcion, String empleadoPagado, boolean anulado, String motivoAnulacion) {

        public static GastoResponse de(Gasto g) {
            return new GastoResponse(g.getId(), g.getSede().getNombre(), g.getFecha(), g.getCategoria(), g.getMonto(),
                    g.getDescripcion(), g.getEmpleadoPagado() == null ? null : g.getEmpleadoPagado().getNombres(),
                    g.isAnulado(), g.getMotivoAnulacion());
        }
    }

    public record MotivoRequest(
            @NotBlank(message = "Ingrese el motivo")
            @Size(max = 200, message = "El motivo admite como máximo 200 caracteres")
            String motivo) {
    }

    // ---------- Ganancia (RF32, D4, PS6-8) ----------

    /** Todo sin IGV. {@code ventasEnPlazo}: ventas que todavía pueden tener devoluciones. */
    public record ResumenFinancieroResponse(LocalDate desde, LocalDate hasta, String sede, int ventas,
                                            BigDecimal ingresos, BigDecimal devoluciones, BigDecimal ingresosNetos,
                                            BigDecimal costoVendido, BigDecimal margenBruto,
                                            Map<Gasto.Categoria, BigDecimal> gastosPorCategoria, BigDecimal gastos,
                                            BigDecimal ganancia, int ventasEnPlazo) {
    }

    // ---------- Reporte mensual (C17, PS6-9) ----------

    public record FilaReporteResponse(LocalDateTime fecha, String tipo, String numero, String modifica, String sede,
                                      String clienteDocumento, String clienteNombre, BigDecimal gravada, BigDecimal igv,
                                      BigDecimal total, String estado, String estadoSunat) {
    }

    public record ReporteMensualResponse(int anio, int mes, String sede, List<FilaReporteResponse> filas,
                                         BigDecimal totalGravada, BigDecimal totalIgv, BigDecimal total) {
    }
}
