package com.ferrecorp.controller;

import com.ferrecorp.dto.Dtos.CambioPasswordRequest;
import com.ferrecorp.dto.Dtos.EmpleadoResponse;
import com.ferrecorp.dto.Dtos.RegistroEmpleadoRequest;
import com.ferrecorp.security.EmpleadoAutenticado;
import com.ferrecorp.service.EmpleadoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Gestión de empleados, solo para el Encargado (RF35–RF37, RNF05). */
@RestController
@RequestMapping("/api/empleados")
public class EmpleadoController {

    private final EmpleadoService servicio;

    public EmpleadoController(EmpleadoService servicio) {
        this.servicio = servicio;
    }

    /** CU18: listar y buscar por nombre. */
    @GetMapping
    public List<EmpleadoResponse> listar(@RequestParam(required = false) String nombre,
                                         @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.listar(nombre, actual);
    }

    /** CU17: registrar empleado. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EmpleadoResponse registrar(@Valid @RequestBody RegistroEmpleadoRequest datos,
                                      @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.registrar(datos, actual);
    }

    /** C35: el Encargado general cambia la contraseña de un empleado, confirmando la suya. */
    @PatchMapping("/{id}/password")
    public EmpleadoResponse cambiarPassword(@PathVariable Long id, @Valid @RequestBody CambioPasswordRequest datos,
                                            @AuthenticationPrincipal EmpleadoAutenticado actual,
                                            jakarta.servlet.http.HttpServletRequest peticion) {
        return servicio.cambiarPassword(id, datos.passwordEncargado(), datos.nuevaPassword(), actual,
                peticion.getRemoteAddr());
    }

    /** CU19: dar de baja. La confirmación (paso 2) la pide la pantalla antes de llamar aquí. */
    @PatchMapping("/{id}/baja")
    public EmpleadoResponse darDeBaja(@PathVariable Long id,
                                      @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.darDeBaja(id, actual);
    }
}
