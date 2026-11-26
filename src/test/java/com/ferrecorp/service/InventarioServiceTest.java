package com.ferrecorp.service;

import com.ferrecorp.dto.InventarioDtos.AjusteRequest;
import com.ferrecorp.dto.InventarioDtos.IngresoRequest;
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
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** CU26 (ingreso), D4 (costo promedio), HU2.8 (precio), C18 (ajuste) y RNF06 (stock ≥ 0). */
@ExtendWith(MockitoExtension.class)
class InventarioServiceTest {

    @Mock ProductoService productoService;
    @Mock ProveedorService proveedorService;
    @Mock SedeService sedeService;
    @Mock ConfiguracionService configuracion;
    @Mock ProductoRepository productos;
    @Mock StockSedeRepository stocks;
    @Mock IngresoMercaderiaRepository ingresos;
    @Mock MovimientoStockRepository movimientos;
    @Mock EmpleadoRepository empleados;

    InventarioService servicio;
    final EmpleadoAutenticado encargado = new EmpleadoAutenticado(1L, "admin", Rol.ENCARGADO, 10L);
    Producto producto;
    Sede sede;
    StockSede stock;

    @BeforeEach
    void preparar() {
        servicio = new InventarioService(productoService, proveedorService, sedeService, configuracion,
                productos, stocks, ingresos, movimientos, empleados);
        producto = new Producto();
        producto.setId(5L);
        producto.setCodigo("P0005");
        producto.setNombre("Martillo");
        producto.setMargenUtilidad(new BigDecimal("30"));
        sede = new Sede();
        sede.setId(10L);
        sede.setNombre("Sede 10");
        stock = new StockSede();
        stock.setProductoId(5L);
        stock.setSedeId(10L);
        stock.setStock(10);
        stock.setCostoPromedio(new BigDecimal("5.0000"));

        lenient().when(productoService.activo(5L)).thenReturn(producto);
        lenient().when(sedeService.resolverSede(any(), any())).thenReturn(sede);
        lenient().when(stocks.bloquear(5L, 10L)).thenReturn(Optional.of(stock));
        lenient().when(configuracion.decimal(anyString(), any())).thenReturn(new BigDecimal("0.18"));
        lenient().when(movimientos.save(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(empleados.getReferenceById(1L)).thenReturn(new Empleado());
    }

    private IngresoRequest ingreso(int cantidad, String costo, LocalDate fecha, boolean actualizar, String precio) {
        return new IngresoRequest(5L, null, 3L, cantidad, new BigDecimal(costo), fecha, null, actualizar,
                precio == null ? null : new BigDecimal(precio));
    }

    @Test
    void ingresoSumaStockRecalculaPromedioYRegistraKardex() {
        Proveedor prov = new Proveedor();
        prov.setNombre("Prov");
        when(proveedorService.activo(3L)).thenReturn(prov);
        when(ingresos.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var r = servicio.registrarIngreso(ingreso(30, "7.00", LocalDate.now(), false, null), encargado);

        assertThat(stock.getStock()).isEqualTo(40);
        assertThat(stock.getCostoPromedio()).isEqualByComparingTo("6.5000");   // (10×5 + 30×7) / 40
        assertThat(r.mensaje()).isEqualTo("Ingreso registrado. Nuevo stock: 40");
        assertThat(r.pvpSugerido()).isEqualByComparingTo("9.97");             // 6.50 × 1.30 × 1.18 = 9.971

        ArgumentCaptor<MovimientoStock> mov = ArgumentCaptor.forClass(MovimientoStock.class);
        verify(movimientos).save(mov.capture());
        assertThat(mov.getValue().getTipo()).isEqualTo(MovimientoStock.Tipo.INGRESO);
        assertThat(mov.getValue().getCantidad()).isEqualTo(30);
        assertThat(mov.getValue().getStockResultante()).isEqualTo(40);
        verify(stocks).crearSiNoExiste(5L, 10L); // PS2-8
        assertThat(producto.getPrecioVenta()).isNull(); // no se tocó el precio
        assertThat(r.advertencias()).isEmpty();          // sin precio no hay aviso
    }

    @Test
    void ingresoQueSubeElCostoSobreElPrecioSeRegistraPeroAvisa() { // PS4-12
        producto.setPrecioVenta(new BigDecimal("7.00"));       // 5.93 sin IGV
        when(proveedorService.activo(3L)).thenReturn(new Proveedor());
        when(ingresos.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var r = servicio.registrarIngreso(ingreso(30, "7.00", LocalDate.now(), false, null), encargado); // costo → 6.50

        assertThat(stock.getStock()).isEqualTo(40);           // el ingreso se registra igual
        assertThat(r.advertencias()).singleElement().asString()
                .contains("precio de venta S/ 7.00 (S/ 5.93 sin IGV)").contains("costo promedio S/ 6.50 en Sede 10");
    }

    @Test
    void ingresoActualizaPrecioSoloSiElEncargadoLoConfirma() {
        when(proveedorService.activo(3L)).thenReturn(new Proveedor());
        when(ingresos.save(any())).thenAnswer(inv -> inv.getArgument(0));

        servicio.registrarIngreso(ingreso(5, "8.00", LocalDate.now(), true, "12.50"), encargado);

        assertThat(producto.getPrecioVenta()).isEqualByComparingTo("12.50");
        verify(productos).save(producto);
    }

    @Test
    void fechaDeIngresoFuturaSeRechaza() {
        when(proveedorService.activo(3L)).thenReturn(new Proveedor());
        assertThatThrownBy(() -> servicio.registrarIngreso(ingreso(5, "8.00", LocalDate.now().plusDays(2), false, null), encargado))
                .hasMessage("La fecha del ingreso no puede ser futura");
        verify(stocks, never()).save(any());
    }

    @Test
    void ajusteNoDejaElStockEnNegativo() {
        var ajuste = new AjusteRequest(5L, null, -11, MovimientoStock.Motivo.ROTURA, null);
        assertThatThrownBy(() -> servicio.ajustar(ajuste, encargado))
                .hasMessage("El ajuste dejaría el stock en negativo (stock actual: 10)");
        verify(stocks, never()).save(any());
        verify(movimientos, never()).save(any());
    }

    @Test
    void ajusteRestaConMotivoYUsaElCostoPromedioVigente() {
        var m = servicio.ajustar(new AjusteRequest(5L, null, -2, MovimientoStock.Motivo.ROTURA, "Caída"), encargado);

        assertThat(stock.getStock()).isEqualTo(8);
        assertThat(stock.getCostoPromedio()).isEqualByComparingTo("5.0000"); // el ajuste no cambia el promedio
        assertThat(m.tipo()).isEqualTo(MovimientoStock.Tipo.AJUSTE);
        assertThat(m.motivo()).isEqualTo(MovimientoStock.Motivo.ROTURA);
        assertThat(m.costoUnitario()).isEqualByComparingTo("5.0000");
    }
}
