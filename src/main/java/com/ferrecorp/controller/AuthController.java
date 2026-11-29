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
    public LoginResponse login(@Valid @RequestBody LoginRequest datos, jakarta.servlet.http.HttpServletRequest peticion) {
        // Detrás del túnel, Spring toma la IP real del cliente de la cabecera X-Forwarded-For (perfil «publico»).
        return authService.iniciarSesion(datos.usuario(), datos.password(), peticion.getRemoteAddr());
    }

    /** C31: cierra la sesión en el servidor para que el usuario pueda volver a entrar desde otro equipo. */
    @PostMapping("/logout")
    @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void logout(@RequestHeader(value = "Authorization", required = false) String cabecera) {
        if (cabecera != null && cabecera.startsWith("Bearer ")) {
            authService.cerrarSesion(cabecera.substring(7));
        }
    }

    /** Devuelve el empleado del token. También sirve para renovar la sesión mientras hay actividad (T4). */
    @GetMapping("/yo")
    public EmpleadoResponse yo(@AuthenticationPrincipal EmpleadoAutenticado actual) {
        return authService.datosDe(actual.id());
    }
}
