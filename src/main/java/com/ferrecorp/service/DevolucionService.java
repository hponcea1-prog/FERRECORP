package com.ferrecorp.service;

import com.ferrecorp.dto.CajaDtos.DevolucionRequest;
import com.ferrecorp.dto.CajaDtos.LineaDevolucionRequest;
import com.ferrecorp.model.*;
import com.ferrecorp.repository.*;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * CU25 / RF34 / RF38 / D3: devolución de productos dentro de las 48 h. En una sola transacción valida el plazo
 * y las cantidades, devuelve el stock al costo de venta (PS6-3), registra la devolución y emite la nota de
 * crédito tipo 7 (C17). El envío a SUNAT va después (PS5-6).
 */
@Service
public class DevolucionService {

    static final String PLAZO_EXPIRADO = "Plazo de devolución expirado (máx. 48 horas)";
    private static final BigDecimal IGV_POR_DEFECTO = new BigDecimal("0.18");

    private final VentaRepository ventas;
    private final ComprobanteRepository comprobantes;
    private final DevolucionRepository devoluciones;
    private final NotaCreditoRepository notas;
    private final SerieComprobanteRepository series;
    private final StockSedeRepository stocks;
    private final InventarioService inventarioService;
    private final ConfiguracionService configuracion;

    public DevolucionService(VentaRepository ventas, ComprobanteRepository comprobantes, DevolucionRepository devoluciones,
                             NotaCreditoRepository notas, SerieComprobanteRepository series, StockSedeRepository stocks,
                             InventarioService inventarioService, ConfiguracionService configuracion) {
        this.ventas = ventas;
        this.comprobantes = comprobantes;
        this.devoluciones = devoluciones;
        this.notas = notas;
        this.series = series;
        this.stocks = stocks;
        this.inventarioService = inventarioService;
        this.configuracion = configuracion;
    }

    /** @return el id de la nota de crédito emitida, para enviarla después. */
    @Transactional
    public Long registrar(Long ventaId, DevolucionRequest datos, EmpleadoAutenticado encargado) {
        Venta v = ventas.bloquear(ventaId)
                .filter(x -> encargado.esGeneral() || Objects.equals(x.getTicket().getSede().getId(), encargado.sedeId()))
                .orElseThrow(() -> new NegocioException(HttpStatus.NOT_FOUND, "Venta no encontrada"));
        if (v.getEstado() == Venta.Estado.ANULADA) {
            throw new NegocioException(HttpStatus.CONFLICT, "La venta está anulada: no admite devoluciones"); // PS6-4
        }
        if (LocalDateTime.now().isAfter(v.getFechaLimiteDevolucion())) {
            throw new NegocioException(HttpStatus.CONFLICT, PLAZO_EXPIRADO); // CU25 2.1, PS6-2
        }

        // PS6-5: varias líneas de la misma venta; la misma línea repetida se suma.
        Map<Long, Integer> pedido = new LinkedHashMap<>();
        for (LineaDevolucionRequest l : datos.lineas()) {
            pedido.merge(l.ventaDetalleId(), l.cantidad(), Integer::sum);
        }
        Map<Long, VentaDetalle> lineas = v.getDetalles().stream().collect(Collectors.toMap(VentaDetalle::getId, Function.identity()));

        Devolucion dev = new Devolucion();
        dev.setVentaId(v.getId());
        dev.setMotivo(datos.motivo().trim());
        dev.setEmpleadoId(encargado.id());
        BigDecimal total = BigDecimal.ZERO;
        Long sedeId = v.getTicket().getSede().getId();

        // Orden por producto: sin bloqueos cruzados con otras operaciones de stock.
        List<Map.Entry<Long, Integer>> ordenadas = pedido.entrySet().stream()
                .sorted(Comparator.comparing(e -> lineas.containsKey(e.getKey()) ? lineas.get(e.getKey()).getProducto().getId() : 0L))
                .toList();
        for (Map.Entry<Long, Integer> e : ordenadas) {
            VentaDetalle d = lineas.get(e.getKey());
            if (d == null) {
                throw new NegocioException(HttpStatus.BAD_REQUEST, "El producto no pertenece a esta venta");
            }
            int cantidad = e.getValue();
            if (cantidad > d.disponibleParaDevolver()) { // CU25 3.1
                throw new NegocioException(HttpStatus.BAD_REQUEST, "La cantidad a devolver de " + d.getProducto().getCodigo()
                        + " supera lo vendido (se pueden devolver " + d.disponibleParaDevolver() + ")");
            }
            BigDecimal monto = d.getPrecioUnitario().multiply(BigDecimal.valueOf(cantidad)).setScale(2, RoundingMode.HALF_UP); // PS6-1
            total = total.add(monto);

            DevolucionDetalle dd = new DevolucionDetalle();
            dd.setVentaDetalleId(d.getId());
            dd.setCantidad(cantidad);
            dd.setMonto(monto);
            dev.agregarDetalle(dd);
            d.registrarDevolucion(cantidad);

            // PS6-3: el stock vuelve al costo con que se vendió.
            Long productoId = d.getProducto().getId();
            stocks.crearSiNoExiste(productoId, sedeId);
            StockSede s = stocks.bloquear(productoId, sedeId).orElseThrow();
            s.setCostoPromedio(ReglasInventario.nuevoCostoPromedio(s.getStock(), s.getCostoPromedio(), cantidad, d.getCostoUnitario()));
            s.setStock(s.getStock() + cantidad);
            stocks.save(s);
            inventarioService.registrarMovimiento(productoId, sedeId, MovimientoStock.Tipo.DEVOLUCION, cantidad, s.getStock(),
                    d.getCostoUnitario(), null, dev.getMotivo(), v.getId(), encargado);
        }

        // Monto sin IGV con el mismo criterio que el ticket (PS3-5).
        BigDecimal igv = configuracion.decimal(ConfiguracionService.IGV_TASA, IGV_POR_DEFECTO);
        BigDecimal subtotal = total.divide(BigDecimal.ONE.add(igv), 2, RoundingMode.HALF_UP);
        dev.setMontoDevuelto(total);
        dev.setSubtotal(subtotal);
        dev.setIgv(total.subtract(subtotal));
        ventas.save(v); // guarda cantidad_devuelta

        // C17: nota de crédito tipo 7 por los ítems devueltos.
        Comprobante c = comprobantes.findByVentaId(v.getId())
                .orElseThrow(() -> new NegocioException(HttpStatus.CONFLICT, "La venta no tiene comprobante"));
        boolean factura = c.getTipo() == Comprobante.Tipo.FACTURA;
        SerieComprobante serie = series.bloquear(sedeId, factura ? SerieComprobante.Tipo.NC_FACTURA : SerieComprobante.Tipo.NC_BOLETA)
                .orElseThrow(() -> new NegocioException(HttpStatus.INTERNAL_SERVER_ERROR, "La sede no tiene serie de nota de crédito"));
        int numero = serie.siguiente();
        series.save(serie);

        NotaCredito n = new NotaCredito();
        n.setComprobante(c);
        n.setVentaId(v.getId());
        n.setTipo(factura ? NotaCredito.Tipo.NC_FACTURA : NotaCredito.Tipo.NC_BOLETA);
        n.setSerie(serie.getSerie());
        n.setNumero(numero);
        n.setMotivoSunat(NotaCredito.MotivoSunat.DEVOLUCION_ITEMS);
        n.setMotivo(dev.getMotivo());
        n.setSubtotal(dev.getSubtotal());
        n.setIgv(dev.getIgv());
        n.setTotal(dev.getMontoDevuelto());
        n.setEmpleadoId(encargado.id());
        n = notas.saveAndFlush(n);

        dev.setNotaCreditoId(n.getId());
        devoluciones.save(dev);
        return n.getId();
    }
}
