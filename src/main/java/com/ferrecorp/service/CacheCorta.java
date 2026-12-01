package com.ferrecorp.service;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * C39: caché en memoria con vencimiento corto, para datos que se piden muy seguido y pueden tener unos segundos
 * de antigüedad (configuración y dashboard). Si el cálculo falla no se guarda nada.
 * Tiene un máximo de entradas: al llenarse borra las vencidas y, si sigue llena, deja de guardar hasta que venzan.
 */
public class CacheCorta<K, V> {

    private record Entrada<V>(V valor, long vence) {
    }

    private final Map<K, Entrada<V>> entradas = new ConcurrentHashMap<>();
    private final long duracionMs;
    private final int maximo;
    private final LongSupplier reloj;

    public CacheCorta(Duration duracion, int maximo) {
        this(duracion, maximo, System::currentTimeMillis);
    }

    CacheCorta(Duration duracion, int maximo, LongSupplier reloj) {
        this.duracionMs = duracion.toMillis();
        this.maximo = maximo;
        this.reloj = reloj;
    }

    /** Devuelve el valor guardado si no venció; si no, lo calcula y lo guarda. */
    public V obtener(K clave, Supplier<V> calcular) {
        long ahora = reloj.getAsLong();
        Entrada<V> e = entradas.get(clave);
        if (e != null && ahora < e.vence()) {
            return e.valor();
        }
        V valor = calcular.get();
        if (entradas.size() >= maximo) {
            entradas.values().removeIf(x -> ahora >= x.vence());
        }
        if (entradas.size() < maximo) {
            entradas.put(clave, new Entrada<>(valor, ahora + duracionMs));
        }
        return valor;
    }

    /** Olvida una clave (por ejemplo, después de cambiar su valor). */
    public void invalidar(K clave) {
        entradas.remove(clave);
    }

    int tamano() {
        return entradas.size();
    }
}
