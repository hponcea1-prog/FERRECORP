package com.ferrecorp.integracion;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ferrecorp.integracion.FacturadorCliente.Resultado;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Interpretación de las respuestas de Nubefact según su manual v3.1 (sin red). */
class NubefactClienteTest {

    final NubefactCliente cliente = new NubefactCliente("", "", new ObjectMapper());

    @Test
    void aceptadoConEnlaceAlPdf() {
        var r = cliente.interpretar(200, """
                {"tipo_de_comprobante":2,"serie":"B001","numero":1,"aceptada_por_sunat":true,
                 "sunat_description":"La Boleta numero B001-1, ha sido aceptada","sunat_responsecode":"0",
                 "enlace_del_pdf":"https://www.nubefact.com/cpe/abc.pdf"}""");
        assertThat(r.resultado()).isEqualTo(Resultado.ACEPTADO);
        assertThat(r.descripcion()).contains("aceptada");
        assertThat(r.enlacePdf()).endsWith(".pdf");
    }

    @Test
    void erroresSegunSuCodigo() {
        assertThat(cliente.interpretar(400, "{\"errors\":\"Este documento ya existe\",\"codigo\":23}").resultado())
                .isEqualTo(Resultado.YA_EXISTE);
        assertThat(cliente.interpretar(400, "{\"errors\":\"El archivo enviado no cumple con el formato establecido\",\"codigo\":20}").resultado())
                .isEqualTo(Resultado.RECHAZADO);
        // Token o cuenta: no es culpa del documento → se reintenta más tarde.
        assertThat(cliente.interpretar(401, "{\"errors\":\"Token incorrecto\",\"codigo\":10}").resultado())
                .isEqualTo(Resultado.SIN_RESPUESTA);
        assertThat(cliente.interpretar(502, "<html>Bad gateway</html>").resultado()).isEqualTo(Resultado.SIN_RESPUESTA);
    }

    @Test
    void sinRutaNiTokenNoSeEnviaYQuedaPendiente() {
        assertThat(cliente.configurado()).isFalse();
        var r = cliente.enviar("{}");
        assertThat(r.resultado()).isEqualTo(Resultado.SIN_RESPUESTA);
        assertThat(r.descripcion()).contains("no configurado");
    }
}
