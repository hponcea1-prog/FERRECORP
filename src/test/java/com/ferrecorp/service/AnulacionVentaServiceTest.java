package com.ferrecorp.service;

import com.ferrecorp.model.*;
import com.ferrecorp.repository.*;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** CU24 / RF33 / C17 / PS5-8: anular venta con nota de crédito y devolución del stock al costo de venta. */
@ExtendWith(MockitoExtension.class)
class AnulacionVentaServiceTest {

    @Mock VentaRepository ventas;
    @Mock ComprobanteRepository comprobantes;
    @Mock NotaCreditoRepository notas;
    @Mock SerieComprobanteRepository series;
    @Mock StockSedeRepository stocks;
    @Mock InventarioService inventarioService;
    @Mock DevolucionRepository devoluciones;
    AnulacionVentaService servicio;

    final EmpleadoAutenticado encargado = new EmpleadoAutenticado(1L, "enc", Rol.ENCARGADO, 10L);
    Venta venta;
    Comprobante boleta;
    StockSede stock;
    SerieComprobante serieNc;

    @BeforeEach
    void preparar() throws Exception {
        servicio = new AnulacionVentaService(ventas, comprobantes, notas, series, stocks, inventarioService, devoluciones);
        Sede sede = new Sede();
        sede.setId(10L);
        TicketPedido t = new TicketPedido();
        t.setSede(sede);
        Producto p = new Producto();
        p.setId(1L);
        VentaDetalle d = new VentaDetalle();
        d.setProducto(p);
        d.setCantidad(20);
        d.setCostoUnitario(new BigDecimal("51.0000"));
        venta = spy(new Venta());
        venta.setTicket(t);
        venta.agregarDetalle(d);
        lenient().doReturn(5L).when(venta).getId();

        boleta = new Comprobante();
        boleta.setTipo(Comprobante.Tipo.BOLETA);
        boleta.setSerie("B001");
        boleta.setNumero(1);
        boleta.setSubtotal(new BigDecimal("847.46"));
        boleta.setIgv(new BigDecimal("152.54"));
        boleta.setTotal(new BigDecimal("1000.00"));

        stock = new StockSede();
        stock.setProductoId(1L);
        stock.setSedeId(10L);
        stock.setStock(30);
        stock.setCostoPromedio(new BigDecimal("41.0000"));

        serieNc = new SerieComprobante();
        var campo = SerieComprobante.class.getDeclaredField("serie");
        campo.setAccessible(true);
        campo.set(serieNc, "BC01");

        lenient().when(ventas.bloquear(5L)).thenReturn(Optional.of(venta));
        lenient().when(comprobantes.findByVentaId(5L)).thenReturn(Optional.of(boleta));
        lenient().when(stocks.bloquear(1L, 10L)).thenReturn(Optional.of(stock));
        lenient().when(series.bloquear(10L, SerieComprobante.Tipo.NC_BOLETA)).thenReturn(Optional.of(serieNc));
        lenient().when(notas.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void anulaDevuelveStockAlCostoDeVentaYEmiteNotaDeCredito() {
        servicio.anular(5L, " Error de cobro ", encargado);

        // (30 × 41 + 20 × 51) / 50 = 45.00
        assertThat(stock.getStock()).isEqualTo(50);
        assertThat(stock.getCostoPromedio()).isEqualByComparingTo("45.0000");
        verify(inventarioService).registrarMovimiento(eq(1L), eq(10L), eq(MovimientoStock.Tipo.ANULACION_VENTA), eq(20), eq(50),
                argThat(c -> c.compareTo(new BigDecimal("51")) == 0), isNull(), eq("Error de cobro"), eq(5L), eq(encargado));

        assertThat(venta.getEstado()).isEqualTo(Venta.Estado.ANULADA);
        assertThat(venta.getMotivoAnulacion()).isEqualTo("Error de cobro");
        assertThat(venta.getAnuladoPor()).isEqualTo(1L);
        assertThat(boleta.getEstado()).isEqualTo(Comprobante.Estado.ANULADO);

        ArgumentCaptor<NotaCredito> nc = ArgumentCaptor.forClass(NotaCredito.class);
        verify(notas).saveAndFlush(nc.capture());
        assertThat(nc.getValue().getSerie()).isEqualTo("BC01");
        assertThat(nc.getValue().getNumero()).isEqualTo(1);
        assertThat(nc.getValue().getMotivoSunat()).isEqualTo(NotaCredito.MotivoSunat.ANULACION_OPERACION);
        assertThat(nc.getValue().getTotal()).isEqualByComparingTo("1000.00");
    }

    @Test
    void ventaYaAnuladaOSinMotivoNoSeAnula() {
        assertThatThrownBy(() -> servicio.anular(5L, "  ", encargado)).hasMessage("Ingrese el motivo de la anulación");
        venta.anular("antes", 1L);
        assertThatThrownBy(() -> servicio.anular(5L, "otra vez", encargado)).hasMessage("La venta ya está anulada");
        verify(notas, never()).saveAndFlush(any());
    }

    @Test
    void ventaConDevolucionesNoSePuedeAnular() { // PS6-4
        when(devoluciones.existsByVentaId(5L)).thenReturn(true);
        assertThatThrownBy(() -> servicio.anular(5L, "x", encargado)).hasMessageContaining("tiene devoluciones");
        verify(notas, never()).saveAndFlush(any());
    }

    @Test
    void encargadoDeOtraSedeNoLaEncuentra() {
        var otro = new EmpleadoAutenticado(2L, "x", Rol.ENCARGADO, 20L);
        assertThatThrownBy(() -> servicio.anular(5L, "x", otro)).hasMessage("Venta no encontrada");
    }
}
