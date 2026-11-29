package com.ferrecorp.service;

import com.ferrecorp.dto.DashboardDtos.*;
import com.ferrecorp.repository.DashboardRepository;
import com.ferrecorp.repository.DashboardRepository.Agrupar;
import com.ferrecorp.repository.DashboardRepository.FilaCifras;
import com.ferrecorp.repository.DashboardRepository.FilaProducto;
import com.ferrecorp.repository.DashboardRepository.Tramo;
import com.ferrecorp.repository.SedeRepository;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Dashboard del dueño (Sprint 7, C30). Solo lectura.
 * Las cifras usan las mismas fórmulas que Finanzas (PS7-3 = PS6-8), todo sin IGV salvo «ventas con IGV».
 */
@Service
public class DashboardService {

    static final ZoneId LIMA = ZoneId.of("America/Lima");
    private static final BigDecimal CIEN = BigDecimal.valueOf(100);
    private static final BigDecimal IGV_POR_DEFECTO = new BigDecimal("0.18");
    private static final int TOP = 10;
    /** PS7-10: pendientes con este número de intentos o más son un problema. */
    static final int INTENTOS_ALERTA = 3;
    /** PS7-9: días permitidos para «sin ventas». */
    static final Set<Integer> DIAS_SIN_VENTAS = Set.of(7, 15, 30, 60, 90);

    private final DashboardRepository repo;
    private final SedeRepository sedes;
    private final ConfiguracionService configuracion;
    private final Clock reloj;

    @org.springframework.beans.factory.annotation.Autowired // hay dos constructores: Spring usa este
    public DashboardService(DashboardRepository repo, SedeRepository sedes, ConfiguracionService configuracion) {
        this(repo, sedes, configuracion, Clock.system(LIMA));
    }

    DashboardService(DashboardRepository repo, SedeRepository sedes, ConfiguracionService configuracion, Clock reloj) {
        this.repo = repo;
        this.sedes = sedes;
        this.configuracion = configuracion;
        this.reloj = reloj;
    }

    // =====================================================================
    // Reglas de periodo (PS7-4, PS7-5, PS7-6)
    // =====================================================================

    /** PS7-5: sin fechas, el mes actual hasta hoy. */
    Periodo periodo(LocalDate desde, LocalDate hasta) {
        LocalDate hoy = LocalDate.now(reloj);
        LocalDate d = desde == null ? hoy.withDayOfMonth(1) : desde;
        LocalDate h = hasta == null ? hoy : hasta;
        if (h.isBefore(d)) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "La fecha final no puede ser anterior a la inicial");
        }
        return new Periodo(d, h);
    }

    /**
     * PS7-4: si el periodo empieza el día 1 y no sale del mes, se compara con los mismos días del mes anterior
     * (recortado al último día de ese mes). Si no, con el mismo número de días justo antes.
     */
    static Periodo periodoAnterior(Periodo p) {
        if (p.desde().getDayOfMonth() == 1 && YearMonth.from(p.desde()).equals(YearMonth.from(p.hasta()))) {
            LocalDate inicio = p.desde().minusMonths(1);
            LocalDate fin = inicio.plusDays(p.hasta().getDayOfMonth() - 1L);
            LocalDate finDeMes = YearMonth.from(inicio).atEndOfMonth();
            return new Periodo(inicio, fin.isAfter(finDeMes) ? finDeMes : fin);
        }
        long dias = ChronoUnit.DAYS.between(p.desde(), p.hasta()) + 1;
        return new Periodo(p.desde().minusDays(dias), p.desde().minusDays(1));
    }

    /** PS7-6: hasta 31 días por día; hasta 6 meses (186 días) por semana; más, por mes. */
    static Tramo tramo(Periodo p) {
        long dias = ChronoUnit.DAYS.between(p.desde(), p.hasta()) + 1;
        if (dias <= 31) return Tramo.DIA;
        if (dias <= 186) return Tramo.SEMANA;
        return Tramo.MES;
    }

    /** % de cambio; {@code null} si el anterior es 0 (la pantalla muestra «nuevo» o «—»). */
    static BigDecimal variacion(BigDecimal actual, BigDecimal anterior) {
        if (anterior == null || anterior.signum() == 0) {
            return null;
        }
        return actual.subtract(anterior).multiply(CIEN).divide(anterior.abs(), 1, RoundingMode.HALF_UP);
    }

    /** PS7-1: el Encargado de sede solo ve la suya, diga lo que diga el filtro. */
    static Long alcance(EmpleadoAutenticado actor, Long sedeId) {
        return actor.esGeneral() ? sedeId : actor.sedeId();
    }

    private static LocalDateTime ini(Periodo p) {
        return p.desde().atStartOfDay();
    }

    private static LocalDateTime fin(Periodo p) {
        return p.hasta().plusDays(1).atStartOfDay();
    }

    private static BigDecimal pct(BigDecimal parte, BigDecimal total) {
        return total.signum() == 0 ? null : parte.multiply(CIEN).divide(total, 1, RoundingMode.HALF_UP);
    }

    private static BigDecimal dinero(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal igv() {
        return configuracion.decimal(ConfiguracionService.IGV_TASA, IGV_POR_DEFECTO);
    }

    // =====================================================================
    // HU7.1 · Resumen
    // =====================================================================

    @Transactional(readOnly = true)
    public ResumenResponse resumen(LocalDate desde, LocalDate hasta, Long sedeId, EmpleadoAutenticado actor) {
        Long sede = alcance(actor, sedeId);
        Periodo actual = periodo(desde, hasta);
        Periodo anterior = periodoAnterior(actual);
        Cifras a = cifras(actual, sede);
        Cifras b = cifras(anterior, sede);

        Map<String, BigDecimal> var = new LinkedHashMap<>();
        var.put("ventas", variacion(BigDecimal.valueOf(a.ventas()), BigDecimal.valueOf(b.ventas())));
        var.put("ventasConIgv", variacion(a.ventasConIgv(), b.ventasConIgv()));
        var.put("ingresos", variacion(a.ingresos(), b.ingresos()));
        var.put("ticketPromedio", variacion(a.ticketPromedio(), b.ticketPromedio()));
        var.put("margen", variacion(a.margen(), b.margen()));
        var.put("gastos", variacion(a.gastos(), b.gastos()));
        var.put("ganancia", variacion(a.ganancia(), b.ganancia()));
        // Los porcentajes se comparan en puntos (pp), no en % de un %.
        var.put("margenPct", puntos(a.margenPct(), b.margenPct()));
        var.put("perdidaPct", puntos(a.perdidaPct(), b.perdidaPct()));

        int enPlazo = repo.ventasEnPlazo(ini(actual), fin(actual), sede, LocalDateTime.now(reloj));
        return new ResumenResponse(nombreSede(sede), actual, anterior, a, b, var, enPlazo);
    }

    private static BigDecimal puntos(BigDecimal actual, BigDecimal anterior) {
        return actual == null || anterior == null ? null : actual.subtract(anterior);
    }

    /** PS7-3: misma fórmula que Finanzas. */
    Cifras cifras(Periodo p, Long sede) {
        FilaCifras f = repo.cifras(ini(p), fin(p), sede);
        var anuladas = repo.anuladas(ini(p), fin(p), sede);
        BigDecimal gastos = repo.gastos(p.desde(), p.hasta(), sede);

        BigDecimal ingresos = f.subtotal().subtract(f.devueltoSinIgv());
        BigDecimal costo = dinero(f.costo());
        BigDecimal margen = ingresos.subtract(costo);
        BigDecimal conIgv = f.total().subtract(f.devueltoConIgv());
        BigDecimal ticket = f.ventas() == 0 ? BigDecimal.ZERO
                : conIgv.divide(BigDecimal.valueOf(f.ventas()), 2, RoundingMode.HALF_UP);
        BigDecimal perdida = pct(f.devueltoConIgv().add(anuladas.total()), f.total().add(anuladas.total()));
        return new Cifras(f.ventas(), conIgv, ingresos, costo, margen, pct(margen, ingresos), gastos,
                margen.subtract(gastos), ticket, f.devueltoConIgv(), anuladas.cantidad(), anuladas.total(), perdida);
    }

    private String nombreSede(Long sede) {
        return sede == null ? "Todas las sedes"
                : sedes.findById(sede).map(s -> s.getNombre()).orElse("Sede " + sede);
    }

    // =====================================================================
    // HU7.2 · Ingresos por grupo
    // =====================================================================

    @Transactional(readOnly = true)
    public List<FilaGrupo> ingresos(Agrupar por, LocalDate desde, LocalDate hasta, Long sedeId, EmpleadoAutenticado actor) {
        Periodo p = periodo(desde, hasta);
        var filas = repo.grupos(por, ini(p), fin(p), alcance(actor, sedeId));
        BigDecimal total = filas.stream().map(DashboardRepository.FilaGrupo::ingresos).reduce(BigDecimal.ZERO, BigDecimal::add);
        return filas.stream()
                .map(f -> {
                    BigDecimal costo = dinero(f.costo());
                    BigDecimal ticket = f.ventas() == 0 ? BigDecimal.ZERO
                            : f.totalConIgv().divide(BigDecimal.valueOf(f.ventas()), 2, RoundingMode.HALF_UP);
                    return new FilaGrupo(f.clave(), f.nombre(), f.ventas(), f.totalConIgv(), f.ingresos(), costo,
                            f.ingresos().subtract(costo), ticket, pct(f.ingresos(), total));
                })
                .sorted(Comparator.comparing(FilaGrupo::ingresos).reversed().thenComparing(FilaGrupo::nombre))
                .toList();
    }

    // =====================================================================
    // HU7.3 y HU7.4 · Tendencia y horas punta
    // =====================================================================

    @Transactional(readOnly = true)
    public TendenciaResponse tendencia(LocalDate desde, LocalDate hasta, Long sedeId, EmpleadoAutenticado actor) {
        Periodo p = periodo(desde, hasta);
        Tramo tramo = tramo(p);
        var filas = repo.tendencia(tramo, ini(p), fin(p), alcance(actor, sedeId));
        return new TendenciaResponse(tramo.name(), rellenar(p, tramo, filas));
    }

    /** Un punto por cada día, semana o mes del periodo, con 0 donde no hubo ventas. */
    static List<PuntoTendencia> rellenar(Periodo p, Tramo tramo, List<DashboardRepository.FilaTendencia> filas) {
        Map<LocalDate, DashboardRepository.FilaTendencia> porInicio = new HashMap<>();
        filas.forEach(f -> porInicio.put(f.inicio(), f));
        List<PuntoTendencia> puntos = new ArrayList<>();
        LocalDate i = switch (tramo) {
            case DIA -> p.desde();
            case SEMANA -> p.desde().minusDays(p.desde().getDayOfWeek().getValue() - 1L);
            case MES -> p.desde().withDayOfMonth(1);
        };
        while (!i.isAfter(p.hasta())) {
            var f = porInicio.get(i);
            puntos.add(f == null ? new PuntoTendencia(i, 0, BigDecimal.ZERO, BigDecimal.ZERO)
                    : new PuntoTendencia(i, f.ventas(), f.ingresos(), f.ingresos().subtract(dinero(f.costo()))));
            i = switch (tramo) {
                case DIA -> i.plusDays(1);
                case SEMANA -> i.plusWeeks(1);
                case MES -> i.plusMonths(1);
            };
        }
        return puntos;
    }

    @Transactional(readOnly = true)
    public List<CeldaHora> horas(LocalDate desde, LocalDate hasta, Long sedeId, EmpleadoAutenticado actor) {
        Periodo p = periodo(desde, hasta);
        return repo.horas(ini(p), fin(p), alcance(actor, sedeId)).stream()
                .map(f -> new CeldaHora(f.dia(), f.hora(), f.ventas(), f.totalConIgv()))
                .toList();
    }

    // =====================================================================
    // HU7.5 a HU7.7 · Productos
    // =====================================================================

    public enum OrdenTop { UNIDADES, INGRESOS, GANANCIA }

    /** Ingresos sin IGV, ganancia y % de cada producto. Los céntimos pueden diferir del resumen por el redondeo del IGV. */
    List<ProductoCalculado> productos(Periodo p, Long sede) {
        BigDecimal unoMasIgv = BigDecimal.ONE.add(igv());
        var filas = repo.productos(ini(p), fin(p), sede);
        List<ProductoCalculado> lista = new ArrayList<>();
        for (FilaProducto f : filas) {
            BigDecimal ingresos = f.totalConIgv().divide(unoMasIgv, 2, RoundingMode.HALF_UP);
            BigDecimal costo = dinero(f.costo());
            lista.add(new ProductoCalculado(f, ingresos, costo, ingresos.subtract(costo)));
        }
        return lista;
    }

    /** Fila intermedia: datos de la base más los montos sin IGV ya calculados. */
    record ProductoCalculado(FilaProducto f, BigDecimal ingresos, BigDecimal costo, BigDecimal ganancia) {
    }

    private static List<com.ferrecorp.dto.DashboardDtos.FilaProducto> salida(List<ProductoCalculado> lista, BigDecimal total) {
        return lista.stream().map(x -> new com.ferrecorp.dto.DashboardDtos.FilaProducto(x.f().id(), x.f().codigo(),
                x.f().nombre(), x.f().activo(), x.f().unidades(), x.ingresos(), x.costo(), x.ganancia(),
                pct(x.ganancia(), x.ingresos()), pct(x.ingresos(), total))).toList();
    }

    private static BigDecimal totalIngresos(List<ProductoCalculado> lista) {
        return lista.stream().map(ProductoCalculado::ingresos).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** HU7.5: los 10 primeros con ventas, según el orden pedido. */
    @Transactional(readOnly = true)
    public List<com.ferrecorp.dto.DashboardDtos.FilaProducto> top(OrdenTop orden, LocalDate desde, LocalDate hasta,
                                                                  Long sedeId, EmpleadoAutenticado actor) {
        var lista = productos(periodo(desde, hasta), alcance(actor, sedeId));
        Comparator<ProductoCalculado> criterio = switch (orden) {
            case UNIDADES -> Comparator.comparingInt((ProductoCalculado x) -> x.f().unidades()).thenComparing(ProductoCalculado::ingresos);
            case INGRESOS -> Comparator.comparing(ProductoCalculado::ingresos);
            case GANANCIA -> Comparator.comparing(ProductoCalculado::ganancia);
        };
        var top = lista.stream().filter(x -> x.f().unidades() > 0)
                .sorted(criterio.reversed().thenComparing(x -> x.f().codigo()))
                .limit(TOP).toList();
        return salida(top, totalIngresos(lista));
    }

    /** HU7.6: los 10 productos activos que menos se vendieron, incluidos los de 0 ventas. */
    @Transactional(readOnly = true)
    public List<com.ferrecorp.dto.DashboardDtos.FilaProducto> menos(LocalDate desde, LocalDate hasta, Long sedeId,
                                                                    EmpleadoAutenticado actor) {
        var lista = productos(periodo(desde, hasta), alcance(actor, sedeId));
        var menos = lista.stream().filter(x -> x.f().activo())
                .sorted(Comparator.comparingInt((ProductoCalculado x) -> x.f().unidades())
                        .thenComparing(ProductoCalculado::ingresos).thenComparing(x -> x.f().codigo()))
                .limit(TOP).toList();
        return salida(menos, totalIngresos(lista));
    }

    /** HU7.6 / PS7-9: con stock y sin ventas en los últimos N días (7, 15, 30, 60 o 90). */
    @Transactional(readOnly = true)
    public List<FilaSinVentas> sinVentas(int dias, Long sedeId, EmpleadoAutenticado actor) {
        if (!DIAS_SIN_VENTAS.contains(dias)) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "Elija 7, 15, 30, 60 o 90 días");
        }
        LocalDateTime limite = LocalDate.now(reloj).minusDays(dias - 1L).atStartOfDay();
        return repo.sinVentas(limite, alcance(actor, sedeId)).stream()
                .map(f -> new FilaSinVentas(f.id(), f.codigo(), f.nombre(), f.stock(), dinero(f.capital()), f.ultimaVenta()))
                .toList();
    }

    /** HU7.7: vendidos por debajo del costo en el periodo y precios actuales por debajo del costo. */
    @Transactional(readOnly = true)
    public MargenNegativoResponse margenNegativo(LocalDate desde, LocalDate hasta, Long sedeId, EmpleadoAutenticado actor) {
        Long sede = alcance(actor, sedeId);
        Periodo p = periodo(desde, hasta);
        List<FilaVendidoBajoCosto> vendidos = productos(p, sede).stream()
                .filter(x -> x.f().unidades() > 0 && x.ganancia().signum() < 0)
                .map(x -> {
                    BigDecimal u = BigDecimal.valueOf(x.f().unidades());
                    BigDecimal precio = x.ingresos().divide(u, 4, RoundingMode.HALF_UP);
                    BigDecimal costo = x.costo().divide(u, 4, RoundingMode.HALF_UP);
                    return new FilaVendidoBajoCosto(x.f().codigo(), x.f().nombre(), x.f().unidades(),
                            precio.setScale(2, RoundingMode.HALF_UP), costo.setScale(2, RoundingMode.HALF_UP),
                            costo.subtract(precio).setScale(2, RoundingMode.HALF_UP), x.ganancia().negate());
                })
                .sorted(Comparator.comparing(FilaVendidoBajoCosto::perdidaTotal).reversed())
                .toList();
        return new MargenNegativoResponse(vendidos, preciosBajoCosto(sede));
    }

    /** PS4-12: mismo criterio que el aviso al editar precios ({@link ReglasInventario#bajoCosto}). */
    List<FilaPrecioBajoCosto> preciosBajoCosto(Long sede) {
        BigDecimal igv = igv();
        List<FilaPrecioBajoCosto> lista = new ArrayList<>();
        for (var f : repo.precios(sede)) {
            boolean venta = ReglasInventario.bajoCosto(f.precioVenta(), f.costo(), igv);
            boolean mayorista = ReglasInventario.bajoCosto(f.precioMayorista(), f.costo(), igv);
            if (!venta && !mayorista) {
                continue;
            }
            BigDecimal pv = f.precioVenta() == null ? null : ReglasInventario.sinIgv(f.precioVenta(), igv);
            BigDecimal pm = f.precioMayorista() == null ? null : ReglasInventario.sinIgv(f.precioMayorista(), igv);
            BigDecimal peor = mayorista ? pm : pv; // el mayorista siempre es menor que el de venta (PS2-5)
            lista.add(new FilaPrecioBajoCosto(f.codigo(), f.nombre(), f.sede(), pv, pm, dinero(f.costo()),
                    dinero(f.costo().subtract(peor))));
        }
        lista.sort(Comparator.comparing(FilaPrecioBajoCosto::perdidaUnidad).reversed());
        return lista;
    }

    // =====================================================================
    // HU7.8 · Alertas
    // =====================================================================

    @Transactional(readOnly = true)
    public List<Alerta> alertas(LocalDate desde, LocalDate hasta, Long sedeId, EmpleadoAutenticado actor) {
        Long sede = alcance(actor, sedeId);
        Periodo p = periodo(desde, hasta);
        List<Alerta> lista = new ArrayList<>();

        int stock = repo.stockBajo(sede);
        if (stock > 0) {
            lista.add(new Alerta("STOCK_BAJO", "MEDIO", stock,
                    stock + (stock == 1 ? " producto con" : " productos con") + " stock en o por debajo del mínimo", "productos"));
        }
        int precios = preciosBajoCosto(sede).size();
        if (precios > 0) {
            lista.add(new Alerta("PRECIO_BAJO_COSTO", "ALTO", precios,
                    precios + (precios == 1 ? " precio" : " precios") + " por debajo del costo promedio", "productos"));
        }
        var faltantes = repo.faltantes(ini(p), fin(p), sede);
        if (faltantes.cajas() > 0) {
            lista.add(new Alerta("FALTANTE_CAJA", "ALTO", faltantes.cajas(), faltantes.cajas()
                    + (faltantes.cajas() == 1 ? " cierre de caja" : " cierres de caja") + " con faltante (S/ "
                    + dinero(faltantes.monto()) + " en el periodo)", "cajas"));
        }
        int comprobantes = repo.comprobantesConProblema(INTENTOS_ALERTA, sede);
        if (comprobantes > 0) {
            lista.add(new Alerta("COMPROBANTES", "ALTO", comprobantes, comprobantes
                    + (comprobantes == 1 ? " comprobante rechazado" : " comprobantes rechazados")
                    + " o sin enviar a SUNAT tras " + INTENTOS_ALERTA + " intentos", "comprobantes"));
        }
        LocalDate hoy = LocalDate.now(reloj);
        List<String> sinVentas = repo.sedesSinVentas(hoy.atStartOfDay(), hoy.plusDays(1).atStartOfDay(), sede);
        if (!sinVentas.isEmpty()) {
            lista.add(new Alerta("SEDE_SIN_VENTAS", "MEDIO", sinVentas.size(),
                    "Sin ventas hoy: " + String.join(", ", sinVentas), "ventas"));
        }
        return lista;
    }
}
