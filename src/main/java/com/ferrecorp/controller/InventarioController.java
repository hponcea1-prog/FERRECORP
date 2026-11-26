package com.ferrecorp.controller;

import com.ferrecorp.dto.InventarioDtos.*;
import com.ferrecorp.security.EmpleadoAutenticado;
import com.ferrecorp.service.InventarioService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Ingresos de mercadería, ajustes y kardex, solo para el Encargado (CU26, C18, RNF05). */
@RestController
@RequestMapping("/api/inventario")
public class InventarioController {

    private final InventarioService servicio;

    public InventarioController(InventarioService servicio) {
        this.servicio = servicio;
    }

    @GetMapping("/ingresos")
    public List<IngresoResponse> historial(@RequestParam(required = false) Long sedeId,
                                           @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.historialIngresos(sedeId, actual);
    }

    /** HU2.8: vista previa del costo promedio y del PVP sugerido. No guarda nada. */
    @PostMapping("/ingresos/simular")
    public SimulacionIngresoResponse simular(@Valid @RequestBody IngresoRequest datos,
                                             @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.simular(datos, actual);
    }

    /** CU26. */
    @PostMapping("/ingresos")
    @ResponseStatus(HttpStatus.CREATED)
    public IngresoRegistradoResponse registrar(@Valid @RequestBody IngresoRequest datos,
                                               @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.registrarIngreso(datos, actual);
    }

    /** C18. */
    @PostMapping("/ajustes")
    @ResponseStatus(HttpStatus.CREATED)
    public MovimientoResponse ajustar(@Valid @RequestBody AjusteRequest datos,
                                      @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.ajustar(datos, actual);
    }

    /** HU2.10. */
    @GetMapping("/kardex")
    public List<MovimientoResponse> kardex(@RequestParam Long productoId,
                                           @RequestParam(required = false) Long sedeId,
                                           @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.kardex(productoId, sedeId, actual);
    }
}
