package com.ferrecorp.controller;

import com.ferrecorp.dto.CajaDtos.*;
import com.ferrecorp.security.EmpleadoAutenticado;
import com.ferrecorp.service.SesionCajaService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Caja del Cajero: abrir, pausar, reanudar y cerrar (CU21, CU22, C08, C10). */
@RestController
@RequestMapping("/api/mi-caja")
public class MiCajaController {

    private final SesionCajaService servicio;

    public MiCajaController(SesionCajaService servicio) {
        this.servicio = servicio;
    }

    /** 200 con la sesión abierta o pausada; 204 si el cajero no tiene caja abierta. */
    @GetMapping
    public ResponseEntity<SesionResponse> actual(@AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.miSesion(actual).map(ResponseEntity::ok).orElse(ResponseEntity.noContent().build());
    }

    @GetMapping("/disponibles")
    public List<CajaDisponibleResponse> disponibles(@AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.disponibles(actual);
    }

    @PostMapping("/abrir")
    public SesionResponse abrir(@Valid @RequestBody AperturaRequest datos, @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.abrir(datos, actual);
    }

    @PostMapping("/pausar")
    public SesionResponse pausar(@Valid @RequestBody PausaRequest datos, @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.pausar(datos.motivo(), actual);
    }

    @PostMapping("/reanudar")
    public SesionResponse reanudar(@AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.reanudar(actual);
    }

    @PostMapping("/cerrar")
    public SesionResponse cerrar(@Valid @RequestBody CierreRequest datos, @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.cerrar(datos, actual);
    }
}
