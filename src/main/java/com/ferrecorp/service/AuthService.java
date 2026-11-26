package com.ferrecorp.service;

import com.ferrecorp.dto.Dtos.EmpleadoResponse;
import com.ferrecorp.dto.Dtos.LoginResponse;
import com.ferrecorp.model.Empleado;
import com.ferrecorp.repository.EmpleadoRepository;
import com.ferrecorp.security.JwtService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Inicio de sesión (RF01, CU01). */
@Service
public class AuthService {

    static final String CREDENCIALES_INCORRECTAS = "Usuario o contraseña incorrectos";
    static final String CUENTA_DESACTIVADA = "Cuenta desactivada";

    private final EmpleadoRepository empleados;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(EmpleadoRepository empleados, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.empleados = empleados;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional(readOnly = true)
    public LoginResponse iniciarSesion(String usuario, String password) {
        // CU01 paso 3 / flujo 3.1: el mismo mensaje si no existe el usuario o la contraseña no coincide.
        Empleado empleado = empleados.findByUsuario(usuario.trim())
                .filter(e -> passwordEncoder.matches(password, e.getPasswordHash()))
                .orElseThrow(() -> new NegocioException(HttpStatus.UNAUTHORIZED, CREDENCIALES_INCORRECTAS));

        // CU01 paso 4 / flujo 4.1. Se revisa después de la contraseña para no revelar qué usuarios existen.
        if (!empleado.isActivo()) {
            throw new NegocioException(HttpStatus.FORBIDDEN, CUENTA_DESACTIVADA);
        }

        // CU01 paso 5: token que identifica al usuario y su rol.
        return new LoginResponse(jwtService.generar(empleado), EmpleadoResponse.de(empleado),
                jwtService.minutosInactividad());
    }

    /** Datos del empleado conectado. */
    @Transactional(readOnly = true)
    public EmpleadoResponse datosDe(Long empleadoId) {
        return empleados.findById(empleadoId)
                .map(EmpleadoResponse::de)
                .orElseThrow(() -> new NegocioException(HttpStatus.UNAUTHORIZED, "Su sesión expiró o no ha iniciado sesión"));
    }
}
