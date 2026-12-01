package com.ferrecorp.service;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** C39: caché corta de configuración y dashboard. */
class CacheCortaTest {

    private final AtomicLong ahora = new AtomicLong(1_000);
    private final AtomicInteger calculos = new AtomicInteger();

    private String calcular() {
        return "valor " + calculos.incrementAndGet();
    }

    @Test
    void devuelveLoGuardadoHastaQueVence() {
        CacheCorta<String, String> cache = new CacheCorta<>(Duration.ofSeconds(30), 10, ahora::get);
        assertThat(cache.obtener("a", this::calcular)).isEqualTo("valor 1");
        ahora.addAndGet(29_999);
        assertThat(cache.obtener("a", this::calcular)).isEqualTo("valor 1");
        ahora.addAndGet(1);
        assertThat(cache.obtener("a", this::calcular)).isEqualTo("valor 2");
    }

    @Test
    void invalidarObligaARecalcular() {
        CacheCorta<String, String> cache = new CacheCorta<>(Duration.ofSeconds(30), 10, ahora::get);
        cache.obtener("a", this::calcular);
        cache.invalidar("a");
        assertThat(cache.obtener("a", this::calcular)).isEqualTo("valor 2");
    }

    @Test
    void siElCalculoFallaNoGuardaNada() {
        CacheCorta<String, String> cache = new CacheCorta<>(Duration.ofSeconds(30), 10, ahora::get);
        assertThatThrownBy(() -> cache.obtener("a", () -> { throw new IllegalStateException("falló"); }))
                .isInstanceOf(IllegalStateException.class);
        assertThat(cache.tamano()).isZero();
        assertThat(cache.obtener("a", this::calcular)).isEqualTo("valor 1");
    }

    @Test
    void noPasaDelMaximoYBorraLasVencidas() {
        CacheCorta<Integer, String> cache = new CacheCorta<>(Duration.ofSeconds(30), 3, ahora::get);
        for (int i = 0; i < 5; i++) cache.obtener(i, this::calcular);
        assertThat(cache.tamano()).isEqualTo(3);
        ahora.addAndGet(31_000);
        cache.obtener(99, this::calcular);
        assertThat(cache.tamano()).isEqualTo(1);
    }
}
