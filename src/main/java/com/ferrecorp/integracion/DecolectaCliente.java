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

/**
 * Conector a Decolecta (PS5-1). Formato según su documentación oficial (decolecta.gitbook.io, 2026-11-26):
 * GET /v1/reniec/dni?numero=… y GET /v1/sunat/ruc?numero=…, con «Authorization: Bearer token».
 * Sin token o sin respuesta en 5 s → NO_DISPONIBLE (CU05 2.1). Nunca registra nombres ni documentos (PS5-10).
 */
@Component
public class DecolectaCliente implements ConsultaDocumentoCliente {

    private static final Logger log = LoggerFactory.getLogger(DecolectaCliente.class);
    private static final Duration LIMITE = Duration.ofSeconds(5); // CU05 2.1, RNF17

    private final String baseUrl;
    private final String token;
    private final ObjectMapper json;
    private final HttpClient http;

    public DecolectaCliente(@Value("${ferrecorp.decolecta.url:https://api.decolecta.com}") String baseUrl,
                            @Value("${ferrecorp.decolecta.token:}") String token, ObjectMapper json) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.token = token;
        this.json = json;
        this.http = HttpClient.newBuilder().connectTimeout(LIMITE).build();
    }

    @Override
    public Resultado consultarDni(String dni) {
        JsonNode r = consultar("/v1/reniec/dni?numero=" + dni);
        if (r == null) {
            return Resultado.noDisponible();
        }
        if (r.isMissingNode()) {
            return Resultado.noEncontrado();
        }
        // full_name viene como «APELLIDOS NOMBRES»; se arma «NOMBRES APELLIDOS» si están las partes.
        String nombre = unir(texto(r, "first_name"), texto(r, "first_last_name"), texto(r, "second_last_name"));
        if (nombre.isBlank()) {
            nombre = texto(r, "full_name");
        }
        return nombre.isBlank() ? Resultado.noEncontrado()
                : new Resultado(Estado.ENCONTRADO, nombre, null, null, null);
    }

    @Override
    public Resultado consultarRuc(String ruc) {
        JsonNode r = consultar("/v1/sunat/ruc?numero=" + ruc);
        if (r == null) {
            return Resultado.noDisponible();
        }
        String razon = r.isMissingNode() ? "" : texto(r, "razon_social");
        if (razon.isBlank()) {
            return Resultado.noEncontrado();
        }
        String direccion = texto(r, "direccion");
        String ubicacion = unir(texto(r, "distrito"), texto(r, "provincia"), texto(r, "departamento"));
        if (!direccion.isBlank() && !ubicacion.isBlank()) {
            direccion = direccion + " - " + ubicacion;
        }
        return new Resultado(Estado.ENCONTRADO, razon, direccion.isBlank() ? null : direccion,
                texto(r, "estado"), texto(r, "condicion"));
    }

    /**
     * @return el JSON si respondió 200; un nodo vacío ({@code isMissingNode}) si el documento no existe
     * o es inválido (400, 404, 422); {@code null} si el servicio no está disponible.
     */
    private JsonNode consultar(String ruta) {
        if (token == null || token.isBlank()) {
            return null; // sin token configurado → ingreso manual
        }
        try {
            HttpRequest pedido = HttpRequest.newBuilder(URI.create(baseUrl + ruta))
                    .timeout(LIMITE)
                    .header("Authorization", "Bearer " + token)
                    .header("Accept", "application/json")
                    .GET().build();
            HttpResponse<String> resp = http.send(pedido, HttpResponse.BodyHandlers.ofString());
            int codigo = resp.statusCode();
            if (codigo == 200) {
                return json.readTree(resp.body());
            }
            if (codigo == 400 || codigo == 404 || codigo == 422) {
                return com.fasterxml.jackson.databind.node.MissingNode.getInstance();
            }
            log.warn("Decolecta respondió HTTP {} en {}", codigo, ruta.substring(0, ruta.indexOf('?')));
            return null; // 401 token inválido, 429 cuota agotada, 5xx…
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            log.warn("Decolecta no disponible: {}", e.getClass().getSimpleName());
            return null;
        }
    }

    private static String texto(JsonNode n, String campo) {
        JsonNode v = n.get(campo);
        return v == null || v.isNull() ? "" : v.asText("").trim();
    }

    private static String unir(String... partes) {
        return String.join(" ", java.util.Arrays.stream(partes).filter(p -> !p.isBlank()).toList()).trim();
    }
}
