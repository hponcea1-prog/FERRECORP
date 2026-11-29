package com.ferrecorp.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

/** C31: una sola sesión abierta por usuario. */
class SesionesActivasTest {

    static final Duration CINCO_MIN = Duration.ofMinutes(5);

    /** Reloj que se adelanta a mano. */
    static class RelojMovil extends Clock {
        Instant ahora = Instant.parse("2026-11-29T20:00:00Z");
        @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId z) { return this; }
        @Override public Instant instant() { return ahora; }
    }

    @Test
    void conUnaSesionAbiertaNadieMasEntraConEseUsuario() {
        SesionesActivas s = new SesionesActivas(new RelojMovil());
        var primera = s.abrir(7L, CINCO_MIN);
        assertThat(primera).isPresent();
        assertThat(s.abrir(7L, CINCO_MIN)).isEmpty();             // el segundo inicio se rechaza
        assertThat(s.minutosRestantes(7L, CINCO_MIN)).isEqualTo(5);
        assertThat(s.abrir(8L, CINCO_MIN)).isPresent();          // otro usuario no se afecta
    }

    @Test
    void alCerrarSesionSePuedeVolverAEntrar() {
        SesionesActivas s = new SesionesActivas(new RelojMovil());
        String id = s.abrir(7L, CINCO_MIN).orElseThrow();
        s.cerrar(7L, "otra-sesion");                                 // un id ajeno no cierra nada
        assertThat(s.abrir(7L, CINCO_MIN)).isEmpty();
        s.cerrar(7L, id);
        assertThat(s.abrir(7L, CINCO_MIN)).isPresent();
    }

    @Test
    void laActividadMantieneLaSesionYLaInactividadLaLibera() { // RNF04
        RelojMovil reloj = new RelojMovil();
        SesionesActivas s = new SesionesActivas(reloj);
        String id = s.abrir(7L, CINCO_MIN).orElseThrow();

        reloj.ahora = reloj.ahora.plus(Duration.ofMinutes(4));
        assertThat(s.usar(7L, id, CINCO_MIN)).isTrue();             // actividad a los 4 min: sigue abierta
        reloj.ahora = reloj.ahora.plus(Duration.ofMinutes(4));
        assertThat(s.abrir(7L, CINCO_MIN)).isEmpty();               // 8 min desde el inicio, 4 desde la última acción

        reloj.ahora = reloj.ahora.plus(Duration.ofMinutes(2));      // 6 min sin actividad
        assertThat(s.usar(7L, id, CINCO_MIN)).isFalse();            // el token viejo ya no sirve
        assertThat(s.abrir(7L, CINCO_MIN)).isPresent();             // y el usuario queda libre
    }

    @Test
    void unTokenDeOtraSesionNoSirve() {
        SesionesActivas s = new SesionesActivas(new RelojMovil());
        s.abrir(7L, CINCO_MIN);
        assertThat(s.usar(7L, "token-de-otra-sesion", CINCO_MIN)).isFalse();
        assertThat(s.usar(7L, null, CINCO_MIN)).isFalse();          // tokens antiguos sin sesión
        assertThat(s.usar(9L, "x", CINCO_MIN)).isFalse();           // usuario sin sesión
    }
}
