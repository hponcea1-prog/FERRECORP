package com.ferrecorp.service;

import com.ferrecorp.dto.CajaDtos.*;
import com.ferrecorp.model.Comprobante;
import com.ferrecorp.model.Venta;
import com.ferrecorp.repository.ComprobanteRepository;
import com.ferrecorp.repository.VentaRepository;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Registro de ventas del Encargado (CU15, CU16, C14). La ganancia del periodo llega en el Sprint 6. */
@Service
public class VentaConsultaService {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    private final VentaRepository ventas;
    private final ComprobanteRepository comprobantes;
    private final ComprobanteService comprobanteService;
    private final FinanzasService finanzas;

    public VentaConsultaService(VentaRepository ventas, ComprobanteRepository comprobantes,
                                ComprobanteService comprobanteService, FinanzasService finanzas) {
        this.ventas = ventas;
        this.comprobantes = comprobantes;
        this.comprobanteService = comprobanteService;
        this.finanzas = finanzas;
    }

    /** CU15: filtros por fechas (por defecto hoy), sede, vendedor, cliente y producto. */
    @Transactional(readOnly = true)
    public ConsultaVentasResponse buscar(LocalDate desde, LocalDate hasta, Long sedeId, Long vendedorId,
                                         String cliente, Long productoId, EmpleadoAutenticado actor) {
        LocalDate hoy = LocalDate.now(LIMA);
        LocalDate d = desde == null ? hoy : desde;
        LocalDate h = hasta == null ? d : hasta;
        if (h.isBefore(d)) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "La fecha final no puede ser anterior a la inicial");
        }
        Long sede = actor.esGeneral() ? sedeId : actor.sedeId(); // PS4-11
        String texto = cliente == null || cliente.isBlank() ? null : cliente.trim();

        List<Venta> lista = ventas.buscar(d.atStartOfDay(), h.plusDays(1).atStartOfDay(), sede, vendedorId, texto, productoId);
        Map<Long, Comprobante> porVenta = lista.isEmpty() ? Map.of()
                : comprobantes.findByVentaIdIn(lista.stream().map(Venta::getId).toList()).stream()
                .collect(Collectors.toMap(Comprobante::getVentaId, Function.identity()));

        List<VentaResumenResponse> filas = lista.stream().map(v -> {
            Comprobante c = porVenta.get(v.getId());
            ComprobanteService.Plazo p = ComprobanteService.plazo(v);
            return new VentaResumenResponse(v.getId(), c == null ? null : c.numeroCompleto(), v.getFechaVenta(),
                    v.getTicket().getSede().getNombre(), c == null ? null : c.getClienteNombre(),
                    v.getTicket().getVendedor().getNombres(), v.getCajero().getNombres(), v.getMetodoPago(),
                    v.getTotal(), v.getEstado(), v.getFechaLimiteDevolucion(), p.estado(), p.minutos());
        }).toList();
        BigDecimal total = lista.stream().filter(v -> v.getEstado() == Venta.Estado.COMPLETADA)
                .map(Venta::getTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new ConsultaVentasResponse(filas, filas.size(), total, finanzas.margenBruto(lista)); // PS6-10
    }

    /** CU16: detalle de la venta con todo lo necesario para reimprimir el comprobante. */
    @Transactional(readOnly = true)
    public VentaResponse detalle(Long id, EmpleadoAutenticado actor) {
        Venta v = ventas.findById(id)
                .filter(x -> actor.esGeneral() || Objects.equals(x.getTicket().getSede().getId(), actor.sedeId()))
                .orElseThrow(() -> new NegocioException(HttpStatus.NOT_FOUND, "Venta no encontrada"));
        return comprobanteService.respuesta(v);
    }
}
