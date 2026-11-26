package com.ferrecorp.model;

import java.time.LocalDateTime;

/**
 * Lo que comparten el comprobante y la nota de crédito para enviarse a SUNAT (RF28, RNF17, C17).
 * Permite que el envío y el reintento traten a ambos igual.
 */
public interface DocumentoElectronico {

    Long getId();

    String getSerie();

    int getNumero();

    Comprobante.EstadoSunat getEstadoSunat();

    void setEstadoSunat(Comprobante.EstadoSunat estado);

    String getJsonEnviado();

    void setJsonEnviado(String json);

    void setCdrRespuesta(String respuesta);

    int getIntentosEnvio();

    void setIntentosEnvio(int intentos);

    LocalDateTime getFechaUltimoEnvio();

    void setFechaUltimoEnvio(LocalDateTime fecha);

    String getSunatDescripcion();

    void setSunatDescripcion(String descripcion);

    String getEnlacePdf();

    void setEnlacePdf(String enlace);

    /** Serie y número como se imprimen: B001-00000001. */
    default String numeroCompleto() {
        return getSerie() + "-" + String.format("%08d", getNumero());
    }
}
