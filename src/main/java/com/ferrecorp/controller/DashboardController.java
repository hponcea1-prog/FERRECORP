package com.ferrecorp.controller;

import com.ferrecorp.dto.DashboardDtos.*;
import com.ferrecorp.repository.DashboardRepository.Agrupar;
import com.ferrecorp.security.EmpleadoAutenticado;
import com.ferrecorp.service.CacheCorta;
import com.ferrecorp.service.DashboardService;
import com.ferrecorp.service.DashboardService.OrdenTop;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

/**
 * Dashboard del dueño (Sprint 7, C30). Solo el Encargado (SecurityConfig); el de sede ve solo la suya (PS7-1).
 * Sin fechas, el periodo es el mes actual (PS7-5).
 */
@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final DashboardService servicio;
    /**
     * C39: cada respuesta se guarda 30 s. El panel pide 9 consultas pesadas a la vez y suele recargarse;
     * así los números pueden tener hasta 30 s de antigüedad. La clave incluye la sede que el empleado puede ver.
     */
    private final CacheCorta<List<Object>, Object> cache = new CacheCorta<>(Duration.ofSeconds(30), 500);

    public DashboardController(DashboardService servicio) {
        this.servicio = servicio;
    }

    @GetMapping("/resumen")
    public ResumenResponse resumen(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                   @RequestParam(required = false) Long sedeId,
                                   @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return guardado(actual, sedeId, () -> servicio.resumen(desde, hasta, sedeId, actual), "resumen", desde, hasta);
    }

    /** HU7.2: {@code agrupar} = sede, vendedor, cajero, caja, metodo o comprobante. */
    @GetMapping("/ingresos")
    public List<FilaGrupo> ingresos(@RequestParam Agrupar agrupar,
                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                    @RequestParam(required = false) Long sedeId,
                                    @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return guardado(actual, sedeId, () -> servicio.ingresos(agrupar, desde, hasta, sedeId, actual), "ingresos", agrupar, desde, hasta);
    }

    @GetMapping("/tendencia")
    public TendenciaResponse tendencia(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                       @RequestParam(required = false) Long sedeId,
                                       @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return guardado(actual, sedeId, () -> servicio.tendencia(desde, hasta, sedeId, actual), "tendencia", desde, hasta);
    }

    @GetMapping("/horas")
    public List<CeldaHora> horas(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                 @RequestParam(required = false) Long sedeId,
                                 @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return guardado(actual, sedeId, () -> servicio.horas(desde, hasta, sedeId, actual), "horas", desde, hasta);
    }

    /** HU7.5: {@code orden} = unidades, ingresos o ganancia. */
    @GetMapping("/productos/top")
    public List<FilaProducto> top(@RequestParam(defaultValue = "UNIDADES") OrdenTop orden,
                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                  @RequestParam(required = false) Long sedeId,
                                  @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return guardado(actual, sedeId, () -> servicio.top(orden, desde, hasta, sedeId, actual), "top", orden, desde, hasta);
    }

    @GetMapping("/productos/menos")
    public List<FilaProducto> menos(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                    @RequestParam(required = false) Long sedeId,
                                    @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return guardado(actual, sedeId, () -> servicio.menos(desde, hasta, sedeId, actual), "menos", desde, hasta);
    }

    /** HU7.6 / PS7-9: {@code dias} = 7, 15, 30, 60 o 90. */
    @GetMapping("/productos/sin-ventas")
    public List<FilaSinVentas> sinVentas(@RequestParam(defaultValue = "30") int dias,
                                         @RequestParam(required = false) Long sedeId,
                                         @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return guardado(actual, sedeId, () -> servicio.sinVentas(dias, sedeId, actual), "sinVentas", dias);
    }

    @GetMapping("/productos/margen-negativo")
    public MargenNegativoResponse margenNegativo(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) Long sedeId,
            @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return guardado(actual, sedeId, () -> servicio.margenNegativo(desde, hasta, sedeId, actual), "margenNegativo", desde, hasta);
    }

    @GetMapping("/alertas")
    public List<Alerta> alertas(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                @RequestParam(required = false) Long sedeId,
                                @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return guardado(actual, sedeId, () -> servicio.alertas(desde, hasta, sedeId, actual), "alertas", desde, hasta);
    }

    /** Devuelve la respuesta guardada para estos filtros y este alcance de sede, o la calcula. */
    @SuppressWarnings("unchecked")
    private <T> T guardado(EmpleadoAutenticado actor, Long sedeId, Supplier<T> calcular, Object... filtros) {
        List<Object> clave = new ArrayList<>(Arrays.asList(filtros));
        clave.add(actor.esGeneral() ? sedeId : actor.sedeId()); // PS7-1: el de sede solo comparte caché con su sede
        return (T) cache.obtener(clave, calcular::get);
    }
}
