package com.ferrecorp.controller;

import com.ferrecorp.dto.CajaDtos.CajaRequest;
import com.ferrecorp.dto.CajaDtos.CajaResponse;
import com.ferrecorp.security.EmpleadoAutenticado;
import com.ferrecorp.service.CajaService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Cajas de cada sede, solo para el Encargado (C09, HU4.1). */
@RestController
@RequestMapping("/api/cajas")
public class CajaController {

    private final CajaService servicio;

    public CajaController(CajaService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public List<CajaResponse> listar(@AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.listar(actual);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CajaResponse registrar(@Valid @RequestBody CajaRequest datos, @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.registrar(datos, actual);
    }

    @PatchMapping("/{id}/activo")
    public CajaResponse cambiarEstado(@PathVariable Long id, @RequestParam boolean valor,
                                      @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.cambiarEstado(id, valor, actual);
    }
}
