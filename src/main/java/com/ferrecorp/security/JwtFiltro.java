package com.ferrecorp.security;

import com.ferrecorp.model.Empleado;
import com.ferrecorp.repository.EmpleadoRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Lee el token de la cabecera {@code Authorization: Bearer ...} (RF03).
 * Si es válido y el empleado sigue activo, autentica la petición y devuelve un token
 * renovado en la cabecera {@value #CABECERA_TOKEN_NUEVO} (T4).
 * Se consulta la base en cada petición para que una baja (CU19) surta efecto de inmediato.
 */
public class JwtFiltro extends OncePerRequestFilter {

    public static final String CABECERA_TOKEN_NUEVO = "X-Token-Renovado";

    private final JwtService jwtService;
    private final EmpleadoRepository empleados;

    public JwtFiltro(JwtService jwtService, EmpleadoRepository empleados) {
        this.jwtService = jwtService;
        this.empleados = empleados;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta, FilterChain cadena)
            throws ServletException, IOException {
        String cabecera = peticion.getHeader("Authorization");
        if (cabecera != null && cabecera.startsWith("Bearer ")) {
            jwtService.validar(cabecera.substring(7))
                    .flatMap(empleados::findById)
                    .filter(Empleado::isActivo)
                    .ifPresent(empleado -> {
                        var autoridad = new SimpleGrantedAuthority("ROLE_" + empleado.getRol().name());
                        var autenticacion = new UsernamePasswordAuthenticationToken(
                                EmpleadoAutenticado.de(empleado), null, List.of(autoridad));
                        SecurityContextHolder.getContext().setAuthentication(autenticacion);
                        respuesta.setHeader(CABECERA_TOKEN_NUEVO, jwtService.generar(empleado));
                    });
        }
        cadena.doFilter(peticion, respuesta);
    }
}
