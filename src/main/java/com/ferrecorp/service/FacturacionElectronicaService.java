package com.ferrecorp.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ferrecorp.integracion.FacturadorCliente;
import com.ferrecorp.integracion.FacturadorCliente.Respuesta;
import com.ferrecorp.model.*;
import com.ferrecorp.repository.ComprobanteRepository;
import com.ferrecorp.repository.NotaCreditoRepository;
import com.ferrecorp.repository.VentaRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Comprobante electrónico: arma el JSON (formato Nubefact, manual v3.1) y lo envía (RF28, CU10, RNF17, PS5-5…PS5-7).
 * Cada envío va en su propia transacción, después del cobro o la anulación, para no frenarlos (PS5-6).
 */
@Service
public class FacturacionElectronicaService {

    private static final Logger log = LoggerFactory.getLogger(FacturacionElectronicaService.class);
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd-MM-yyyy");
    private static final BigDecimal IGV_POR_DEFECTO = new BigDecimal("0.18");
    static final int TIPO_FACTURA = 1, TIPO_BOLETA = 2, TIPO_NOTA_CREDITO = 3;

    private final ComprobanteRepository comprobantes;
    private final NotaCreditoRepository notas;
    private final VentaRepository ventas;
    private final FacturadorCliente facturador;
    private final ConfiguracionService configuracion;
    private final ObjectMapper json;
    private final com.ferrecorp.repository.DevolucionRepository devoluciones;

    public FacturacionElectronicaService(ComprobanteRepository comprobantes, NotaCreditoRepository notas,
                                         VentaRepository ventas, FacturadorCliente facturador,
                                         ConfiguracionService configuracion, ObjectMapper json,
                                         com.ferrecorp.repository.DevolucionRepository devoluciones) {
        this.comprobantes = comprobantes;
        this.notas = notas;
        this.ventas = ventas;
        this.facturador = facturador;
        this.configuracion = configuracion;
        this.json = json;
        this.devoluciones = devoluciones;
    }

    public boolean configurado() {
        return facturador.configurado();
    }

    /** CU10 pasos 4–5 para el comprobante de una venta. Nunca lanza: el resultado queda en el estado SUNAT. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void enviarComprobante(Long comprobanteId) {
        Comprobante c = comprobantes.findById(comprobanteId).orElse(null);
        if (c == null || c.getEstadoSunat() == Comprobante.EstadoSunat.ACEPTADO) {
            return;
        }
        try {
            if (c.getJsonEnviado() == null) {
                c.setJsonEnviado(jsonComprobante(c, venta(c.getVentaId())));
            }
        } catch (Exception e) {
            // CU10 4.1: la venta sigue registrada; se podrá reintentar.
            c.setSunatDescripcion("No se pudo generar el archivo del comprobante");
            comprobantes.save(c);
            return;
        }
        enviar(c, c.getTipo() == Comprobante.Tipo.FACTURA ? TIPO_FACTURA : TIPO_BOLETA);
        comprobantes.save(c);
    }

    /** PS5-6: envío inmediato después del cobro. */
    public void enviarComprobanteDeVenta(Long ventaId) {
        comprobantes.findByVentaId(ventaId).ifPresent(c -> enviarComprobante(c.getId()));
    }

    /** Envío de la nota de crédito (C17). */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void enviarNotaCredito(Long notaId) {
        NotaCredito n = notas.findById(notaId).orElse(null);
        if (n == null || n.getEstadoSunat() == Comprobante.EstadoSunat.ACEPTADO) {
            return;
        }
        try {
            if (n.getJsonEnviado() == null) {
                n.setJsonEnviado(jsonNotaCredito(n, venta(n.getVentaId())));
            }
        } catch (Exception e) {
            n.setSunatDescripcion("No se pudo generar el archivo de la nota de crédito");
            notas.save(n);
            return;
        }
        enviar(n, TIPO_NOTA_CREDITO);
        notas.save(n);
    }

    /** Envía y actualiza el estado. «Ya existe» (código 23) → consulta en vez de duplicar (PS5-7). */
    private void enviar(DocumentoElectronico doc, int tipoNubefact) {
        doc.setIntentosEnvio(doc.getIntentosEnvio() + 1);
        doc.setFechaUltimoEnvio(LocalDateTime.now());
        Respuesta r = facturador.enviar(doc.getJsonEnviado());
        if (r.resultado() == FacturadorCliente.Resultado.YA_EXISTE) {
            r = facturador.consultar(tipoNubefact, doc.getSerie(), doc.getNumero());
        }
        aplicar(doc, r);
        log.info("Envío de {} → {}", doc.numeroCompleto(), doc.getEstadoSunat());
    }

    static void aplicar(DocumentoElectronico doc, Respuesta r) {
        switch (r.resultado()) {
            case ACEPTADO -> doc.setEstadoSunat(Comprobante.EstadoSunat.ACEPTADO);
            case RECHAZADO -> doc.setEstadoSunat(Comprobante.EstadoSunat.RECHAZADO);
            default -> doc.setEstadoSunat(Comprobante.EstadoSunat.PENDIENTE_ENVIO); // CU10 5.1
        }
        doc.setSunatDescripcion(recortar(r.descripcion(), 500));
        if (r.enlacePdf() != null && !r.enlacePdf().isBlank()) {
            doc.setEnlacePdf(recortar(r.enlacePdf(), 500));
        }
        if (r.cuerpo() != null) {
            doc.setCdrRespuesta(r.cuerpo());
        }
    }

    /** HU5.7: reenvío manual del Encargado. Permite reintentar también los rechazados. */
    public void reenviar(String tipo, Long id) {
        if ("NOTA_CREDITO".equals(tipo)) {
            notas.findById(id).ifPresent(n -> {
                if (n.getEstadoSunat() == Comprobante.EstadoSunat.RECHAZADO) {
                    n.setJsonEnviado(null); // se regenera por si se corrigieron datos
                    n.setEstadoSunat(Comprobante.EstadoSunat.PENDIENTE_ENVIO);
                    notas.save(n);
                }
            });
            enviarNotaCredito(id);
        } else {
            comprobantes.findById(id).ifPresent(c -> {
                if (c.getEstadoSunat() == Comprobante.EstadoSunat.RECHAZADO) {
                    c.setJsonEnviado(null);
                    c.setEstadoSunat(Comprobante.EstadoSunat.PENDIENTE_ENVIO);
                    comprobantes.save(c);
                }
            });
            enviarComprobante(id);
        }
    }

    // ---------------------------------------------------------------- JSON (manual Nubefact v3.1)

    /** JSON de boleta o factura («generar_comprobante»). */
    String jsonComprobante(Comprobante c, Venta v) throws Exception {
        Map<String, Object> doc = cabecera(c.getTipo() == Comprobante.Tipo.FACTURA ? TIPO_FACTURA : TIPO_BOLETA,
                c.getSerie(), c.getNumero(), c.getFechaEmision());
        cliente(doc, c.getClienteTipoDoc(), c.getClienteNumDoc(), c.getClienteNombre(),
                v.getCliente() == null ? null : v.getCliente().getDireccion());
        totalesEItems(doc, v.getDetalles(), null);
        doc.put("observaciones", "Ticket " + v.getTicket().getNumero());
        return json.writeValueAsString(doc);
    }

    /** JSON de la nota de crédito: tipo 3, documento que modifica y tipo de nota (1 o 7). */
    String jsonNotaCredito(NotaCredito n, Venta v) throws Exception {
        Comprobante c = n.getComprobante();
        Map<String, Object> doc = cabecera(TIPO_NOTA_CREDITO, n.getSerie(), n.getNumero(), n.getFechaEmision());
        cliente(doc, c.getClienteTipoDoc(), c.getClienteNumDoc(), c.getClienteNombre(),
                v.getCliente() == null ? null : v.getCliente().getDireccion());
        // Anulación: todos los ítems. Devolución (tipo 7): solo lo devuelto en esa devolución.
        Map<Long, Integer> cantidades = null;
        if (n.getMotivoSunat() == NotaCredito.MotivoSunat.DEVOLUCION_ITEMS && n.getId() != null) {
            cantidades = devoluciones.findByNotaCreditoId(n.getId())
                    .map(d -> d.getDetalles().stream().collect(java.util.stream.Collectors.toMap(
                            DevolucionDetalle::getVentaDetalleId, DevolucionDetalle::getCantidad, Integer::sum)))
                    .orElse(null);
        }
        totalesEItems(doc, v.getDetalles(), cantidades);
        doc.put("documento_que_se_modifica_tipo", c.getTipo() == Comprobante.Tipo.FACTURA ? TIPO_FACTURA : TIPO_BOLETA);
        doc.put("documento_que_se_modifica_serie", c.getSerie());
        doc.put("documento_que_se_modifica_numero", c.getNumero());
        doc.put("tipo_de_nota_de_credito", n.getMotivoSunat() == NotaCredito.MotivoSunat.ANULACION_OPERACION ? 1 : 7);
        doc.put("observaciones", recortar(n.getMotivo(), 250));
        return json.writeValueAsString(doc);
    }

    private Map<String, Object> cabecera(int tipo, String serie, int numero, LocalDateTime fecha) {
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("operacion", "generar_comprobante");
        doc.put("tipo_de_comprobante", tipo);
        doc.put("serie", serie);
        doc.put("numero", numero);
        doc.put("sunat_transaction", 1);           // venta interna
        doc.put("fecha_de_emision", fecha.format(FECHA));
        doc.put("moneda", 1);                      // soles
        doc.put("porcentaje_de_igv", igv().multiply(BigDecimal.valueOf(100)).setScale(2, RoundingMode.HALF_UP));
        doc.put("enviar_automaticamente_a_la_sunat", true);
        doc.put("enviar_automaticamente_al_cliente", false);
        doc.put("formato_de_pdf", "TICKET");
        return doc;
    }

    private static void cliente(Map<String, Object> doc, Cliente.TipoDocumento tipo, String numero, String nombre,
                                String direccion) {
        // DNI → 1, RUC → 6, boleta simple → «-» (VARIOS)
        doc.put("cliente_tipo_de_documento", tipo == null ? "-" : tipo == Cliente.TipoDocumento.RUC ? "6" : "1");
        doc.put("cliente_numero_de_documento", numero == null ? "-" : numero);
        doc.put("cliente_denominacion", recortar(nombre, 100));
        doc.put("cliente_direccion", direccion == null ? "" : recortar(direccion, 100));
    }

    /**
     * Ítems con valor sin IGV y precio con IGV. Los totales se arman desde los ítems para que el JSON
     * cuadre: total_gravada = Σ subtotal, total_igv = Σ igv, total = Σ total.
     */
    private void totalesEItems(Map<String, Object> doc, List<VentaDetalle> lineas, Map<Long, Integer> cantidades) {
        BigDecimal factor = BigDecimal.ONE.add(igv());
        BigDecimal gravada = BigDecimal.ZERO, totalIgv = BigDecimal.ZERO, total = BigDecimal.ZERO;
        List<Map<String, Object>> items = new ArrayList<>();
        for (VentaDetalle d : lineas) {
            int cantidad = cantidades == null ? d.getCantidad() : cantidades.getOrDefault(d.getId(), 0);
            if (cantidad <= 0) {
                continue;
            }
            BigDecimal precio = d.getPrecioUnitario();
            BigDecimal totalItem = precio.multiply(BigDecimal.valueOf(cantidad)).setScale(2, RoundingMode.HALF_UP);
            BigDecimal subtotal = totalItem.divide(factor, 2, RoundingMode.HALF_UP);
            BigDecimal igvItem = totalItem.subtract(subtotal);
            Map<String, Object> it = new LinkedHashMap<>();
            it.put("unidad_de_medida", "NIU");
            it.put("codigo", d.getProducto().getCodigo());
            it.put("descripcion", recortar(d.getProducto().getNombre(), 250));
            it.put("cantidad", cantidad);
            it.put("valor_unitario", precio.divide(factor, 10, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString());
            it.put("precio_unitario", precio);
            it.put("subtotal", subtotal);
            it.put("tipo_de_igv", 1);              // gravado - operación onerosa
            it.put("igv", igvItem);
            it.put("total", totalItem);
            it.put("anticipo_regularizacion", false);
            items.add(it);
            gravada = gravada.add(subtotal);
            totalIgv = totalIgv.add(igvItem);
            total = total.add(totalItem);
        }
        doc.put("total_gravada", gravada);
        doc.put("total_igv", totalIgv);
        doc.put("total", total);
        doc.put("items", items);
    }

    private BigDecimal igv() {
        return configuracion.decimal(ConfiguracionService.IGV_TASA, IGV_POR_DEFECTO);
    }

    private Venta venta(Long id) {
        return ventas.findById(id).orElseThrow(() -> new NegocioException(HttpStatus.NOT_FOUND, "Venta no encontrada"));
    }

    private static String recortar(String s, int max) {
        if (s == null) {
            return null;
        }
        String limpio = s.replace("\"", "'"); // el manual pide no enviar comillas dobles sin escapar
        return limpio.length() <= max ? limpio : limpio.substring(0, max);
    }
}
