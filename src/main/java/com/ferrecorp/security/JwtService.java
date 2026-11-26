package com.ferrecorp.security;

import com.ferrecorp.model.Empleado;
import com.ferrecorp.service.ConfiguracionService;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

/**
 * Genera y valida los tokens JWT de sesión (RF03, RNF04).
 * El token vence a los N minutos (tabla configuracion, por defecto 5) y se renueva
 * en cada petición, así que la sesión solo se cierra por inactividad (T4).
 */
@Service
public class JwtService {

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);
    private static final int MINUTOS_POR_DEFECTO = 5;

    private final SecretKey clave;
    private final ConfiguracionService configuracion;

    public JwtService(@Value("${ferrecorp.jwt.secret:}") String secreto, ConfiguracionService configuracion) {
        this.configuracion = configuracion;
        if (secreto == null || secreto.isBlank()) {
            log.warn("FERRECORP_JWT_SECRET no está definida: se usa una clave aleatoria. "
                    + "Las sesiones abiertas se cerrarán cada vez que se reinicie el sistema.");
            this.clave = Jwts.SIG.HS256.key().build();
        } else {
            byte[] bytes = secreto.getBytes(StandardCharsets.UTF_8);
            if (bytes.length < 32) {
                throw new IllegalStateException("FERRECORP_JWT_SECRET debe tener al menos 32 caracteres.");
            }
            this.clave = Keys.hmacShaKeyFor(bytes);
        }
    }

    /** Minutos de inactividad permitidos antes de cerrar la sesión (RNF04). */
    public int minutosInactividad() {
        return configuracion.entero(ConfiguracionService.SESION_INACTIVIDAD_MINUTOS, MINUTOS_POR_DEFECTO);
    }

    /** Crea un token con el id del empleado como sujeto y su rol (CU01 paso 5). */
    public String generar(Empleado empleado) {
        Instant ahora = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(empleado.getId()))
                .claim("usuario", empleado.getUsuario())
                .claim("rol", empleado.getRol().name())
                .issuedAt(Date.from(ahora))
                .expiration(Date.from(ahora.plus(Duration.ofMinutes(minutosInactividad()))))
                .signWith(clave)
                .compact();
    }

    /** Devuelve el id del empleado si el token es válido y no venció. */
    public Optional<Long> validar(String token) {
        try {
            String sujeto = Jwts.parser().verifyWith(clave).build()
                    .parseSignedClaims(token)
                    .getPayload()
                    .getSubject();
            return Optional.of(Long.valueOf(sujeto));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
