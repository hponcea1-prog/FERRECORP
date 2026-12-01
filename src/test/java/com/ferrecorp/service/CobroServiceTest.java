package com.ferrecorp.service;

import com.ferrecorp.dto.CajaDtos.CobroRequest;
import com.ferrecorp.model.*;
import com.ferrecorp.model.Venta.MetodoPago;
import com.ferrecorp.model.Venta.TipoTarjeta;
import com.ferrecorp.repository.*;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** CU07 (cobro), CU08 (vuelto), CU20 (buscar), CU23 (anular), RNF06, D4, PS4-5, PS4-6, PS4-8. */
@ExtendWith(MockitoExtension.class)
class CobroServiceTest {

    @Mock TicketPedidoRepository tickets;
    @Mock StockSedeRepository stocks;
    @Mock VentaRepository ventas;
    @Mock EmpleadoRepository empleados;
    @Mock SesionCajaService sesionCajaService;
    @Mock ComprobanteService comprobanteService;
    @Mock ConfiguracionService configuracion;

    CobroService servicio;
    final EmpleadoAutenticado cajero = new EmpleadoAutenticado(9L, "caja", Rol.CAJERO, 10L);
    TicketPedido ticket;
    StockSede stock;

    @BeforeEach
    void preparar() {
        servicio = new CobroService(tickets, stocks, ventas, empleados, sesionCajaService, comprobanteService,
                configuracion);
        Sede sede = new Sede();
        sede.setId(10L);
        Producto p = new Producto();
        p.setId(1L);
        p.setCodigo("P0001");
        p.setNombre("Cemento");
        TicketDetalle d = new TicketDetalle();
        d.setProducto(p);
        d.setCantidad(3);
        d.setPrecioUnitario(new BigDecimal("50.00"));
        d.setSubtotal(new BigDecimal("150.00"));
        ticket = new TicketPedido();
        ticket.setId(100L);
        ticket.setSede(sede);
        ticket.setNumero("T-20261126-0001");
        ticket.setTipoComprobante(TicketPedido.TipoComprobante.BOLETA);
        ticket.setSubtotal(new BigDecimal("127.12"));
        ticket.setIgv(new BigDecimal("22.88"));
        ticket.setTotal(new BigDecimal("150.00"));
        ticket.setEstado(TicketPedido.Estado.PENDIENTE);
        ticket.agregarDetalle(d);
        stock = new StockSede();
        stock.setProductoId(1L);
        stock.setSedeId(10L);
        stock.setStock(5);
        stock.setCostoPromedio(new BigDecimal("40.0000"));

        lenient().when(sesionCajaService.sesionParaCobrar(cajero)).thenReturn(new SesionCaja());
        lenient().when(tickets.bloquear(100L)).thenReturn(Optional.of(ticket));
        lenient().when(stocks.bloquear(1L, 10L)).thenReturn(Optional.of(stock));
        lenient().when(configuracion.entero(eq(ConfiguracionService.DEVOLUCION_HORAS_MAX), anyInt())).thenReturn(48);
        lenient().when(ventas.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private static CobroRequest efectivo(String recibido) {
        return new CobroRequest(MetodoPago.EFECTIVO, new BigDecimal(recibido), null, null);
    }

    // ---------- CU08 ----------

    @Test
    void vueltoCuandoAlcanzaYMontoInsuficienteCuandoNo() {
        assertThat(CobroService.calcularVuelto(new BigDecimal("200.00"), new BigDecimal("150.00"))).isEqualByComparingTo("50.00");
        assertThat(CobroService.calcularVuelto(new BigDecimal("150.00"), new BigDecimal("150.00"))).isEqualByComparingTo("0.00"); // 3.1
        assertThatThrownBy(() -> CobroService.calcularVuelto(new BigDecimal("149.99"), new BigDecimal("150.00")))
                .hasMessage("Monto insuficiente"); // 2.1
    }

    // ---------- PS4-6, C16, C19 ----------

    @Test
    void yapeYTarjetaExigenNumeroDeOperacion() {
        BigDecimal total = BigDecimal.TEN;
        assertThatThrownBy(() -> CobroService.validarPago(new CobroRequest(MetodoPago.YAPE, null, null, " "), total))
                .hasMessage("Ingrese el número de operación de Yape");
        assertThatThrownBy(() -> CobroService.validarPago(new CobroRequest(MetodoPago.TARJETA, null, null, "123"), total))
                .hasMessage("Seleccione tarjeta de débito o crédito");
        assertThatThrownBy(() -> CobroService.validarPago(new CobroRequest(MetodoPago.TARJETA, null, TipoTarjeta.DEBITO, null), total))
                .hasMessage("Ingrese el número de operación del voucher");
        CobroService.validarPago(new CobroRequest(MetodoPago.TARJETA, null, TipoTarjeta.CREDITO, "000123"), total);
    }

    // ---------- CU20 ----------

    @Test
    void elCorrelativoSoloSeCompletaConLaFechaDeHoy() {
        String hoy = LocalDate.now(ZoneId.of("America/Lima")).format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        assertThat(CobroService.normalizarNumero("7")).isEqualTo("T-" + hoy + "-0007");
        assertThat(CobroService.normalizarNumero(" t-20261125-0003 ")).isEqualTo("T-20261125-0003");
    }

    // ---------- CU07 completo ----------

    @Test
    void cobroDescuentaStockGuardaCostoVigenteMarcaPagadoYEmite() {
        var antes = LocalDateTime.now();
        servicio.cobrar(100L, efectivo("200.00"), cajero);

        ArgumentCaptor<Venta> captor = ArgumentCaptor.forClass(Venta.class);
        verify(ventas).saveAndFlush(captor.capture());
        Venta v = captor.getValue();
        assertThat(v.getTotal()).isEqualByComparingTo("150.00");                         // PS4-5: precio del ticket
        assertThat(v.getVuelto()).isEqualByComparingTo("50.00");
        assertThat(v.getDetalles().get(0).getCostoUnitario()).isEqualByComparingTo("40"); // D4
        assertThat(v.getFechaLimiteDevolucion()).isAfterOrEqualTo(antes.plusHours(48));   // PS4-8
        assertThat(stock.getStock()).isEqualTo(2);                                        // RF27
        assertThat(ticket.getEstado()).isEqualTo(TicketPedido.Estado.PAGADO);
        verify(comprobanteService).emitir(v, ticket);
    }

    @Test
    void stockInsuficienteNoCobraNiTocaNada() {
        stock.setStock(2);
        assertThatThrownBy(() -> servicio.cobrar(100L, efectivo("200.00"), cajero))
                .hasMessage("Stock insuficiente: P0001 Cemento (disponible: 2, pedido: 3)"); // CU07 6.1
        verify(ventas, never()).saveAndFlush(any());
        verify(comprobanteService, never()).emitir(any(), any());
        assertThat(ticket.getEstado()).isEqualTo(TicketPedido.Estado.PENDIENTE);
    }

    @Test
    void ticketPagadoOAnuladoNoSeCobraOtraVez() {
        ticket.setEstado(TicketPedido.Estado.PAGADO);
        assertThatThrownBy(() -> servicio.cobrar(100L, efectivo("200.00"), cajero)).hasMessage("El ticket ya fue pagado");
        ticket.setEstado(TicketPedido.Estado.ANULADO);
        assertThatThrownBy(() -> servicio.cobrar(100L, efectivo("200.00"), cajero)).hasMessage("El ticket está anulado");
    }

    @Test
    void ticketDeOtraSedeNoSeEncuentra() {
        var otro = new EmpleadoAutenticado(9L, "caja", Rol.CAJERO, 20L);
        when(sesionCajaService.sesionParaCobrar(otro)).thenReturn(new SesionCaja());
        assertThatThrownBy(() -> servicio.cobrar(100L, efectivo("200.00"), otro)).hasMessage("Ticket no encontrado");
    }

    // ---------- CU23 ----------

    @Test
    void anularTicketGuardaMotivoYUsuario() {
        when(tickets.save(any())).thenAnswer(inv -> inv.getArgument(0));
        Empleado vendedor = new Empleado();
        vendedor.setNombres("V");
        ticket.setVendedor(vendedor);
        servicio.anularTicket(100L, " El cliente se arrepintió ", cajero);
        assertThat(ticket.getEstado()).isEqualTo(TicketPedido.Estado.ANULADO);
        assertThat(ticket.getMotivoAnulacion()).isEqualTo("El cliente se arrepintió");
        assertThat(ticket.getAnuladoPor()).isEqualTo(9L);
        assertThat(ticket.getFechaAnulacion()).isNotNull();
        verify(stocks, never()).save(any()); // el stock no cambia
    }

    @Test
    void listaLosTicketsPorCobrarDeLaSedeDelCajero() { // C32
        Object[] fila = {100L, "T-20261126-0001", java.time.LocalDateTime.of(2026, 11, 26, 9, 0), "Piero", null, null,
                TicketPedido.TipoComprobante.BOLETA, new java.math.BigDecimal("150.00")};
        when(tickets.porCobrar(eq(10L), any())).thenReturn(java.util.Collections.singletonList(fila));

        var r = servicio.ticketsPorCobrar(cajero);

        verify(sesionCajaService).sesionActiva(cajero);          // con la caja cerrada no se listan
        verify(tickets, never()).contarPorCobrar(any());          // menos de 50: no hace falta contar aparte
        assertThat(r.total()).isEqualTo(1);
        assertThat(r.tickets()).singleElement().satisfies(t -> {
            assertThat(t.numero()).isEqualTo("T-20261126-0001");
            assertThat(t.cliente()).isEqualTo("Clientes varios"); // boleta simple sin cliente
            assertThat(t.vendedor()).isEqualTo("Piero");
            assertThat(t.total()).isEqualByComparingTo("150.00");
        });
    }

    @Test
    void conMasDe50PorCobrarMuestraLosMasAntiguosYElTotal() { // C39
        java.util.List<Object[]> cincuenta = new java.util.ArrayList<>();
        for (long i = 1; i <= 50; i++) {
            cincuenta.add(new Object[]{i, "T-20261126-" + String.format("%04d", i), java.time.LocalDateTime.of(2026, 11, 26, 9, 0),
                    "Piero", "45678912", "Ana Díaz", TicketPedido.TipoComprobante.BOLETA, java.math.BigDecimal.TEN});
        }
        when(tickets.porCobrar(eq(10L), any())).thenReturn(cincuenta);
        when(tickets.contarPorCobrar(10L)).thenReturn(180L);

        var r = servicio.ticketsPorCobrar(cajero);

        verify(tickets).porCobrar(eq(10L), argThat(p -> p.getPageSize() == 50 && p.getPageNumber() == 0));
        assertThat(r.total()).isEqualTo(180);
        assertThat(r.tickets()).hasSize(50);
        assertThat(r.tickets().get(0).cliente()).isEqualTo("45678912 Ana Díaz");
    }
}
