package com.ferrecorp.service;

import com.ferrecorp.dto.CajaDtos.*;
import com.ferrecorp.model.*;
import com.ferrecorp.repository.ComprobanteRepository;
import com.ferrecorp.repository.SerieComprobanteRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;

/** Emisión del comprobante con serie y correlativo de la sede (RF25, RF26, CU10, C14, PS4-1, PS4-7). */
@Service
public class ComprobanteService {

    static final String POR_CONFIGURAR = "(por configurar)";

    private final SerieComprobanteRepository series;
    private final ComprobanteRepository comprobantes;
    private final ConfiguracionService configuracion;
    private final com.ferrecorp.repository.NotaCreditoRepository notas;
    private final com.ferrecorp.repository.VentaRepository ventas;

    public ComprobanteService(SerieComprobanteRepository series, ComprobanteRepository comprobantes,
                              ConfiguracionService configuracion, com.ferrecorp.repository.NotaCreditoRepository notas,
                              com.ferrecorp.repository.VentaRepository ventas) {
        this.series = series;
        this.comprobantes = comprobantes;
        this.configuracion = configuracion;
        this.notas = notas;
        this.ventas = ventas;
    }

    /**
     * CU10 pasos 1–3: bloquea la serie, toma el siguiente número y guarda el comprobante.
     * Debe llamarse dentro de la transacción del cobro. Nace como PENDIENTE_ENVIO (PS4-7).
     */
    Comprobante emitir(Venta venta, TicketPedido ticket) {
        Comprobante.Tipo tipo = ticket.getTipoComprobante() == TicketPedido.TipoComprobante.FACTURA
                ? Comprobante.Tipo.FACTURA : Comprobante.Tipo.BOLETA;
        SerieComprobante serie = series.bloquear(ticket.getSede().getId(), SerieComprobante.Tipo.valueOf(tipo.name()))
                .orElseThrow(() -> new NegocioException(HttpStatus.INTERNAL_SERVER_ERROR,
                        "La sede no tiene serie de " + tipo.name().toLowerCase() + " configurada"));
        int numero = serie.siguiente();
        series.save(serie);

        Comprobante c = new Comprobante();
        c.setVentaId(venta.getId());
        c.setTipo(tipo);
        c.setSerie(serie.getSerie());
        c.setNumero(numero);
        c.setFechaEmision(venta.getFechaVenta());
        Cliente cliente = ticket.getCliente();
        if (cliente == null) {
            c.setClienteNombre(Comprobante.CLIENTES_VARIOS); // boleta simple (C07)
        } else {
            c.setClienteTipoDoc(cliente.getTipoDocumento());
            c.setClienteNumDoc(cliente.getNumeroDocumento());
            c.setClienteNombre(cliente.getNombreRazonSocial());
        }
        c.setSubtotal(venta.getSubtotal());
        c.setIgv(venta.getIgv());
        c.setTotal(venta.getTotal());
        return comprobantes.saveAndFlush(c);
    }

    /** Datos del emisor (PS4-10). Vacío → «(por configurar)». */
    EmisorResponse emisor() {
        return new EmisorResponse(valor("empresa_ruc"), valor("empresa_razon_social"),
                configuracion.texto("empresa_nombre_comercial", "FERRECORP"), valor("empresa_direccion_fiscal"));
    }

    /** Detalle por id, ya fuera de la transacción del cobro (para mostrar el estado SUNAT tras el envío). */
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public VentaResponse respuestaDe(Long ventaId) {
        return respuesta(ventas.findById(ventaId).orElseThrow());
    }

    /** Todo lo que se imprime en el comprobante y se ve en el detalle de la venta (C14, CU16). */
    VentaResponse respuesta(Venta v) {
        Comprobante c = comprobantes.findByVentaId(v.getId()).orElse(null);
        TicketPedido t = v.getTicket();
        Plazo plazo = plazo(v);
        NotaCredito nc = notas.findFirstByVentaIdOrderByIdDesc(v.getId()).orElse(null);
        return new VentaResponse(v.getId(), c == null ? null : c.numeroCompleto(), c == null ? null : c.getTipo(),
                c == null ? null : c.getFechaEmision(), c == null ? null : c.getEstadoSunat(), emisor(),
                t.getSede().getNombre(), t.getSede().getDireccion(),
                c == null || c.getClienteTipoDoc() == null ? null : c.getClienteTipoDoc() + " " + c.getClienteNumDoc(),
                c == null ? null : c.getClienteNombre(), t.getNumero(), t.getVendedor().getNombres(),
                v.getCajero().getNombres(), v.getSesionCaja().getCaja().getNombre(),
                v.getDetalles().stream().map(d -> new LineaComprobanteResponse(d.getId(), d.getProducto().getCodigo(),
                        d.getProducto().getNombre(), d.getCantidad(), d.getPrecioUnitario(), d.getSubtotal(),
                        d.getCantidadDevuelta())).toList(),
                v.getSubtotal(), v.getIgv(), v.getTotal(), v.getMetodoPago(), v.getMontoRecibido(), v.getVuelto(),
                v.getTipoTarjeta(), v.getNumeroOperacion(), v.getEstado(), v.getFechaLimiteDevolucion(),
                plazo.estado(), plazo.minutos(), c == null ? null : c.getSunatDescripcion(), c == null ? null : c.getEnlacePdf(),
                v.getMotivoAnulacion(), nc == null ? null : nc.numeroCompleto(), nc == null ? null : nc.getEstadoSunat());
    }

    record Plazo(String estado, long minutos) {
    }

    /** C14 / PS6-5: EN_PLAZO, DEVUELTA_PARCIAL, DEVUELTA o PLAZO_VENCIDO (y ANULADA). */
    static Plazo plazo(Venta v) {
        if (v.getEstado() == Venta.Estado.ANULADA) {
            return new Plazo("ANULADA", 0);
        }
        int vendido = v.getDetalles().stream().mapToInt(VentaDetalle::getCantidad).sum();
        int devuelto = v.getDetalles().stream().mapToInt(VentaDetalle::getCantidadDevuelta).sum();
        long minutos = Math.max(0, Duration.between(LocalDateTime.now(), v.getFechaLimiteDevolucion()).toMinutes());
        if (vendido > 0 && devuelto >= vendido) {
            return new Plazo("DEVUELTA", 0);
        }
        boolean vigente = !LocalDateTime.now().isAfter(v.getFechaLimiteDevolucion());
        if (devuelto > 0) {
            return new Plazo("DEVUELTA_PARCIAL", vigente ? minutos : 0);
        }
        return vigente ? new Plazo("EN_PLAZO", minutos) : new Plazo("PLAZO_VENCIDO", 0);
    }

    private String valor(String clave) {
        String v = configuracion.texto(clave, "");
        return v.isBlank() ? POR_CONFIGURAR : v;
    }
}
