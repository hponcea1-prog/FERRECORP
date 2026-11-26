package com.ferrecorp.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ferrecorp.integracion.FacturadorCliente;
import com.ferrecorp.model.*;
import com.ferrecorp.repository.ComprobanteRepository;
import com.ferrecorp.repository.NotaCreditoRepository;
import com.ferrecorp.repository.VentaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** JSON en formato Nubefact (CU10 4), envío y estados (CU10 5, 5.1, PS5-7) y nota de crédito (C17). */
@ExtendWith(MockitoExtension.class)
class FacturacionElectronicaServiceTest {

    @Mock ComprobanteRepository comprobantes;
    @Mock NotaCreditoRepository notas;
    @Mock VentaRepository ventas;
    @Mock FacturadorCliente facturador;
    @Mock ConfiguracionService configuracion;
    @Mock com.ferrecorp.repository.DevolucionRepository devoluciones;
    final ObjectMapper mapper = new ObjectMapper();
    FacturacionElectronicaService servicio;

    Venta venta;
    Comprobante boleta;

    @BeforeEach
    void preparar() {
        servicio = new FacturacionElectronicaService(comprobantes, notas, ventas, facturador, configuracion, mapper, devoluciones);
        lenient().when(configuracion.decimal(any(), any())).thenReturn(new BigDecimal("0.18"));

        Producto p = new Producto();
        p.setId(1L);
        p.setCodigo("P0003");
        p.setNombre("Clavos 2\" x 100");
        VentaDetalle d = new VentaDetalle();
        d.setProducto(p);
        d.setCantidad(10);
        d.setPrecioUnitario(new BigDecimal("0.12"));
        d.setSubtotal(new BigDecimal("1.20"));
        TicketPedido t = new TicketPedido();
        t.setNumero("T-20261126-0003");
        venta = new Venta();
        venta.setTicket(t);
        venta.agregarDetalle(d);

        boleta = new Comprobante();
        boleta.setVentaId(3L);
        boleta.setTipo(Comprobante.Tipo.BOLETA);
        boleta.setSerie("B001");
        boleta.setNumero(3);
        boleta.setFechaEmision(LocalDateTime.of(2026, 11, 26, 12, 53));
        boleta.setClienteNombre(Comprobante.CLIENTES_VARIOS);
        boleta.setSubtotal(new BigDecimal("1.02"));
        boleta.setIgv(new BigDecimal("0.18"));
        boleta.setTotal(new BigDecimal("1.20"));
    }

    @Test
    void jsonDeBoletaSimpleConTotalesQueCuadran() throws Exception {
        JsonNode j = mapper.readTree(servicio.jsonComprobante(boleta, venta));
        assertThat(j.path("operacion").asText()).isEqualTo("generar_comprobante");
        assertThat(j.path("tipo_de_comprobante").asInt()).isEqualTo(2);
        assertThat(j.path("serie").asText()).isEqualTo("B001");
        assertThat(j.path("numero").asInt()).isEqualTo(3);
        assertThat(j.path("fecha_de_emision").asText()).isEqualTo("26-11-2026");
        assertThat(j.path("cliente_tipo_de_documento").asText()).isEqualTo("-");      // VARIOS
        assertThat(j.path("cliente_denominacion").asText()).isEqualTo("CLIENTES VARIOS");
        JsonNode item = j.path("items").get(0);
        assertThat(item.path("codigo").asText()).isEqualTo("P0003");
        assertThat(item.path("descripcion").asText()).doesNotContain("\"");            // sin comillas dobles
        assertThat(item.path("unidad_de_medida").asText()).isEqualTo("NIU");
        assertThat(item.path("tipo_de_igv").asInt()).isEqualTo(1);
        // total_gravada + total_igv = total, y coinciden con los ítems
        assertThat(j.path("total_gravada").decimalValue().add(j.path("total_igv").decimalValue()))
                .isEqualByComparingTo(j.path("total").decimalValue());
        assertThat(j.path("total").decimalValue()).isEqualByComparingTo("1.20");
        assertThat(item.path("subtotal").decimalValue().add(item.path("igv").decimalValue()))
                .isEqualByComparingTo(item.path("total").decimalValue());
    }

    @Test
    void jsonDeNotaDeCreditoPorAnulacion() throws Exception {
        NotaCredito n = new NotaCredito();
        n.setComprobante(boleta);
        n.setSerie("BC01");
        n.setNumero(1);
        n.setMotivoSunat(NotaCredito.MotivoSunat.ANULACION_OPERACION);
        n.setMotivo("Cliente desistió");
        n.setFechaEmision(LocalDateTime.of(2026, 11, 26, 14, 0));
        JsonNode j = mapper.readTree(servicio.jsonNotaCredito(n, venta));
        assertThat(j.path("tipo_de_comprobante").asInt()).isEqualTo(3);
        assertThat(j.path("serie").asText()).isEqualTo("BC01");
        assertThat(j.path("documento_que_se_modifica_tipo").asInt()).isEqualTo(2);
        assertThat(j.path("documento_que_se_modifica_serie").asText()).isEqualTo("B001");
        assertThat(j.path("documento_que_se_modifica_numero").asInt()).isEqualTo(3);
        assertThat(j.path("tipo_de_nota_de_credito").asInt()).isEqualTo(1);
    }

    @Test
    void notaPorDevolucionLlevaSoloLoDevuelto() throws Exception { // CU25, C17
        VentaDetalle linea = spy(venta.getDetalles().get(0));
        doReturn(70L).when(linea).getId();
        venta.getDetalles().set(0, linea);
        NotaCredito n = spy(new NotaCredito());
        doReturn(9L).when(n).getId();
        n.setComprobante(boleta);
        n.setSerie("BC01");
        n.setNumero(2);
        n.setMotivoSunat(NotaCredito.MotivoSunat.DEVOLUCION_ITEMS);
        n.setMotivo("Fallado");
        n.setFechaEmision(LocalDateTime.of(2026, 11, 26, 15, 0));
        Devolucion d = new Devolucion();
        DevolucionDetalle dd = new DevolucionDetalle();
        dd.setVentaDetalleId(70L);
        dd.setCantidad(4);
        d.agregarDetalle(dd);
        when(devoluciones.findByNotaCreditoId(9L)).thenReturn(Optional.of(d));

        JsonNode j = mapper.readTree(servicio.jsonNotaCredito(n, venta));
        assertThat(j.path("tipo_de_nota_de_credito").asInt()).isEqualTo(7);
        assertThat(j.path("items").get(0).path("cantidad").asInt()).isEqualTo(4);      // de 10 vendidos
        assertThat(j.path("total").decimalValue()).isEqualByComparingTo("0.48");       // 4 × 0.12
    }

    @Test
    void aceptadoGuardaEstadoMensajeYPdf() {
        when(comprobantes.findById(9L)).thenReturn(Optional.of(boleta));
        when(ventas.findById(3L)).thenReturn(Optional.of(venta));
        when(facturador.enviar(anyString())).thenReturn(new FacturadorCliente.Respuesta(
                FacturadorCliente.Resultado.ACEPTADO, "La Boleta numero B001-3, ha sido aceptada", "https://x/y.pdf", "{}"));
        servicio.enviarComprobante(9L);
        assertThat(boleta.getEstadoSunat()).isEqualTo(Comprobante.EstadoSunat.ACEPTADO);
        assertThat(boleta.getEnlacePdf()).isEqualTo("https://x/y.pdf");
        assertThat(boleta.getIntentosEnvio()).isEqualTo(1);
        assertThat(boleta.getJsonEnviado()).contains("generar_comprobante");
    }

    @Test
    void sinRespuestaQuedaPendienteYYaExisteSeConsulta() {
        when(comprobantes.findById(9L)).thenReturn(Optional.of(boleta));
        when(ventas.findById(3L)).thenReturn(Optional.of(venta));
        when(facturador.enviar(anyString())).thenReturn(new FacturadorCliente.Respuesta(
                FacturadorCliente.Resultado.SIN_RESPUESTA, "SUNAT o el facturador no respondieron a tiempo", null, null));
        servicio.enviarComprobante(9L);
        assertThat(boleta.getEstadoSunat()).isEqualTo(Comprobante.EstadoSunat.PENDIENTE_ENVIO); // CU10 5.1

        when(facturador.enviar(anyString())).thenReturn(new FacturadorCliente.Respuesta(
                FacturadorCliente.Resultado.YA_EXISTE, "Este documento ya existe", null, null));
        when(facturador.consultar(2, "B001", 3)).thenReturn(new FacturadorCliente.Respuesta(
                FacturadorCliente.Resultado.ACEPTADO, "Aceptada", null, "{}"));
        servicio.enviarComprobante(9L);
        assertThat(boleta.getEstadoSunat()).isEqualTo(Comprobante.EstadoSunat.ACEPTADO);       // PS5-7
        assertThat(boleta.getIntentosEnvio()).isEqualTo(2);
    }
}
