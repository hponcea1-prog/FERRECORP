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
 * Conector a ApiPeru (C40). Formato según su documentación oficial (docs.apiperu.dev, 2026-11-30):
 * <ul>
 *   <li>{@code POST /dni} con {@code {"dni":"…"}} → {@code data.nombres}, {@code apellido_paterno},
 *       {@code apellido_materno}, {@code nombre_completo}.</li>
 *   <li>{@code POST /ruc-sunat} con {@code {"ruc":"…"}} → {@code data.nombre_o_razon_social}, {@code estado},
 *       {@code condicion}, {@code direccion_completa}. Si el plan no incluye ese servicio (HTTP 403) se usa
 *       {@code POST /ruc} (padrón reducido de SUNAT), que trae {@code direccion}.</li>
 * </ul>
 * Token en «Authorization: Bearer …». Todas las respuestas vienen como {@code {success, code, data | message}}.
 * Sin token, sin créditos (429) o sin respuesta en 5 s → NO_DISPONIBLE y registro manual (CU05 2.1).
 * Nunca registra nombres ni documentos (PS5-10).
 */
@Component
public class ApiPeruCliente implements ConsultaDocumentoCliente {

    private static final Logger log = LoggerFactory.getLogger(ApiPeruCliente.class);
    private static final Duration LIMITE = Duration.ofSeconds(5); // CU05 2.1, RNF17

    /** Respuesta HTTP mínima, para interpretar sin red en las pruebas. */
    record Respuesta(int codigo, String cuerpo) {
    }

    private final String baseUrl;
    private final String token;
    private final ObjectMapper json;
    private final HttpClient http;

    public ApiPeruCliente(@Value("${ferrecorp.apiperu.url:https://api.apiperu.dev}") String baseUrl,
                          @Value("${ferrecorp.apiperu.token:}") String token, ObjectMapper json) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.token = token == null ? "" : token.trim();
        this.json = json;
        this.http = HttpClient.newBuilder().connectTimeout(LIMITE).build();
    }

    @Override
    public Resultado consultarDni(String dni) {
        return interpretarDni(enviar("/dni", "dni", dni));
    }

    @Override
    public Resultado consultarRuc(String ruc) {
        Respuesta r = enviar("/ruc-sunat", "ruc", ruc);
        if (r != null && r.codigo() == 403) {
            r = enviar("/ruc", "ruc", ruc); // el plan no incluye la consulta detallada
        }
        return interpretarRuc(r);
    }

    /** Arma «NOMBRES APELLIDOS» (como el resto del sistema); si faltan las partes usa {@code nombre_completo}. */
    Resultado interpretarDni(Respuesta r) {
        JsonNode d = datos(r);
        if (d == null) {
            return Resultado.noDisponible();
        }
        String nombre = unir(texto(d, "nombres"), texto(d, "apellido_paterno"), texto(d, "apellido_materno"));
        if (nombre.isBlank()) {
            nombre = texto(d, "nombre_completo");
        }
        return nombre.isBlank() ? Resultado.noEncontrado()
                : new Resultado(Estado.ENCONTRADO, nombre, null, null, null);
    }

    Resultado interpretarRuc(Respuesta r) {
        JsonNode d = datos(r);
        if (d == null) {
            return Resultado.noDisponible();
        }
        String razon = texto(d, "nombre_o_razon_social");
        if (razon.isBlank()) {
            return Resultado.noEncontrado();
        }
        String direccion = texto(d, "direccion_completa");
        if (direccion.isBlank()) {
            direccion = texto(d, "direccion");
        }
        return new Resultado(Estado.ENCONTRADO, razon, direccion.isBlank() ? null : direccion,
                texto(d, "estado"), texto(d, "condicion"));
    }

    /**
     * @return {@code data} si respondió bien; un nodo vacío si el documento no existe o es inválido (400, 404);
     * {@code null} si el servicio no está disponible (sin token, 401 token inválido, 403, 429 sin créditos, 5xx…).
     */
    private JsonNode datos(Respuesta r) {
        if (r == null) {
            return null;
        }
        if (r.codigo() == 400 || r.codigo() == 404) {
            return com.fasterxml.jackson.databind.node.MissingNode.getInstance();
        }
        if (r.codigo() != 200) {
            log.warn("ApiPeru respondió HTTP {}", r.codigo());
            return null;
        }
        try {
            JsonNode raiz = json.readTree(r.cuerpo());
            if (!raiz.path("success").asBoolean(false)) {
                String codigo = raiz.path("code").asText("");
                return codigo.equals("document_not_found") || codigo.equals("invalid_input")
                        ? com.fasterxml.jackson.databind.node.MissingNode.getInstance() : null;
            }
            return raiz.path("data");
        } catch (Exception e) {
            log.warn("ApiPeru devolvió una respuesta ilegible");
            return null;
        }
    }

    private Respuesta enviar(String ruta, String campo, String numero) {
        if (token.isBlank()) {
            return null; // sin token configurado → ingreso manual
        }
        try {
            String cuerpo = json.writeValueAsString(java.util.Map.of(campo, numero));
            HttpRequest pedido = HttpRequest.newBuilder(URI.create(baseUrl + ruta))
                    .timeout(LIMITE)
                    .header("Authorization", "Bearer " + token)
                    .header("Accept", "application/json")
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(cuerpo)).build();
            HttpResponse<String> resp = http.send(pedido, HttpResponse.BodyHandlers.ofString());
            return new Respuesta(resp.statusCode(), resp.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            log.warn("ApiPeru no disponible: {}", e.getClass().getSimpleName());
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
