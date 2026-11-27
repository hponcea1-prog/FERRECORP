package com.ferrecorp.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Freno contra adivinar contraseñas por fuerza bruta (C29).
 * <ul>
 *   <li>Por usuario: 5 intentos fallidos seguidos → ese usuario queda bloqueado 15 minutos.</li>
 *   <li>Por dirección IP: 20 intentos fallidos → esa IP queda bloqueada 15 minutos (frena a quien prueba
 *       muchos usuarios distintos).</li>
 * </ul>
 * Los contadores viven en memoria: se reinician al reiniciar el sistema. Un inicio de sesión correcto
 * limpia el contador del usuario.
 */
@Component
public class ProteccionLogin {

    private static final Logger log = LoggerFactory.getLogger(ProteccionLogin.class);

    private record Registro(int fallos, Instant primerFallo, Instant bloqueadoHasta) {
    }

    private final Map<String, Registro> porUsuario = new ConcurrentHashMap<>();
    private final Map<String, Registro> porIp = new ConcurrentHashMap<>();
    private final int maxUsuario;
    private final int maxIp;
    private final Duration ventana;
    private final Clock reloj;

    @Autowired // hay dos constructores: Spring usa este
    public ProteccionLogin(@Value("${ferrecorp.login.max-intentos-usuario:5}") int maxUsuario,
                           @Value("${ferrecorp.login.max-intentos-ip:20}") int maxIp,
                           @Value("${ferrecorp.login.bloqueo-minutos:15}") int minutos) {
        this(maxUsuario, maxIp, Duration.ofMinutes(minutos), Clock.systemUTC());
    }

    ProteccionLogin(int maxUsuario, int maxIp, Duration ventana, Clock reloj) {
        this.maxUsuario = maxUsuario;
        this.maxIp = maxIp;
        this.ventana = ventana;
        this.reloj = reloj;
    }

    /** Minutos que faltan si el usuario o la IP están bloqueados; 0 si puede intentar. */
    public long minutosBloqueado(String usuario, String ip) {
        Instant ahora = reloj.instant();
        long u = restante(porUsuario.get(clave(usuario)), ahora);
        long i = restante(porIp.get(ip), ahora);
        return Math.max(u, i);
    }

    public void registrarFallo(String usuario, String ip) {
        sumar(porUsuario, clave(usuario), maxUsuario, "usuario");
        sumar(porIp, ip, maxIp, "IP");
    }

    public void registrarExito(String usuario) {
        porUsuario.remove(clave(usuario));
    }

    private void sumar(Map<String, Registro> mapa, String k, int maximo, String tipo) {
        Instant ahora = reloj.instant();
        Registro r = mapa.compute(k, (key, prev) -> {
            // Un bloqueo vencido o fallos viejos (fuera de la ventana) empiezan de cero.
            if (prev == null || ahora.isAfter(prev.primerFallo().plus(ventana))
                    || (prev.bloqueadoHasta() != null && ahora.isAfter(prev.bloqueadoHasta()))) {
                return new Registro(1, ahora, maximo <= 1 ? ahora.plus(ventana) : null);
            }
            int n = prev.fallos() + 1;
            return new Registro(n, prev.primerFallo(), n >= maximo ? ahora.plus(ventana) : prev.bloqueadoHasta());
        });
        if (r.fallos() == maximo) {
            // Solo se registra el bloqueo, sin la contraseña ni datos personales.
            log.warn("Inicio de sesión bloqueado {} minutos por {} intentos fallidos ({})", ventana.toMinutes(), r.fallos(), tipo);
        }
    }

    private static long restante(Registro r, Instant ahora) {
        if (r == null || r.bloqueadoHasta() == null || !ahora.isBefore(r.bloqueadoHasta())) {
            return 0;
        }
        return Math.max(1, (Duration.between(ahora, r.bloqueadoHasta()).toSeconds() + 59) / 60);
    }

    private static String clave(String usuario) {
        return usuario == null ? "" : usuario.trim().toLowerCase(Locale.ROOT);
    }
}
