package com.ferrecorp.controller;

import com.ferrecorp.dto.FinanzasDtos.*;
import com.ferrecorp.model.Gasto;
import com.ferrecorp.security.EmpleadoAutenticado;
import com.ferrecorp.service.FinanzasService;
import com.ferrecorp.service.GastoService;
import com.ferrecorp.service.ReporteMensualService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/** Módulo de Finanzas, solo para el Encargado (RF32, D4, C15, C17). */
@RestController
@RequestMapping("/api/finanzas")
public class FinanzasController {

    private final FinanzasService finanzas;
    private final GastoService gastos;
    private final ReporteMensualService reporte;

    public FinanzasController(FinanzasService finanzas, GastoService gastos, ReporteMensualService reporte) {
        this.finanzas = finanzas;
        this.gastos = gastos;
        this.reporte = reporte;
    }

    /** RF32 / PS6-8: ganancia del periodo (por defecto, el mes en curso). */
    @GetMapping("/resumen")
    public ResumenFinancieroResponse resumen(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) Long sedeId,
            @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return finanzas.resumen(desde, hasta, sedeId, actual);
    }

    @GetMapping("/gastos")
    public List<GastoResponse> listarGastos(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) Long sedeId,
            @RequestParam(required = false) Gasto.Categoria categoria,
            @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return gastos.listar(desde, hasta, sedeId, categoria, actual);
    }

    @PostMapping("/gastos")
    @ResponseStatus(HttpStatus.CREATED)
    public GastoResponse registrarGasto(@Valid @RequestBody GastoRequest datos, @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return gastos.registrar(datos, actual);
    }

    /** PS6-7: anular un gasto con motivo (no se borra). */
    @PatchMapping("/gastos/{id}/anular")
    public GastoResponse anularGasto(@PathVariable Long id, @Valid @RequestBody MotivoRequest datos,
                                     @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return gastos.anular(id, datos.motivo(), actual);
    }

    /** C17: reporte mensual en pantalla. */
    @GetMapping("/reporte-mensual")
    public ReporteMensualResponse reporteMensual(@RequestParam int anio, @RequestParam int mes,
                                                 @RequestParam(required = false) Long sedeId,
                                                 @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return reporte.generar(anio, mes, sedeId, actual);
    }

    /** C17 / PS6-9: el mismo reporte en CSV para el contador. */
    @GetMapping("/reporte-mensual.csv")
    public ResponseEntity<byte[]> reporteMensualCsv(@RequestParam int anio, @RequestParam int mes,
                                                    @RequestParam(required = false) Long sedeId,
                                                    @AuthenticationPrincipal EmpleadoAutenticado actual) {
        ReporteMensualResponse r = reporte.generar(anio, mes, sedeId, actual);
        String nombre = String.format("ferrecorp-reporte-%d-%02d.csv", anio, mes);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + nombre + "\"")
                .contentType(new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8))
                .body(reporte.csv(r));
    }
}
