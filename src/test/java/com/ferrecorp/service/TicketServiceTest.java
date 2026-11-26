package com.ferrecorp.service;

import com.ferrecorp.dto.VentaDtos.LineaRequest;
import com.ferrecorp.dto.VentaDtos.TicketRequest;
import com.ferrecorp.model.*;
import com.ferrecorp.model.TicketPedido.Identificacion;
import com.ferrecorp.model.TicketPedido.TipoComprobante;
import com.ferrecorp.repository.*;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** CU02/CU03 (ticket), C07/RF17/RF18 (identificación), C11 (mayorista), PS3-1, PS3-4, PS3-5. */
@ExtendWith(MockitoExtension.class)
class TicketServiceTest {

    @Mock ProductoRepository productos;
    @Mock StockSedeRepository stocks;
    @Mock TicketPedidoRepository tickets;
    @Mock EmpleadoRepository empleados;
    @Mock SedeRepository sedes;
    @Mock ClienteService clienteService;
    @Mock ConfiguracionService configuracion;

    TicketService servicio;
    final EmpleadoAutenticado vendedor = new EmpleadoAutenticado(7L, "vende", Rol.VENDEDOR, 10L);
    final BigDecimal limite = new BigDecimal("700.00");

    Producto clavo;   // S/ 1.00, mayorista S/ 0.80 desde 100 u
    Producto taladro; // S/ 350.00

    @BeforeEach
    void preparar() {
        servicio = new TicketService(productos, stocks, tickets, empleados, sedes, clienteService, configuracion);
        clavo = producto(1L, "P0001", "Clavo 2\"", "1.00", "0.80", 100);
        taladro = producto(2L, "P0002", "Taladro", "350.00", null, null);
        lenient().when(productos.findAllById(any())).thenReturn(List.of(clavo, taladro));
        lenient().when(stocks.findBySedeId(10L)).thenReturn(List.of(stock(1L, 500), stock(2L, 3)));
        lenient().when(configuracion.decimal(eq(ConfiguracionService.IGV_TASA), any())).thenReturn(new BigDecimal("0.18"));
        lenient().when(configuracion.decimal(eq(TicketService.MONTO_MAX_BOLETA_SIN_DNI), any())).thenReturn(limite);
    }

    private static Producto producto(long id, String codigo, String nombre, String precio, String may, Integer cantMay) {
        Producto p = new Producto();
        p.setId(id);
        p.setCodigo(codigo);
        p.setNombre(nombre);
        p.setActivo(true);
        p.setPrecioVenta(new BigDecimal(precio));
        p.setPrecioMayorista(may == null ? null : new BigDecimal(may));
        p.setCantidadMinMayorista(cantMay);
        return p;
    }

    private static StockSede stock(long productoId, int cantidad) {
        StockSede s = new StockSede();
        s.setProductoId(productoId);
        s.setSedeId(10L);
        s.setStock(cantidad);
        return s;
    }

    private static Cliente cliente(Cliente.TipoDocumento tipo, String numero) {
        Cliente c = new Cliente();
        c.setId(1L);
        c.setTipoDocumento(tipo);
        c.setNumeroDocumento(numero);
        c.setNombreRazonSocial("Cliente");
        c.setDireccion("Av. Siempre Viva 123");
        return c;
    }

    private static TicketRequest pedido(LineaRequest... lineas) {
        return new TicketRequest(List.of(lineas), null, null);
    }

    // ---------- C11 y PS3-4 ----------

    @Test
    void aplicaPrecioMayoristaDesdeLaCantidadMinima() {
        var c = servicio.cotizar(pedido(new LineaRequest(1L, 100)), vendedor);
        assertThat(c.lineas().get(0).esMayorista()).isTrue();
        assertThat(c.lineas().get(0).precioUnitario()).isEqualByComparingTo("0.80");
        assertThat(c.total()).isEqualByComparingTo("80.00");

        var d = servicio.cotizar(pedido(new LineaRequest(1L, 99)), vendedor);
        assertThat(d.lineas().get(0).esMayorista()).isFalse();
        assertThat(d.total()).isEqualByComparingTo("99.00");
    }

    @Test
    void elMismoProductoDosVecesSumaEnUnaLineaYCalculaMayoristaConElTotal() {
        var c = servicio.cotizar(pedido(new LineaRequest(1L, 60), new LineaRequest(1L, 40)), vendedor);
        assertThat(c.lineas()).hasSize(1);
        assertThat(c.lineas().get(0).cantidad()).isEqualTo(100);
        assertThat(c.lineas().get(0).esMayorista()).isTrue();
    }

    // ---------- PS3-5 ----------

    @Test
    void desglosaElIgvIncluidoYCuadraAlCentimo() {
        var c = servicio.cotizar(pedido(new LineaRequest(2L, 1)), vendedor); // S/ 350.00
        assertThat(c.subtotal()).isEqualByComparingTo("296.61");             // 350 / 1.18
        assertThat(c.igv()).isEqualByComparingTo("53.39");
        assertThat(c.subtotal().add(c.igv())).isEqualByComparingTo(c.total());
    }

    // ---------- CU02 7.1 y CU03 3.1 ----------

    @Test
    void stockInsuficiente() {
        assertThatThrownBy(() -> servicio.cotizar(pedido(new LineaRequest(2L, 4)), vendedor))
                .hasMessage("Stock insuficiente: P0002 Taladro (disponible: 3)");
    }

    @Test
    void productoSinStockNiPrecioNoSeAgrega() {
        when(stocks.findBySedeId(10L)).thenReturn(List.of(stock(1L, 0)));
        assertThatThrownBy(() -> servicio.cotizar(pedido(new LineaRequest(1L, 1)), vendedor)).hasMessageContaining("Sin stock");

        clavo.setPrecioVenta(null);
        assertThatThrownBy(() -> servicio.cotizar(pedido(new LineaRequest(1L, 1)), vendedor)).hasMessageContaining("no tiene precio");
    }

    // ---------- C07, RF17, RF18, PS3-9 ----------

    @Test
    void boletaHastaElLimitePuedeIrSinDocumento() {
        assertThat(TicketService.validarIdentificacion(TipoComprobante.BOLETA, null, new BigDecimal("700.00"), limite))
                .isEqualTo(Identificacion.SIN_DOCUMENTO);
    }

    @Test
    void boletaDeMasDelLimiteExigeDni() {
        assertThatThrownBy(() -> TicketService.validarIdentificacion(TipoComprobante.BOLETA, null, new BigDecimal("700.01"), limite))
                .hasMessage("El total supera S/ 700.00: ingrese el DNI del cliente");
        assertThat(TicketService.validarIdentificacion(TipoComprobante.BOLETA,
                cliente(Cliente.TipoDocumento.DNI, "12345678"), new BigDecimal("700.01"), limite))
                .isEqualTo(Identificacion.DNI);
    }

    @Test
    void facturaExigeRucYBoletaNoAceptaRuc() {
        assertThatThrownBy(() -> TicketService.validarIdentificacion(TipoComprobante.FACTURA, null, BigDecimal.TEN, limite))
                .hasMessage("Para emitir factura identifique al cliente con su RUC");
        assertThatThrownBy(() -> TicketService.validarIdentificacion(TipoComprobante.FACTURA,
                cliente(Cliente.TipoDocumento.DNI, "12345678"), BigDecimal.TEN, limite))
                .hasMessage("Para emitir factura identifique al cliente con su RUC");
        assertThat(TicketService.validarIdentificacion(TipoComprobante.FACTURA,
                cliente(Cliente.TipoDocumento.RUC, "20123456789"), BigDecimal.TEN, limite))
                .isEqualTo(Identificacion.RUC);
        assertThatThrownBy(() -> TicketService.validarIdentificacion(TipoComprobante.BOLETA,
                cliente(Cliente.TipoDocumento.RUC, "20123456789"), BigDecimal.TEN, limite))
                .hasMessageContaining("debe llevar factura");
    }

    @Test
    void facturaExigeDireccionFiscal() { // PS5-4
        Cliente sinDireccion = cliente(Cliente.TipoDocumento.RUC, "20123456789");
        sinDireccion.setDireccion(null);
        assertThatThrownBy(() -> TicketService.validarIdentificacion(TipoComprobante.FACTURA, sinDireccion, BigDecimal.TEN, limite))
                .isInstanceOfSatisfying(NegocioException.class, e -> assertThat(e.getCodigo()).isEqualTo("FALTA_DIRECCION"));
    }

    // ---------- PS3-1 y CU02 8 ----------

    @Test
    void confirmarNumeraConElCorrelativoDeLaSedeYQuedaPendiente() {
        when(tickets.ultimoCorrelativo()).thenReturn(7L);
        Sede sede = new Sede();
        sede.setId(10L);
        sede.setNombre("Sede");
        when(sedes.getReferenceById(10L)).thenReturn(sede);
        Empleado emp = new Empleado();
        emp.setNombres("Vendedor");
        when(empleados.getReferenceById(7L)).thenReturn(emp);
        when(tickets.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        var t = servicio.confirmar(new TicketRequest(List.of(new LineaRequest(1L, 5)), TipoComprobante.BOLETA, null), vendedor);

        String hoy = LocalDate.now(ZoneId.of("America/Lima")).format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        verify(tickets).avanzarCorrelativo(eq(10L), any());
        assertThat(t.numero()).isEqualTo("T-" + hoy + "-0007");
        assertThat(t.estado()).isEqualTo(TicketPedido.Estado.PENDIENTE);
        assertThat(t.identificacion()).isEqualTo(Identificacion.SIN_DOCUMENTO);
        assertThat(t.total()).isEqualByComparingTo("5.00");
        verify(stocks, never()).save(any()); // CU02: el stock no cambia hasta el cobro
    }

    @Test
    void confirmarSinComprobanteSeRechaza() {
        assertThatThrownBy(() -> servicio.confirmar(pedido(new LineaRequest(1L, 1)), vendedor))
                .hasMessage("Seleccione Boleta o Factura");
        verify(tickets, never()).avanzarCorrelativo(any(), any());
    }
}
