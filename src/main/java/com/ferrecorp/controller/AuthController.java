package com.ferrecorp.controller;

import com.ferrecorp.dto.Dtos.EmpleadoResponse;
import com.ferrecorp.dto.Dtos.LoginRequest;
import com.ferrecorp.dto.Dtos.LoginResponse;
import com.ferrecorp.security.EmpleadoAutenticado;
import com.ferrecorp.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Inicio de sesión (CU01) y datos del empleado conectado. */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest datos) {
        return authService.iniciarSesion(datos.usuario(), datos.password());
    }

    /** Devuelve el empleado del token. También sirve para renovar la sesión mientras hay actividad (T4). */
    @GetMapping("/yo")
    public EmpleadoResponse yo(@AuthenticationPrincipal EmpleadoAutenticado actual) {
        return authService.datosDe(actual.id());
    }
}
