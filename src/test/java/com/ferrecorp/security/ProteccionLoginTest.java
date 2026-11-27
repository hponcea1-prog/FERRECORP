package com.ferrecorp.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

/** C29: freno contra fuerza bruta en el inicio de sesión. */
class ProteccionLoginTest {

    /** Reloj que se adelanta a mano. */
    static class RelojMovil extends Clock {
        Instant ahora = Instant.parse("2026-11-26T20:00:00Z");
        @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId z) { return this; }
        @Override public Instant instant() { return ahora; }
    }

    @Test
    void cincoFallosBloqueanAlUsuarioQuinceMinutos() {
        RelojMovil reloj = new RelojMovil();
        ProteccionLogin p = new ProteccionLogin(5, 20, Duration.ofMinutes(15), reloj);
        for (int i = 0; i < 4; i++) {
            p.registrarFallo("Caja1", "1.1.1.1");
        }
        assertThat(p.minutosBloqueado("caja1", "1.1.1.1")).isZero();          // 4 fallos: aún puede
        p.registrarFallo("CAJA1", "2.2.2.2");                                    // 5.º (sin importar mayúsculas ni IP)
        assertThat(p.minutosBloqueado("caja1", "3.3.3.3")).isEqualTo(15);
        assertThat(p.minutosBloqueado("otro", "3.3.3.3")).isZero();             // otros usuarios no se afectan

        reloj.ahora = reloj.ahora.plus(Duration.ofMinutes(15)).plusSeconds(1);  // pasa el bloqueo
        assertThat(p.minutosBloqueado("caja1", "3.3.3.3")).isZero();
    }

    @Test
    void unaIpQuePruebaMuchosUsuariosSeBloquea() {
        ProteccionLogin p = new ProteccionLogin(5, 20, Duration.ofMinutes(15), new RelojMovil());
        for (int i = 0; i < 20; i++) {
            p.registrarFallo("usuario" + i, "9.9.9.9");                          // 1 fallo por usuario: ninguno se bloquea
        }
        assertThat(p.minutosBloqueado("nuevo", "9.9.9.9")).isEqualTo(15);       // pero la IP sí
        assertThat(p.minutosBloqueado("nuevo", "8.8.8.8")).isZero();
    }

    @Test
    void unInicioCorrectoLimpiaLosFallosDelUsuario() {
        ProteccionLogin p = new ProteccionLogin(5, 20, Duration.ofMinutes(15), new RelojMovil());
        for (int i = 0; i < 4; i++) {
            p.registrarFallo("ana", "1.1.1.1");
        }
        p.registrarExito("ana");
        p.registrarFallo("ana", "1.1.1.1");
        assertThat(p.minutosBloqueado("ana", "5.5.5.5")).isZero();              // vuelve a contar desde 1
    }
}
