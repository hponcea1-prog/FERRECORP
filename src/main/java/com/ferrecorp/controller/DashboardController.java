package com.ferrecorp.controller;

import com.ferrecorp.dto.DashboardDtos.*;
import com.ferrecorp.repository.DashboardRepository.Agrupar;
import com.ferrecorp.security.EmpleadoAutenticado;
import com.ferrecorp.service.DashboardService;
import com.ferrecorp.service.DashboardService.OrdenTop;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/**
 * Dashboard del dueño (Sprint 7, C30). Solo el Encargado (SecurityConfig); el de sede ve solo la suya (PS7-1).
 * Sin fechas, el periodo es el mes actual (PS7-5).
 */
@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final DashboardService servicio;

    public DashboardController(DashboardService servicio) {
        this.servicio = servicio;
    }

    @GetMapping("/resumen")
    public ResumenResponse resumen(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                   @RequestParam(required = false) Long sedeId,
                                   @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.resumen(desde, hasta, sedeId, actual);
    }

    /** HU7.2: {@code agrupar} = sede, vendedor, cajero, caja, metodo o comprobante. */
    @GetMapping("/ingresos")
    public List<FilaGrupo> ingresos(@RequestParam Agrupar agrupar,
                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                    @RequestParam(required = false) Long sedeId,
                                    @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.ingresos(agrupar, desde, hasta, sedeId, actual);
    }

    @GetMapping("/tendencia")
    public TendenciaResponse tendencia(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                       @RequestParam(required = false) Long sedeId,
                                       @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.tendencia(desde, hasta, sedeId, actual);
    }

    @GetMapping("/horas")
    public List<CeldaHora> horas(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                 @RequestParam(required = false) Long sedeId,
                                 @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.horas(desde, hasta, sedeId, actual);
    }

    /** HU7.5: {@code orden} = unidades, ingresos o ganancia. */
    @GetMapping("/productos/top")
    public List<FilaProducto> top(@RequestParam(defaultValue = "UNIDADES") OrdenTop orden,
                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                  @RequestParam(required = false) Long sedeId,
                                  @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.top(orden, desde, hasta, sedeId, actual);
    }

    @GetMapping("/productos/menos")
    public List<FilaProducto> menos(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                    @RequestParam(required = false) Long sedeId,
                                    @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.menos(desde, hasta, sedeId, actual);
    }

    /** HU7.6 / PS7-9: {@code dias} = 7, 15, 30, 60 o 90. */
    @GetMapping("/productos/sin-ventas")
    public List<FilaSinVentas> sinVentas(@RequestParam(defaultValue = "30") int dias,
                                         @RequestParam(required = false) Long sedeId,
                                         @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.sinVentas(dias, sedeId, actual);
    }

    @GetMapping("/productos/margen-negativo")
    public MargenNegativoResponse margenNegativo(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) Long sedeId,
            @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.margenNegativo(desde, hasta, sedeId, actual);
    }

    @GetMapping("/alertas")
    public List<Alerta> alertas(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                @RequestParam(required = false) Long sedeId,
                                @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.alertas(desde, hasta, sedeId, actual);
    }
}
