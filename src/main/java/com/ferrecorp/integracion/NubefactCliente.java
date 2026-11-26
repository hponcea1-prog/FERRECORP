package com.ferrecorp.integracion;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

/**
 * Conector a Nubefact (PS5-5). Formato según su manual oficial «NUBEFACT DOC API JSON» v3.1:
 * POST a la RUTA de la cuenta, cabeceras «Authorization: token» y «Content-Type: application/json».
 * La respuesta trae aceptada_por_sunat, sunat_description y enlace_del_pdf; los errores, {"errors", "codigo"}.
 */
@Component
public class NubefactCliente implements FacturadorCliente {

    private static final Logger log = LoggerFactory.getLogger(NubefactCliente.class);
    private static final Duration LIMITE = Duration.ofSeconds(5); // RNF17
    private static final int YA_EXISTE = 23;
    /** Códigos de Nubefact que indican un problema de cuenta o temporal, no del documento. */
    private static final java.util.Set<Integer> TEMPORALES = java.util.Set.of(10, 11, 12, 40, 50, 51);

    private final String ruta;
    private final String token;
    private final ObjectMapper json;
    private final HttpClient http;

    public NubefactCliente(@Value("${ferrecorp.nubefact.ruta:}") String ruta,
                           @Value("${ferrecorp.nubefact.token:}") String token, ObjectMapper json) {
        this.ruta = ruta;
        this.token = token;
        this.json = json;
        this.http = HttpClient.newBuilder().connectTimeout(LIMITE).build();
    }

    @Override
    public boolean configurado() {
        return ruta != null && !ruta.isBlank() && token != null && !token.isBlank();
    }

    @Override
    public Respuesta enviar(String jsonDocumento) {
        return post(jsonDocumento);
    }

    @Override
    public Respuesta consultar(int tipoDeComprobante, String serie, int numero) {
        try {
            String cuerpo = json.writeValueAsString(Map.of("operacion", "consultar_comprobante",
                    "tipo_de_comprobante", tipoDeComprobante, "serie", serie, "numero", numero));
            return post(cuerpo);
        } catch (Exception e) {
            return new Respuesta(Resultado.SIN_RESPUESTA, "No se pudo armar la consulta", null, null);
        }
    }

    private Respuesta post(String cuerpo) {
        if (!configurado()) {
            return new Respuesta(Resultado.SIN_RESPUESTA,
                    "Facturador electrónico no configurado (NUBEFACT_RUTA y NUBEFACT_TOKEN)", null, null);
        }
        try {
            HttpRequest pedido = HttpRequest.newBuilder(URI.create(ruta))
                    .timeout(LIMITE)
                    .header("Authorization", token)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(cuerpo, java.nio.charset.StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> resp = http.send(pedido, HttpResponse.BodyHandlers.ofString());
            return interpretar(resp.statusCode(), resp.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Respuesta(Resultado.SIN_RESPUESTA, "Envío interrumpido", null, null);
        } catch (Exception e) {
            log.warn("Nubefact no disponible: {}", e.getClass().getSimpleName());
            return new Respuesta(Resultado.SIN_RESPUESTA, "SUNAT o el facturador no respondieron a tiempo", null, null);
        }
    }

    /** Traduce la respuesta de Nubefact. Separado para poder probarlo sin red. */
    Respuesta interpretar(int estadoHttp, String cuerpo) {
        JsonNode r;
        try {
            r = json.readTree(cuerpo == null ? "" : cuerpo);
        } catch (Exception e) {
            return new Respuesta(Resultado.SIN_RESPUESTA, "Respuesta ilegible del facturador (HTTP " + estadoHttp + ")", null, cuerpo);
        }
        if (r == null || r.isMissingNode()) {
            return new Respuesta(Resultado.SIN_RESPUESTA, "Respuesta vacía del facturador (HTTP " + estadoHttp + ")", null, cuerpo);
        }
        if (r.hasNonNull("errors")) {
            int codigo = r.path("codigo").asInt(-1);
            String mensaje = r.get("errors").asText();
            if (codigo == YA_EXISTE) {
                return new Respuesta(Resultado.YA_EXISTE, mensaje, null, cuerpo);
            }
            Resultado tipo = TEMPORALES.contains(codigo) || estadoHttp >= 500 ? Resultado.SIN_RESPUESTA : Resultado.RECHAZADO;
            return new Respuesta(tipo, mensaje + " (código " + codigo + ")", null, cuerpo);
        }
        String descripcion = r.path("sunat_description").asText("");
        String pdf = r.path("enlace_del_pdf").asText(null);
        if (r.path("aceptada_por_sunat").asBoolean(false)) {
            return new Respuesta(Resultado.ACEPTADO, descripcion.isBlank() ? "Aceptado por SUNAT" : descripcion, pdf, cuerpo);
        }
        // Nubefact lo recibió pero SUNAT no lo aceptó todavía o lo observó.
        boolean conError = r.hasNonNull("sunat_responsecode") && !"0".equals(r.path("sunat_responsecode").asText());
        return new Respuesta(conError ? Resultado.RECHAZADO : Resultado.SIN_RESPUESTA,
                descripcion.isBlank() ? "Recibido por el facturador; SUNAT aún no lo acepta" : descripcion, pdf, cuerpo);
    }
}
