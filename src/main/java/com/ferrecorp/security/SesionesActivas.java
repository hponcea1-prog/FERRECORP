package com.ferrecorp.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Una sola sesión abierta por usuario (C31). En memoria: si el sistema se reinicia, todas las sesiones se cierran.
 *
 * <p>Una sesión sigue «abierta» hasta que el usuario cierra sesión o pasan los minutos de inactividad (RNF04)
 * sin ninguna petición. Mientras tanto, nadie más puede entrar con ese usuario.
 */
@Component
public class SesionesActivas {

    private record Sesion(String id, Instant ultimaActividad) {
    }

    private final Map<Long, Sesion> sesiones = new ConcurrentHashMap<>();
    private final Clock reloj;

    @Autowired // hay dos constructores: Spring usa este
    public SesionesActivas() {
        this(Clock.systemUTC());
    }

    SesionesActivas(Clock reloj) {
        this.reloj = reloj;
    }

    private boolean vigente(Sesion s, Duration ventana, Instant ahora) {
        return s != null && s.ultimaActividad().plus(ventana).isAfter(ahora);
    }

    /**
     * Abre una sesión si el usuario no tiene otra vigente. Devuelve su identificador, o vacío si ya hay una abierta.
     * Es atómico: dos inicios de sesión simultáneos no pueden ganar los dos.
     */
    public Optional<String> abrir(Long empleadoId, Duration ventana) {
        Instant ahora = reloj.instant();
        String nueva = UUID.randomUUID().toString();
        Sesion resultado = sesiones.compute(empleadoId,
                (id, actual) -> vigente(actual, ventana, ahora) ? actual : new Sesion(nueva, ahora));
        return resultado.id().equals(nueva) ? Optional.of(nueva) : Optional.empty();
    }

    /** Minutos (redondeados hacia arriba) hasta que la sesión vigente del usuario venza por inactividad. */
    public long minutosRestantes(Long empleadoId, Duration ventana) {
        Sesion s = sesiones.get(empleadoId);
        Instant ahora = reloj.instant();
        if (!vigente(s, ventana, ahora)) {
            return 0;
        }
        long segundos = Duration.between(ahora, s.ultimaActividad().plus(ventana)).toSeconds();
        return Math.max(1, (segundos + 59) / 60);
    }

    /**
     * ¿El token pertenece a la sesión abierta y sigue vigente? Si es así, cuenta como actividad.
     * Una sesión vencida se descarta.
     */
    public boolean usar(Long empleadoId, String sesionId, Duration ventana) {
        if (sesionId == null) {
            return false;
        }
        Instant ahora = reloj.instant();
        boolean[] ok = {false};
        sesiones.computeIfPresent(empleadoId, (id, actual) -> {
            if (!vigente(actual, ventana, ahora)) {
                return null; // venció: se libera el usuario
            }
            if (actual.id().equals(sesionId)) {
                ok[0] = true;
                return new Sesion(actual.id(), ahora);
            }
            return actual;
        });
        return ok[0];
    }

    /** C35: cierra la sesión que tenga abierta el usuario, sea cual sea (por ejemplo, al cambiar su contraseña). */
    public void cerrarDe(Long empleadoId) {
        sesiones.remove(empleadoId);
    }

    /** Cierra la sesión (botón «Cerrar sesión»). Solo si es la sesión vigente de ese usuario. */
    public void cerrar(Long empleadoId, String sesionId) {
        sesiones.computeIfPresent(empleadoId, (id, actual) -> actual.id().equals(sesionId) ? null : actual);
    }
}
