package com.ferrecorp.integracion;

/**
 * Envío de comprobantes electrónicos a SUNAT a través de un proveedor (RF28, CU10, PS5-5).
 * Cambiar de proveedor es escribir otra implementación de esta interfaz.
 */
public interface FacturadorCliente {

    enum Resultado {
        /** SUNAT lo aceptó. */
        ACEPTADO,
        /** SUNAT o el proveedor lo rechazaron por su contenido. */
        RECHAZADO,
        /** El proveedor dice que ya existe (Nubefact código 23): hay que consultarlo. */
        YA_EXISTE,
        /** Sin cuenta configurada, sin respuesta en 5 s o error temporal: queda pendiente (CU10 5.1). */
        SIN_RESPUESTA
    }

    record Respuesta(Resultado resultado, String descripcion, String enlacePdf, String cuerpo) {
    }

    /** ¿Hay cuenta configurada? Sin cuenta todo queda pendiente. */
    boolean configurado();

    /** Envía el JSON de un comprobante o nota («generar_comprobante»). */
    Respuesta enviar(String jsonDocumento);

    /** Consulta el estado de un documento ya enviado («consultar_comprobante»). */
    Respuesta consultar(int tipoDeComprobante, String serie, int numero);
}
