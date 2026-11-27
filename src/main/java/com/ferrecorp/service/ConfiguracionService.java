package com.ferrecorp.service;

import com.ferrecorp.model.Configuracion;
import com.ferrecorp.repository.ConfiguracionRepository;
import org.springframework.stereotype.Service;

/** Lee los parámetros del negocio guardados en la tabla {@code configuracion}. */
@Service
public class ConfiguracionService {

    public static final String SESION_INACTIVIDAD_MINUTOS = "sesion_inactividad_minutos";

    private final ConfiguracionRepository repositorio;

    public ConfiguracionService(ConfiguracionRepository repositorio) {
        this.repositorio = repositorio;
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
    }

    /** Devuelve el texto de la clave, o {@code porDefecto} si no existe. */
    public String texto(String clave, String porDefecto) {
        return repositorio.findById(clave).map(Configuracion::getValor).map(String::trim).orElse(porDefecto);
    }

    /** Devuelve el valor decimal de la clave, o {@code porDefecto} si no existe o no es un número. */
    public java.math.BigDecimal decimal(String clave, java.math.BigDecimal porDefecto) {
        return repositorio.findById(clave)
                .map(Configuracion::getValor)
                .map(String::trim)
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
        return repositorio.findById(clave)
                .map(Configuracion::getValor)
                .map(String::trim)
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
