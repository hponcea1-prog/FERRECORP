package com.ferrecorp.security;

import com.ferrecorp.model.Rol;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** C38: límite de peticiones por IP y por empleado. */
class LimitePeticionesTest {

    /** Reloj que se puede adelantar a mano. */
    static class RelojMovible extends Clock {
        long ms = 1_000_000;
        void avanzar(long milis) { ms += milis; }
        @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(ms); }
    }

    private final RelojMovible reloj = new RelojMovible();

    @AfterEach
    void limpiarSesion() {
        SecurityContextHolder.clearContext();
    }

    private MockHttpServletResponse pedir(LimitePeticiones filtro, String ruta, String ip, String cabeceraFalsa) throws Exception {
        MockHttpServletRequest peticion = new MockHttpServletRequest("GET", ruta);
        peticion.setRemoteAddr(ip);
        if (cabeceraFalsa != null) peticion.addHeader("X-Forwarded-For", cabeceraFalsa);
        MockHttpServletResponse respuesta = new MockHttpServletResponse();
        filtro.doFilter(peticion, respuesta, new MockFilterChain());
        return respuesta;
    }

    private void comoEmpleado(long id) {
        var empleado = new EmpleadoAutenticado(id, "usuario" + id, Rol.VENDEDOR, 1L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(empleado, null, List.of()));
    }

    @Test
    void permiteHastaElMaximoPorIpYBloqueaElSiguienteConRetryAfter() throws Exception {
        LimitePeticiones filtro = new LimitePeticiones(100, 3, reloj);
        for (int i = 0; i < 3; i++) assertThat(pedir(filtro, "/api/productos", "10.0.0.1", null).getStatus()).isEqualTo(200);

        reloj.avanzar(20_000);
        MockHttpServletResponse bloqueada = pedir(filtro, "/api/productos", "10.0.0.1", null);
        assertThat(bloqueada.getStatus()).isEqualTo(429);
        assertThat(bloqueada.getHeader("Retry-After")).isEqualTo("40");
        assertThat(bloqueada.getContentAsString()).contains("Demasiadas peticiones");
        // Otra IP no se ve afectada
        assertThat(pedir(filtro, "/api/productos", "10.0.0.2", null).getStatus()).isEqualTo(200);
    }

    @Test
    void noSeEvadeCambiandoLaCabeceraXForwardedFor() throws Exception {
        LimitePeticiones filtro = new LimitePeticiones(100, 2, reloj);
        pedir(filtro, "/api/productos", "10.0.0.1", "1.1.1.1");
        pedir(filtro, "/api/productos", "10.0.0.1", "2.2.2.2");
        assertThat(pedir(filtro, "/api/productos", "10.0.0.1", "3.3.3.3").getStatus()).isEqualTo(429);
    }

    @Test
    void limitaPorEmpleadoAunqueCambieDeIp() throws Exception {
        LimitePeticiones filtro = new LimitePeticiones(2, 100, reloj);
        comoEmpleado(7);
        assertThat(pedir(filtro, "/api/tickets", "10.0.0.1", null).getStatus()).isEqualTo(200);
        assertThat(pedir(filtro, "/api/tickets", "10.0.0.2", null).getStatus()).isEqualTo(200);
        assertThat(pedir(filtro, "/api/tickets", "10.0.0.3", null).getStatus()).isEqualTo(429);
        // Otro empleado sigue libre
        comoEmpleado(8);
        assertThat(pedir(filtro, "/api/tickets", "10.0.0.4", null).getStatus()).isEqualTo(200);
    }

    @Test
    void seLiberaAlTerminarElMinuto() throws Exception {
        LimitePeticiones filtro = new LimitePeticiones(100, 1, reloj);
        pedir(filtro, "/api/ventas", "10.0.0.1", null);
        assertThat(pedir(filtro, "/api/ventas", "10.0.0.1", null).getStatus()).isEqualTo(429);
        reloj.avanzar(60_000);
        assertThat(pedir(filtro, "/api/ventas", "10.0.0.1", null).getStatus()).isEqualTo(200);
    }

    @Test
    void noLimitaPantallasNiArchivosEstaticos() throws Exception {
        LimitePeticiones filtro = new LimitePeticiones(1, 1, reloj);
        for (int i = 0; i < 5; i++) assertThat(pedir(filtro, "/panel.html", "10.0.0.1", null).getStatus()).isEqualTo(200);
    }

    @Test
    void borraLosContadoresVencidosParaNoAcumularMemoria() throws Exception {
        LimitePeticiones filtro = new LimitePeticiones(100, 100, reloj);
        for (int i = 0; i < 50; i++) pedir(filtro, "/api/productos", "10.0.1." + i, null);
        assertThat(filtro.contadoresEnMemoria()).isEqualTo(50);
        reloj.avanzar(61_000);
        pedir(filtro, "/api/productos", "10.0.9.9", null);
        assertThat(filtro.contadoresEnMemoria()).isEqualTo(1);
    }
}
