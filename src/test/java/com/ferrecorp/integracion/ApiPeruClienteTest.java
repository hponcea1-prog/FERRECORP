package com.ferrecorp.integracion;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ferrecorp.integracion.ApiPeruCliente.Respuesta;
import com.ferrecorp.integracion.ConsultaDocumentoCliente.Estado;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/** C40: respuestas de ApiPeru según docs.apiperu.dev. Los datos de las pruebas son ficticios. */
class ApiPeruClienteTest {

    final ApiPeruCliente cliente = new ApiPeruCliente("http://127.0.0.1:1", "", new ObjectMapper());
    HttpServer servidor;

    @AfterEach
    void apagar() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    @Test
    void dniEncontradoArmaNombresYApellidos() {
        var r = cliente.interpretarDni(new Respuesta(200, """
                {"success":true,"code":"found","data":{"numero":"99000001","nombre_completo":"QUISPE ROJAS LUCIA ANA",
                 "nombres":"LUCIA ANA","apellido_paterno":"QUISPE","apellido_materno":"ROJAS","codigo_verificacion":"1"}}"""));
        assertThat(r.resultado()).isEqualTo(Estado.ENCONTRADO);
        assertThat(r.nombre()).isEqualTo("LUCIA ANA QUISPE ROJAS");
    }

    @Test
    void rucConDireccionCompletaEstadoYCondicion() {
        var r = cliente.interpretarRuc(new Respuesta(200, """
                {"success":true,"code":"found","data":{"ruc":"20999000011","nombre_o_razon_social":"FERRETERA X S.A.C.",
                 "estado":"ACTIVO","condicion":"NO HABIDO","direccion_completa":"AV. LOS PINOS 123 - TRUJILLO - TRUJILLO - LA LIBERTAD"}}"""));
        assertThat(r.nombre()).isEqualTo("FERRETERA X S.A.C.");
        assertThat(r.direccion()).startsWith("AV. LOS PINOS 123");
        assertThat(r.estado()).isEqualTo("ACTIVO");
        assertThat(r.condicion()).isEqualTo("NO HABIDO");
    }

    @Test
    void noExisteEsNoEncontradoYCuotaOTokenEsNoDisponible() {
        String noExiste = "{\"success\":false,\"code\":\"document_not_found\",\"retryable\":false,\"message\":\"El DNI no existe\"}";
        assertThat(cliente.interpretarDni(new Respuesta(404, noExiste)).resultado()).isEqualTo(Estado.NO_ENCONTRADO);
        assertThat(cliente.interpretarDni(new Respuesta(200, noExiste)).resultado()).isEqualTo(Estado.NO_ENCONTRADO);
        assertThat(cliente.interpretarDni(new Respuesta(400, "{}")).resultado()).isEqualTo(Estado.NO_ENCONTRADO);
        // Sin créditos, token inválido o caída del servicio → registro manual (CU05 2.1).
        for (int codigo : List.of(401, 403, 429, 503)) {
            assertThat(cliente.interpretarRuc(new Respuesta(codigo, "{}")).resultado()).isEqualTo(Estado.NO_DISPONIBLE);
        }
        assertThat(cliente.interpretarRuc(new Respuesta(200, "<html>")).resultado()).isEqualTo(Estado.NO_DISPONIBLE);
    }

    @Test
    void sinTokenNoConsultaNada() {
        assertThat(cliente.consultarDni("99000001").resultado()).isEqualTo(Estado.NO_DISPONIBLE);
    }

    @Test
    void enviaPostConTokenYSiElPlanNoIncluyeRucSunatUsaRuc() throws IOException {
        List<String> pedidos = new CopyOnWriteArrayList<>();
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", ex -> {
            String cuerpo = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            pedidos.add(ex.getRequestMethod() + " " + ex.getRequestURI().getPath() + " "
                    + ex.getRequestHeaders().getFirst("Authorization") + " " + cuerpo);
            String ruta = ex.getRequestURI().getPath();
            int codigo = ruta.equals("/ruc-sunat") ? 403 : 200;
            String resp = ruta.equals("/ruc-sunat") ? "{\"success\":false,\"code\":\"forbidden\"}"
                    : "{\"success\":true,\"data\":{\"nombre_o_razon_social\":\"X S.A.C.\",\"estado\":\"ACTIVO\","
                    + "\"condicion\":\"HABIDO\",\"direccion\":\"AV. 1\"}}";
            byte[] b = resp.getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(codigo, b.length);
            ex.getResponseBody().write(b);
            ex.close();
        });
        servidor.start();
        var conToken = new ApiPeruCliente("http://127.0.0.1:" + servidor.getAddress().getPort(), "tok-prueba",
                new ObjectMapper());

        var r = conToken.consultarRuc("20999000011");

        assertThat(r.resultado()).isEqualTo(Estado.ENCONTRADO);
        assertThat(r.direccion()).isEqualTo("AV. 1");
        assertThat(pedidos).containsExactly(
                "POST /ruc-sunat Bearer tok-prueba {\"ruc\":\"20999000011\"}",
                "POST /ruc Bearer tok-prueba {\"ruc\":\"20999000011\"}");
    }
}
