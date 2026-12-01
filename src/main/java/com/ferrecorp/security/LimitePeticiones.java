package com.ferrecorp.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * C38: límite de peticiones a la API (idea tomada de la versión de un integrante, corregida tras las pruebas).
 * Cuenta por IP y, si hay sesión, también por empleado, en ventanas fijas de 1 minuto.
 * Al pasarse responde 429 con la cabecera {@code Retry-After}.
 * <ul>
 *   <li>La IP es {@code getRemoteAddr()}: no se lee {@code X-Forwarded-For} a mano, porque cualquiera puede inventarla.
 *       En el perfil «publico» Spring ya la reemplaza por la IP real que informa el túnel (C29).</li>
 *   <li>Se limpian los contadores vencidos para que la memoria no crezca sin fin.</li>
 *   <li>Solo cubre {@code /api/}; las pantallas y archivos estáticos no se limitan.</li>
 * </ul>
 */
public class LimitePeticiones extends OncePerRequestFilter {

    static final long VENTANA_MS = Duration.ofMinutes(1).toMillis();

    private final int maxPorUsuario;
    private final int maxPorIp;
    private final Clock reloj;
    private final Map<String, Contador> contadores = new ConcurrentHashMap<>();
    private volatile long proximaLimpieza;

    private static final class Contador {
        final long inicio;
        final AtomicInteger peticiones = new AtomicInteger();

        Contador(long inicio) {
            this.inicio = inicio;
        }
    }

    public LimitePeticiones(int maxPorUsuario, int maxPorIp, Clock reloj) {
        if (maxPorUsuario < 1 || maxPorIp < 1) {
            throw new IllegalArgumentException("Los límites de peticiones deben ser 1 o más");
        }
        this.maxPorUsuario = maxPorUsuario;
        this.maxPorIp = maxPorIp;
        this.reloj = reloj;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest peticion) {
        return !peticion.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta, FilterChain cadena)
            throws ServletException, IOException {
        long ahora = reloj.millis();
        limpiarSiToca(ahora);

        long espera = registrar("ip:" + peticion.getRemoteAddr(), maxPorIp, ahora);
        Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
        if (espera == 0 && autenticacion != null && autenticacion.getPrincipal() instanceof EmpleadoAutenticado empleado) {
            espera = registrar("empleado:" + empleado.id(), maxPorUsuario, ahora);
        }
        if (espera > 0) {
            respuesta.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            respuesta.setHeader("Retry-After", String.valueOf(espera));
            respuesta.setContentType(MediaType.APPLICATION_JSON_VALUE);
            respuesta.setCharacterEncoding("UTF-8");
            respuesta.getWriter().write("{\"mensaje\":\"Demasiadas peticiones seguidas. Espere " + espera
                    + " segundo(s) e intente nuevamente.\"}");
            return;
        }
        cadena.doFilter(peticion, respuesta);
    }

    /** Suma una petición a la clave; devuelve 0 si puede pasar o los segundos que faltan para que se libere. */
    private long registrar(String clave, int maximo, long ahora) {
        Contador c = contadores.compute(clave, (k, actual) ->
                actual == null || ahora - actual.inicio >= VENTANA_MS ? new Contador(ahora) : actual);
        if (c.peticiones.incrementAndGet() <= maximo) {
            return 0;
        }
        long restanteMs = c.inicio + VENTANA_MS - ahora;
        return Math.max(1, (restanteMs + 999) / 1000);
    }

    /** Una vez por minuto borra los contadores cuya ventana ya terminó. */
    private void limpiarSiToca(long ahora) {
        if (ahora < proximaLimpieza) {
            return;
        }
        proximaLimpieza = ahora + VENTANA_MS;
        contadores.values().removeIf(c -> ahora - c.inicio >= VENTANA_MS);
    }

    /** Para las pruebas: cuántos contadores hay en memoria. */
    int contadoresEnMemoria() {
        return contadores.size();
    }
}
