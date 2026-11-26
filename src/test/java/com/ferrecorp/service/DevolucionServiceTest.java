package com.ferrecorp.service;

import com.ferrecorp.dto.CajaDtos.DevolucionRequest;
import com.ferrecorp.dto.CajaDtos.LineaDevolucionRequest;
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
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** CU25 / RF34 / RF38 / D3 / PS6-1…PS6-5. */
@ExtendWith(MockitoExtension.class)
class DevolucionServiceTest {

    @Mock VentaRepository ventas;
    @Mock ComprobanteRepository comprobantes;
    @Mock DevolucionRepository devoluciones;
    @Mock NotaCreditoRepository notas;
    @Mock SerieComprobanteRepository series;
    @Mock StockSedeRepository stocks;
    @Mock InventarioService inventarioService;
    @Mock ConfiguracionService configuracion;
    DevolucionService servicio;

    final EmpleadoAutenticado encargado = new EmpleadoAutenticado(1L, "enc", Rol.ENCARGADO, 10L);
    Venta venta;
    VentaDetalle linea;
    StockSede stock;

    @BeforeEach
    void preparar() throws Exception {
        servicio = new DevolucionService(ventas, comprobantes, devoluciones, notas, series, stocks, inventarioService, configuracion);
        Sede sede = new Sede();
        sede.setId(10L);
        TicketPedido t = new TicketPedido();
        t.setSede(sede);
        Producto p = new Producto();
        p.setId(1L);
        p.setCodigo("P0001");
        linea = spy(new VentaDetalle());
        linea.setProducto(p);
        linea.setCantidad(10);
        linea.setPrecioUnitario(new BigDecimal("59.00"));
        linea.setCostoUnitario(new BigDecimal("40.0000"));
        lenient().doReturn(77L).when(linea).getId();
        venta = spy(new Venta());
        venta.setTicket(t);
        venta.agregarDetalle(linea);
        venta.setFechaLimiteDevolucion(LocalDateTime.now().plusHours(10));
        lenient().doReturn(5L).when(venta).getId();

        Comprobante boleta = new Comprobante();
        boleta.setTipo(Comprobante.Tipo.BOLETA);
        stock = new StockSede();
        stock.setStock(0);
        stock.setCostoPromedio(BigDecimal.ZERO);
        SerieComprobante serie = new SerieComprobante();
        var campo = SerieComprobante.class.getDeclaredField("serie");
        campo.setAccessible(true);
        campo.set(serie, "BC01");

        lenient().when(ventas.bloquear(5L)).thenReturn(Optional.of(venta));
        lenient().when(comprobantes.findByVentaId(5L)).thenReturn(Optional.of(boleta));
        lenient().when(stocks.bloquear(1L, 10L)).thenReturn(Optional.of(stock));
        lenient().when(series.bloquear(10L, SerieComprobante.Tipo.NC_BOLETA)).thenReturn(Optional.of(serie));
        lenient().when(notas.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(configuracion.decimal(any(), any())).thenReturn(new BigDecimal("0.18"));
    }

    private static DevolucionRequest pedido(String motivo, int cantidad) {
        return new DevolucionRequest(motivo, List.of(new LineaDevolucionRequest(77L, cantidad)));
    }

    @Test
    void devolucionParcialDevuelveStockAlCostoYEmiteNotaTipoDevolucion() {
        servicio.registrar(5L, pedido("Producto fallado", 3), encargado);

        assertThat(linea.getCantidadDevuelta()).isEqualTo(3);
        assertThat(stock.getStock()).isEqualTo(3);
        assertThat(stock.getCostoPromedio()).isEqualByComparingTo("40.0000");          // PS6-3
        verify(inventarioService).registrarMovimiento(eq(1L), eq(10L), eq(MovimientoStock.Tipo.DEVOLUCION), eq(3), eq(3),
                any(), isNull(), eq("Producto fallado"), eq(5L), eq(encargado));

        ArgumentCaptor<Devolucion> dev = ArgumentCaptor.forClass(Devolucion.class);
        verify(devoluciones).save(dev.capture());
        assertThat(dev.getValue().getMontoDevuelto()).isEqualByComparingTo("177.00"); // 3 × 59.00 (PS6-1)
        assertThat(dev.getValue().getSubtotal()).isEqualByComparingTo("150.00");      // 177 / 1.18
        assertThat(dev.getValue().getIgv()).isEqualByComparingTo("27.00");

        ArgumentCaptor<NotaCredito> nc = ArgumentCaptor.forClass(NotaCredito.class);
        verify(notas).saveAndFlush(nc.capture());
        assertThat(nc.getValue().getMotivoSunat()).isEqualTo(NotaCredito.MotivoSunat.DEVOLUCION_ITEMS);
        assertThat(nc.getValue().getTotal()).isEqualByComparingTo("177.00");
        assertThat(nc.getValue().getSerie()).isEqualTo("BC01");
    }

    @Test
    void fueraDePlazoSeBloqueaConElMensajeDelInforme() { // CU25 2.1, D3
        venta.setFechaLimiteDevolucion(LocalDateTime.now().minusMinutes(1));
        assertThatThrownBy(() -> servicio.registrar(5L, pedido("x", 1), encargado))
                .hasMessage("Plazo de devolución expirado (máx. 48 horas)");
        verify(notas, never()).saveAndFlush(any());
    }

    @Test
    void noSePuedeDevolverMasDeLoVendidoNiDeUnaVentaAnulada() {
        linea.registrarDevolucion(8); // quedan 2
        assertThatThrownBy(() -> servicio.registrar(5L, pedido("x", 3), encargado))
                .hasMessageContaining("se pueden devolver 2");                       // CU25 3.1
        venta.anular("x", 1L);
        assertThatThrownBy(() -> servicio.registrar(5L, pedido("x", 1), encargado))
                .hasMessageContaining("anulada");                                    // PS6-4
    }

    @Test
    void estadoDelPlazoConDevoluciones() { // C14 / PS6-5
        assertThat(ComprobanteService.plazo(venta).estado()).isEqualTo("EN_PLAZO");
        linea.registrarDevolucion(4);
        assertThat(ComprobanteService.plazo(venta).estado()).isEqualTo("DEVUELTA_PARCIAL");
        linea.registrarDevolucion(6);
        assertThat(ComprobanteService.plazo(venta).estado()).isEqualTo("DEVUELTA");
    }
}
