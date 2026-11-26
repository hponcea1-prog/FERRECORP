package com.ferrecorp.service;

import com.ferrecorp.dto.FinanzasDtos.ResumenFinancieroResponse;
import com.ferrecorp.model.Gasto;
import com.ferrecorp.model.Venta;
import com.ferrecorp.model.VentaDetalle;
import com.ferrecorp.repository.DevolucionRepository;
import com.ferrecorp.repository.GastoRepository;
import com.ferrecorp.repository.SedeRepository;
import com.ferrecorp.repository.VentaRepository;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;

/**
 * Ganancia del periodo (RF32, D4, modelo §4, PS6-8), todo sin IGV:
 * ingresos netos = Σ subtotal de ventas completadas − Σ subtotal de sus devoluciones;
 * costo = Σ (cantidad − devuelta) × costo de la línea; ganancia = ingresos netos − costo − gastos.
 * Las devoluciones se atribuyen al periodo de su venta, igual que el costo.
 */
@Service
public class FinanzasService {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    private final VentaRepository ventas;
    private final DevolucionRepository devoluciones;
    private final GastoRepository gastos;
    private final SedeRepository sedes;

    public FinanzasService(VentaRepository ventas, DevolucionRepository devoluciones, GastoRepository gastos,
                           SedeRepository sedes) {
        this.ventas = ventas;
        this.devoluciones = devoluciones;
        this.gastos = gastos;
        this.sedes = sedes;
    }

    @Transactional(readOnly = true)
    public ResumenFinancieroResponse resumen(LocalDate desde, LocalDate hasta, Long sedeId, EmpleadoAutenticado actor) {
        LocalDate hoy = LocalDate.now(LIMA);
        LocalDate d = desde == null ? hoy.withDayOfMonth(1) : desde;
        LocalDate h = hasta == null ? hoy : hasta;
        if (h.isBefore(d)) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "La fecha final no puede ser anterior a la inicial");
        }
        Long sede = actor.esGeneral() ? sedeId : actor.sedeId();
        LocalDateTime ini = d.atStartOfDay(), fin = h.plusDays(1).atStartOfDay();

        List<Venta> lista = ventas.completadasEnPeriodo(ini, fin, sede);
        BigDecimal ingresos = lista.stream().map(Venta::getSubtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal devuelto = devoluciones.sumarSubtotal(ini, fin, sede);
        BigDecimal costo = costoNeto(lista);
        BigDecimal netos = ingresos.subtract(devuelto);
        BigDecimal margen = netos.subtract(costo);

        Map<Gasto.Categoria, BigDecimal> porCategoria = new EnumMap<>(Gasto.Categoria.class);
        for (Gasto.Categoria c : Gasto.Categoria.values()) {
            porCategoria.put(c, BigDecimal.ZERO);
        }
        for (Object[] fila : gastos.sumarPorCategoria(d, h, sede)) {
            porCategoria.put((Gasto.Categoria) fila[0], (BigDecimal) fila[1]);
        }
        BigDecimal totalGastos = porCategoria.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);

        LocalDateTime ahora = LocalDateTime.now();
        int enPlazo = (int) lista.stream()
                .filter(v -> !ahora.isAfter(v.getFechaLimiteDevolucion()))
                .filter(v -> v.getDetalles().stream().anyMatch(x -> x.disponibleParaDevolver() > 0))
                .count();

        String nombreSede = sede == null ? "Todas las sedes"
                : sedes.findById(sede).map(s -> s.getNombre()).orElse("Sede " + sede);
        return new ResumenFinancieroResponse(d, h, nombreSede, lista.size(), ingresos, devuelto, netos, costo, margen,
                porCategoria, totalGastos, margen.subtract(totalGastos), enPlazo);
    }

    /** PS6-10: margen bruto (sin IGV) de un conjunto de ventas, descontando sus devoluciones. */
    @Transactional(readOnly = true)
    public BigDecimal margenBruto(List<Venta> lista) {
        List<Venta> completadas = lista.stream().filter(v -> v.getEstado() == Venta.Estado.COMPLETADA).toList();
        if (completadas.isEmpty()) {
            return BigDecimal.ZERO;
        }
        BigDecimal ingresos = completadas.stream().map(Venta::getSubtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal devuelto = devoluciones.findByVentaIdIn(completadas.stream().map(Venta::getId).toList()).stream()
                .map(x -> x.getSubtotal()).reduce(BigDecimal.ZERO, BigDecimal::add);
        return ingresos.subtract(devuelto).subtract(costoNeto(completadas));
    }

    /** Σ (cantidad − devuelta) × costo guardado al cobrar (D4). */
    static BigDecimal costoNeto(List<Venta> lista) {
        return lista.stream().flatMap(v -> v.getDetalles().stream())
                .map((VentaDetalle x) -> x.getCostoUnitario().multiply(BigDecimal.valueOf(x.getCantidad() - x.getCantidadDevuelta())))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }
}
