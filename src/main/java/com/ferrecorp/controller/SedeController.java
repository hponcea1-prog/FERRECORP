package com.ferrecorp.controller;

import com.ferrecorp.dto.Dtos.RegistroSedeRequest;
import com.ferrecorp.dto.Dtos.SedeResponse;
import com.ferrecorp.security.EmpleadoAutenticado;
import com.ferrecorp.service.SedeService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Sedes del negocio (C09), solo para el Encargado. */
@RestController
@RequestMapping("/api/sedes")
public class SedeController {

    private final SedeService servicio;

    public SedeController(SedeService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public List<SedeResponse> listar() {
        return servicio.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SedeResponse registrar(@Valid @RequestBody RegistroSedeRequest datos,
                                  @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.registrar(datos, actual);
    }
}
