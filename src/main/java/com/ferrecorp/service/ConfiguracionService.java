package com.ferrecorp.service;

import com.ferrecorp.model.Configuracion;
import com.ferrecorp.repository.ConfiguracionRepository;
import org.springframework.stereotype.Service;

/** Lee los parámetros del negocio guardados en la tabla {@code configuracion}. */
@Service
public class ConfiguracionService {

    public static final String SESION_INACTIVIDAD_MINUTOS = "sesion_inactividad_minutos";

    private final ConfiguracionRepository repositorio;
    /**
     * C39: los valores se guardan 30 s en memoria. Antes cada petición con sesión leía la tabla dos veces
     * (minutos de inactividad del token). Al cambiar un valor desde el sistema se olvida al instante.
     */
    private final CacheCorta<String, java.util.Optional<String>> cache = new CacheCorta<>(java.time.Duration.ofSeconds(30), 100);

    public ConfiguracionService(ConfiguracionRepository repositorio) {
        this.repositorio = repositorio;
    }

    /** Valor de la clave (sin espacios a los lados), leído de la caché corta o de la tabla. */
    private java.util.Optional<String> valor(String clave) {
        return cache.obtener(clave, () -> repositorio.findById(clave).map(Configuracion::getValor).map(String::trim));
    }

    public static final String IGV_TASA = "igv_tasa";
    public static final String MONTO_MIN_APERTURA_CAJA = "monto_min_apertura_caja";
    public static final String DEVOLUCION_HORAS_MAX = "devolucion_horas_max";

    /** Cambia el valor de una clave existente y registra quién lo hizo. */
    @org.springframework.transaction.annotation.Transactional
    public void guardarTexto(String clave, String valor, Long empleadoId) {
        Configuracion c = repositorio.findById(clave)
                .orElseThrow(() -> new NegocioException(org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR,
                        "Falta la clave de configuración " + clave));
        c.actualizar(valor, empleadoId);
        repositorio.save(c);
        cache.invalidar(clave);
    }

    /** Devuelve el texto de la clave, o {@code porDefecto} si no existe. */
    public String texto(String clave, String porDefecto) {
        return valor(clave).orElse(porDefecto);
    }

    /** Devuelve el valor decimal de la clave, o {@code porDefecto} si no existe o no es un número. */
    public java.math.BigDecimal decimal(String clave, java.math.BigDecimal porDefecto) {
        return valor(clave)
                .map(v -> {
                    try {
                        return new java.math.BigDecimal(v);
                    } catch (NumberFormatException e) {
                        return porDefecto;
                    }
                })
                .orElse(porDefecto);
    }

    /** Devuelve el valor entero de la clave, o {@code porDefecto} si no existe o no es un número. */
    public int entero(String clave, int porDefecto) {
        return valor(clave)
                .map(v -> {
                    try {
                        return Integer.parseInt(v);
                    } catch (NumberFormatException e) {
                        return porDefecto;
                    }
                })
                .orElse(porDefecto);
    }
}
