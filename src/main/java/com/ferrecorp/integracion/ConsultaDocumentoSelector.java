package com.ferrecorp.integracion;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Módulo intercambiable de consulta de DNI/RUC (C27). El proveedor se elige con la variable de entorno
 * {@code FERRECORP_CONSULTA_PROVEEDOR}, sin tocar código:
 * <ul>
 *   <li>{@code padron} (por defecto): padrón cargado en la base de datos.</li>
 *   <li>{@code decolecta}: API de Decolecta (requiere {@code DECOLECTA_TOKEN}).</li>
 *   <li>{@code apiperu}: API de ApiPeru (requiere {@code APIPERU_TOKEN}, C40).</li>
 *   <li>{@code ninguno}: sin consulta; siempre registro manual (CU05 2.1).</li>
 * </ul>
 * Para conectar otra API (por ejemplo una de SUNAT) basta con otra clase que implemente
 * {@link ConsultaDocumentoCliente} y un nombre nuevo aquí.
 */
@Primary
@Component
public class ConsultaDocumentoSelector implements ConsultaDocumentoCliente {

    private static final Logger log = LoggerFactory.getLogger(ConsultaDocumentoSelector.class);

    private final String proveedor;
    private final ConsultaDocumentoCliente activo;

    public ConsultaDocumentoSelector(@Value("${ferrecorp.consulta.proveedor:padron}") String proveedor,
                                     PadronLocalCliente padron, DecolectaCliente decolecta,
                                     ApiPeruCliente apiperu) {
        this.proveedor = proveedor == null ? "padron" : proveedor.trim().toLowerCase(Locale.ROOT);
        this.activo = switch (this.proveedor) {
            case "decolecta" -> decolecta;
            case "apiperu" -> apiperu;
            case "ninguno" -> null;
            default -> padron;
        };
        log.info("Consulta de DNI/RUC: proveedor «{}»", nombreActivo());
    }

    /** Nombre del proveedor en uso, para mostrarlo en pantalla. */
    public String nombreActivo() {
        if (activo == null) {
            return "ninguno";
        }
        if (activo instanceof DecolectaCliente) {
            return "decolecta";
        }
        return activo instanceof ApiPeruCliente ? "apiperu" : "padron";
    }

    @Override
    public Resultado consultarDni(String dni) {
        return activo == null ? Resultado.noDisponible() : activo.consultarDni(dni);
    }

    @Override
    public Resultado consultarRuc(String ruc) {
        return activo == null ? Resultado.noDisponible() : activo.consultarRuc(ruc);
    }
}
