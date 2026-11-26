package com.ferrecorp.controller;

import com.ferrecorp.dto.InventarioDtos.ProveedorRequest;
import com.ferrecorp.dto.InventarioDtos.ProveedorResponse;
import com.ferrecorp.service.ProveedorService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Proveedores, solo para el Encargado (RF09). */
@RestController
@RequestMapping("/api/proveedores")
public class ProveedorController {

    private final ProveedorService servicio;

    public ProveedorController(ProveedorService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public List<ProveedorResponse> listar() {
        return servicio.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProveedorResponse registrar(@Valid @RequestBody ProveedorRequest datos) {
        return servicio.registrar(datos);
    }

    @PatchMapping("/{id}/baja")
    public ProveedorResponse darDeBaja(@PathVariable Long id) {
        return servicio.darDeBaja(id);
    }
}
