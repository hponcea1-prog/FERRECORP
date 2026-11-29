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

    static final String DEMASIADOS_INTENTOS = "Demasiados intentos fallidos. Espere %d minuto(s) o pida ayuda al Encargado";
    static final String SESION_ABIERTA = "Este usuario ya tiene una sesión abierta en otro equipo o navegador. "
            + "Ciérrela allí o espere %d minuto(s) sin actividad";

    private final EmpleadoRepository empleados;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final com.ferrecorp.security.ProteccionLogin proteccion;
    private final com.ferrecorp.security.SesionesActivas sesiones;
    /** Hash de relleno: si el usuario no existe se verifica igual, para que el tiempo de respuesta no lo delate. */
    private final String hashDeRelleno;

    public AuthService(EmpleadoRepository empleados, PasswordEncoder passwordEncoder, JwtService jwtService,
                       com.ferrecorp.security.ProteccionLogin proteccion,
                       com.ferrecorp.security.SesionesActivas sesiones) {
        this.empleados = empleados;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.proteccion = proteccion;
        this.sesiones = sesiones;
        this.hashDeRelleno = passwordEncoder.encode("relleno-" + java.util.UUID.randomUUID());
    }

    @Transactional(readOnly = true)
    public LoginResponse iniciarSesion(String usuario, String password, String ip) {
        // C29: freno contra fuerza bruta. Se revisa antes de la contraseña: bloqueado es bloqueado.
        long minutos = proteccion.minutosBloqueado(usuario, ip);
        if (minutos > 0) {
            throw new NegocioException(HttpStatus.TOO_MANY_REQUESTS, String.format(DEMASIADOS_INTENTOS, minutos));
        }

        // CU01 paso 3 / flujo 3.1: el mismo mensaje si no existe el usuario o la contraseña no coincide.
        java.util.Optional<Empleado> encontrado = empleados.findByUsuario(usuario.trim());
        boolean correcta = passwordEncoder.matches(password,
                encontrado.map(Empleado::getPasswordHash).orElse(hashDeRelleno));
        if (encontrado.isEmpty() || !correcta) {
            proteccion.registrarFallo(usuario, ip);
            throw new NegocioException(HttpStatus.UNAUTHORIZED, CREDENCIALES_INCORRECTAS);
        }
        Empleado empleado = encontrado.get();
        proteccion.registrarExito(usuario);

        // CU01 paso 4 / flujo 4.1. Se revisa después de la contraseña para no revelar qué usuarios existen.
        if (!empleado.isActivo()) {
            throw new NegocioException(HttpStatus.FORBIDDEN, CUENTA_DESACTIVADA);
        }

        // C31: una sola sesión por usuario. Se revisa después de la contraseña: solo quien la sabe se entera.
        var ventana = jwtService.ventanaInactividad();
        String sesionId = sesiones.abrir(empleado.getId(), ventana)
                .orElseThrow(() -> new NegocioException(HttpStatus.CONFLICT,
                        String.format(SESION_ABIERTA, sesiones.minutosRestantes(empleado.getId(), ventana))));

        // CU01 paso 5: token que identifica al usuario, su rol y su sesión.
        return new LoginResponse(jwtService.generar(empleado, sesionId), EmpleadoResponse.de(empleado),
                jwtService.minutosInactividad());
    }

    /** C31: «Cerrar sesión» libera al usuario de inmediato. Un token inválido o vencido no hace nada. */
    public void cerrarSesion(String token) {
        jwtService.validar(token).ifPresent(t -> sesiones.cerrar(t.empleadoId(), t.sesionId()));
    }

    /** Datos del empleado conectado. */
    @Transactional(readOnly = true)
    public EmpleadoResponse datosDe(Long empleadoId) {
        return empleados.findById(empleadoId)
                .map(EmpleadoResponse::de)
                .orElseThrow(() -> new NegocioException(HttpStatus.UNAUTHORIZED, "Su sesión expiró o no ha iniciado sesión"));
    }
}
