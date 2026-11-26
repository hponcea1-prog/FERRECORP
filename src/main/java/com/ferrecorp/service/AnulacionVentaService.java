package com.ferrecorp.service;

import com.ferrecorp.model.*;
import com.ferrecorp.repository.*;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.Objects;

/**
 * CU24 / RF33 / C17: el Encargado anula una venta. En una sola transacción devuelve el stock al costo
 * con que se vendió (PS5-8, D4), deja la venta y el comprobante como anulados y emite la nota de crédito.
 * El envío de la nota a SUNAT va después, fuera de esta transacción (PS5-6).
 */
@Service
public class AnulacionVentaService {

    private final VentaRepository ventas;
    private final ComprobanteRepository comprobantes;
    private final NotaCreditoRepository notas;
    private final SerieComprobanteRepository series;
    private final StockSedeRepository stocks;
    private final InventarioService inventarioService;
    private final DevolucionRepository devoluciones;

    public AnulacionVentaService(VentaRepository ventas, ComprobanteRepository comprobantes, NotaCreditoRepository notas,
                                 SerieComprobanteRepository series, StockSedeRepository stocks,
                                 InventarioService inventarioService, DevolucionRepository devoluciones) {
        this.ventas = ventas;
        this.comprobantes = comprobantes;
        this.notas = notas;
        this.series = series;
        this.stocks = stocks;
        this.inventarioService = inventarioService;
        this.devoluciones = devoluciones;
    }

    /** @return el id de la nota de crédito emitida, para enviarla después. */
    @Transactional
    public Long anular(Long ventaId, String motivo, EmpleadoAutenticado encargado) {
        if (motivo == null || motivo.isBlank()) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "Ingrese el motivo de la anulación"); // CU24 2.1
        }
        Venta v = ventas.bloquear(ventaId)
                .filter(x -> encargado.esGeneral() || Objects.equals(x.getTicket().getSede().getId(), encargado.sedeId()))
                .orElseThrow(() -> new NegocioException(HttpStatus.NOT_FOUND, "Venta no encontrada"));
        if (v.getEstado() == Venta.Estado.ANULADA) {
            throw new NegocioException(HttpStatus.CONFLICT, "La venta ya está anulada"); // CU16 2.1
        }
        if (devoluciones.existsByVentaId(v.getId())) { // PS6-4: evita dos notas de crédito por lo mismo
            throw new NegocioException(HttpStatus.CONFLICT,
                    "La venta tiene devoluciones: no se puede anular. Registre una devolución por lo que queda");
        }
        Comprobante c = comprobantes.findByVentaId(v.getId())
                .orElseThrow(() -> new NegocioException(HttpStatus.CONFLICT, "La venta no tiene comprobante"));
        Long sedeId = v.getTicket().getSede().getId();
        String texto = motivo.trim();

        // CU24 4: devuelve el stock al costo de venta y recalcula el promedio (D4). Orden por producto: sin bloqueos cruzados.
        v.getDetalles().stream()
                .sorted(Comparator.comparing(d -> d.getProducto().getId()))
                .forEach(d -> {
                    Long productoId = d.getProducto().getId();
                    stocks.crearSiNoExiste(productoId, sedeId);
                    StockSede s = stocks.bloquear(productoId, sedeId).orElseThrow();
                    s.setCostoPromedio(ReglasInventario.nuevoCostoPromedio(
                            s.getStock(), s.getCostoPromedio(), d.getCantidad(), d.getCostoUnitario()));
                    s.setStock(s.getStock() + d.getCantidad());
                    stocks.save(s);
                    inventarioService.registrarMovimiento(productoId, sedeId, MovimientoStock.Tipo.ANULACION_VENTA,
                            d.getCantidad(), s.getStock(), d.getCostoUnitario(), null, texto, v.getId(), encargado);
                });

        // CU24 5: venta y comprobante anulados, con usuario, fecha, hora y motivo (RNF15, RNF16).
        v.anular(texto, encargado.id());
        ventas.save(v);
        c.anular(texto, encargado.id());
        comprobantes.save(c);

        // C17: nota de crédito por el total, con la serie de la sede (BC01 / FC01).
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
        n.setMotivoSunat(NotaCredito.MotivoSunat.ANULACION_OPERACION);
        n.setMotivo(texto);
        n.setSubtotal(c.getSubtotal());
        n.setIgv(c.getIgv());
        n.setTotal(c.getTotal());
        n.setEmpleadoId(encargado.id());
        return notas.saveAndFlush(n).getId();
    }
}
