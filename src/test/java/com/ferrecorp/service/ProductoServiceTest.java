package com.ferrecorp.service;

import com.ferrecorp.dto.InventarioDtos.ProductoRequest;
import com.ferrecorp.model.Producto;
import com.ferrecorp.model.Rol;
import com.ferrecorp.repository.ProductoRepository;
import com.ferrecorp.repository.StockSedeRepository;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** CU11 (registrar), D5 (código), RF07 (nombre similar) y PS2-4 (mayorista). */
@ExtendWith(MockitoExtension.class)
class ProductoServiceTest {

    @Mock ProductoRepository productos;
    @Mock StockSedeRepository stocks;
    @Mock SedeService sedeService;
    @Mock com.ferrecorp.repository.SedeRepository sedes;
    @Mock ConfiguracionService configuracion;

    ProductoService servicio;
    final EmpleadoAutenticado encargado = new EmpleadoAutenticado(1L, "admin", Rol.ENCARGADO, null);

    @BeforeEach
    void preparar() {
        servicio = new ProductoService(productos, stocks, sedeService, sedes, configuracion);
    }

    @Test
    void editarAvisaSiElPrecioQuedaBajoElCostoYPermiteConfirmar() { // PS4-12
        Producto cemento = existente(1, "P0001", "Cemento");
        when(productos.findById(1L)).thenReturn(Optional.of(cemento));
        com.ferrecorp.model.StockSede s = new com.ferrecorp.model.StockSede();
        s.setProductoId(1L);
        s.setSedeId(10L);
        s.setCostoPromedio(new BigDecimal("51.0000"));
        when(stocks.findByProductoId(1L)).thenReturn(List.of(s));
        com.ferrecorp.model.Sede sede = new com.ferrecorp.model.Sede();
        sede.setNombre("Trujillo_Esperanza");
        when(sedes.findById(10L)).thenReturn(Optional.of(sede));
        when(configuracion.decimal(any(), any())).thenReturn(new BigDecimal("0.18"));

        // Venta 70.00 → 59.32 sin IGV (bien); mayorista 50.00 → 42.37 sin IGV (bajo el costo 51.00)
        var datos = new ProductoRequest("Cemento", null, new BigDecimal("30"), new BigDecimal("70.00"),
                new BigDecimal("50.00"), 10, 5);
        assertThatThrownBy(() -> servicio.editar(1L, datos, false, false))
                .isInstanceOfSatisfying(NegocioException.class, e -> {
                    assertThat(e.getCodigo()).isEqualTo(ProductoService.CODIGO_PRECIO_BAJO_COSTO);
                    assertThat(e.getMessage()).contains("precio mayorista S/ 50.00 (S/ 42.37 sin IGV)")
                            .contains("costo promedio S/ 51.00 en Trujillo_Esperanza")
                            .doesNotContain("precio de venta");
                });
        verify(productos, never()).save(any());

        when(productos.save(any())).thenAnswer(inv -> inv.getArgument(0));
        assertThat(servicio.editar(1L, datos, false, true).precioMayorista()).isEqualByComparingTo("50.00");
    }

    private static ProductoRequest req(String nombre, String precio, String mayorista, Integer cantMay) {
        return new ProductoRequest(nombre, null, new BigDecimal("30"),
                precio == null ? null : new BigDecimal(precio),
                mayorista == null ? null : new BigDecimal(mayorista), cantMay, 5);
    }

    private static Producto existente(long id, String codigo, String nombre) {
        Producto p = new Producto();
        p.setId(id);
        p.setCodigo(codigo);
        p.setNombre(nombre);
        p.setActivo(true);
        return p;
    }

    @Test
    void asignaElSiguienteCodigoCorrelativoSinPrecioNiStock() {
        when(productos.findByActivoTrue()).thenReturn(List.of());
        when(productos.maximoCorrelativo()).thenReturn(41L);
        when(productos.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        var r = servicio.registrar(req("Alicate", null, null, null), false, encargado);

        assertThat(r.codigo()).isEqualTo("P0042");
        assertThat(r.precioVenta()).isNull(); // PS2-1
        assertThat(r.activo()).isTrue();
    }

    @Test
    void advierteNombreSimilarYPermiteConfirmar() {
        when(productos.findByActivoTrue()).thenReturn(List.of(existente(1, "P0001", "Martillo 16 oz")));

        assertThatThrownBy(() -> servicio.registrar(req("martillo 16oz", null, null, null), false, encargado))
                .isInstanceOfSatisfying(NegocioException.class, e -> {
                    assertThat(e.getCodigo()).isEqualTo(ProductoService.CODIGO_NOMBRE_SIMILAR);
                    assertThat(e.getMessage()).contains("P0001 Martillo 16 oz");
                });
        verify(productos, never()).saveAndFlush(any());

        // CU11 4.1: el Encargado confirma y se registra.
        when(productos.maximoCorrelativo()).thenReturn(1L);
        when(productos.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
        assertThat(servicio.registrar(req("martillo 16oz", null, null, null), true, encargado).codigo()).isEqualTo("P0002");
    }

    @Test
    void mayoristaDebeSerMenorQueElPrecioDeVenta() {
        assertThatThrownBy(() -> servicio.registrar(req("Pala", "20.00", "20.00", 10), true, encargado))
                .hasMessage("El precio mayorista debe ser menor que el precio de venta");
    }

    @Test
    void mayoristaYCantidadVanJuntos() {
        assertThatThrownBy(() -> servicio.registrar(req("Pala", "20.00", "18.00", null), true, encargado))
                .hasMessageContaining("juntos");
    }

    @Test
    void mayoristaSinPrecioDeVentaSeRechaza() {
        assertThatThrownBy(() -> servicio.registrar(req("Pala", null, "18.00", 10), true, encargado))
                .hasMessage("Para usar precio mayorista, primero fije el precio de venta");
    }
}
