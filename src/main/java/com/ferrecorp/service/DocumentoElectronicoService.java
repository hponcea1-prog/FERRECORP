package com.ferrecorp.service;

import com.ferrecorp.model.Comprobante;
import com.ferrecorp.model.NotaCredito;
import com.ferrecorp.model.Venta;
import com.ferrecorp.repository.ComprobanteRepository;
import com.ferrecorp.repository.NotaCreditoRepository;
import com.ferrecorp.repository.VentaRepository;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** HU5.7 / PS5-9: comprobantes y notas de crédito con su estado ante SUNAT. */
@Service
public class DocumentoElectronicoService {

    /** Fila de la pantalla «Comprobantes». {@code tipo}: BOLETA, FACTURA o NOTA_CREDITO. */
    public record DocumentoResponse(String tipo, Long id, Long ventaId, String numero, String modifica, LocalDateTime fecha,
                                    String sede, String cliente, BigDecimal total, String estado,
                                    Comprobante.EstadoSunat estadoSunat, String sunatDescripcion, int intentos,
                                    String enlacePdf) {
    }

    private final ComprobanteRepository comprobantes;
    private final NotaCreditoRepository notas;
    private final VentaRepository ventas;

    public DocumentoElectronicoService(ComprobanteRepository comprobantes, NotaCreditoRepository notas, VentaRepository ventas) {
        this.comprobantes = comprobantes;
        this.notas = notas;
        this.ventas = ventas;
    }

    /** Los 200 comprobantes y las 200 notas más recientes; el Encargado de sede ve solo los suyos (PS4-11). */
    @Transactional(readOnly = true)
    public List<DocumentoResponse> listar(Comprobante.EstadoSunat estado, EmpleadoAutenticado actor) {
        List<Comprobante> cs = comprobantes.findTop200ByOrderByIdDesc();
        List<NotaCredito> ns = notas.findTop200ByOrderByIdDesc();
        Set<Long> ventaIds = new HashSet<>();
        cs.forEach(c -> ventaIds.add(c.getVentaId()));
        ns.forEach(n -> ventaIds.add(n.getVentaId()));
        Map<Long, Venta> porId = ventas.findAllById(ventaIds).stream().collect(Collectors.toMap(Venta::getId, Function.identity()));

        return Stream.concat(
                        cs.stream().map(c -> {
                            Venta v = porId.get(c.getVentaId());
                            return new DocumentoResponse(c.getTipo().name(), c.getId(), c.getVentaId(), c.numeroCompleto(), null,
                                    c.getFechaEmision(), v.getTicket().getSede().getNombre(), c.getClienteNombre(), c.getTotal(),
                                    c.getEstado().name(), c.getEstadoSunat(), c.getSunatDescripcion(), c.getIntentosEnvio(),
                                    c.getEnlacePdf());
                        }),
                        ns.stream().map(n -> {
                            Venta v = porId.get(n.getVentaId());
                            return new DocumentoResponse("NOTA_CREDITO", n.getId(), n.getVentaId(), n.numeroCompleto(),
                                    n.getComprobante().numeroCompleto(), n.getFechaEmision(), v.getTicket().getSede().getNombre(),
                                    n.getComprobante().getClienteNombre(), n.getTotal(), "EMITIDO", n.getEstadoSunat(),
                                    n.getSunatDescripcion(), n.getIntentosEnvio(), n.getEnlacePdf());
                        }))
                .filter(d -> actor.esGeneral() || Objects.equals(sedeDe(porId.get(d.ventaId())), actor.sedeId()))
                .filter(d -> estado == null || d.estadoSunat() == estado)
                .sorted(Comparator.comparing(DocumentoResponse::fecha).reversed())
                .toList();
    }

    private static Long sedeDe(Venta v) {
        return v.getTicket().getSede().getId();
    }
}
