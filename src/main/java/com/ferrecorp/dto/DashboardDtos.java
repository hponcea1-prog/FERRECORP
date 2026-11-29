package com.ferrecorp.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** Respuestas del dashboard del dueño (Sprint 7, C30). Montos «ingresos», «costo» y «margen» van sin IGV. */
public final class DashboardDtos {

    private DashboardDtos() {
    }

    public record Periodo(LocalDate desde, LocalDate hasta) {
    }

    /**
     * Cifras de un periodo (HU7.1). Mismas fórmulas que Finanzas (PS6-8, PS7-3).
     * {@code ventasConIgv}: lo cobrado menos lo devuelto. {@code perdidaPct}: (devuelto + anulado) / (vendido + anulado).
     */
    public record Cifras(int ventas, BigDecimal ventasConIgv, BigDecimal ingresos, BigDecimal costo, BigDecimal margen,
                         BigDecimal margenPct, BigDecimal gastos, BigDecimal ganancia, BigDecimal ticketPromedio,
                         BigDecimal devolucionesConIgv, int anuladas, BigDecimal montoAnulado, BigDecimal perdidaPct) {
    }

    /** {@code variacion}: % frente al periodo anterior por cifra; {@code null} si el anterior es 0 (PS7-4). */
    public record ResumenResponse(String sede, Periodo actual, Periodo anterior, Cifras cifras, Cifras cifrasAnterior,
                                  Map<String, BigDecimal> variacion, int ventasEnPlazo) {
    }

    /** Una fila de «ingresos por…» (HU7.2). */
    public record FilaGrupo(String clave, String nombre, int ventas, BigDecimal ventasConIgv, BigDecimal ingresos,
                            BigDecimal costo, BigDecimal margen, BigDecimal ticketPromedio, BigDecimal porcentaje) {
    }

    /** HU7.3. {@code agrupacion}: DIA, SEMANA o MES (PS7-6). */
    public record TendenciaResponse(String agrupacion, List<PuntoTendencia> puntos) {
    }

    public record PuntoTendencia(LocalDate inicio, int ventas, BigDecimal ingresos, BigDecimal margen) {
    }

    /** HU7.4. {@code dia}: 0 = lunes … 6 = domingo. */
    public record CeldaHora(int dia, int hora, int ventas, BigDecimal ventasConIgv) {
    }

    /** HU7.5 y HU7.6. {@code porcentaje}: parte de los ingresos del periodo. */
    public record FilaProducto(Long id, String codigo, String nombre, boolean activo, int unidades, BigDecimal ingresos,
                               BigDecimal costo, BigDecimal ganancia, BigDecimal margenPct, BigDecimal porcentaje) {
    }

    /** HU7.6: producto con stock y sin ventas en N días; {@code capital} = stock × costo promedio. */
    public record FilaSinVentas(Long id, String codigo, String nombre, int stock, BigDecimal capital,
                                LocalDateTime ultimaVenta) {
    }

    /** HU7.7: vendido por debajo del costo en el periodo (precios y costos promedio por unidad, sin IGV). */
    public record FilaVendidoBajoCosto(String codigo, String nombre, int unidades, BigDecimal precioPromedio,
                                       BigDecimal costoPromedio, BigDecimal perdidaUnidad, BigDecimal perdidaTotal) {
    }

    /** HU7.7: precio actual por debajo del costo promedio de una sede (sin IGV; mayorista puede ser null). */
    public record FilaPrecioBajoCosto(String codigo, String nombre, String sede, BigDecimal precioVenta,
                                      BigDecimal precioMayorista, BigDecimal costo, BigDecimal perdidaUnidad) {
    }

    public record MargenNegativoResponse(List<FilaVendidoBajoCosto> vendidos, List<FilaPrecioBajoCosto> precios) {
    }

    /** HU7.8. {@code vista}: opción del menú donde se resuelve. {@code nivel}: ALTO o MEDIO. */
    public record Alerta(String tipo, String nivel, int cantidad, String texto, String vista) {
    }
}
