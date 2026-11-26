package com.ferrecorp.service;

import com.ferrecorp.dto.FinanzasDtos.FilaReporteResponse;
import com.ferrecorp.dto.FinanzasDtos.ReporteMensualResponse;
import com.ferrecorp.model.Comprobante;
import com.ferrecorp.model.NotaCredito;
import com.ferrecorp.model.Venta;
import com.ferrecorp.repository.ComprobanteRepository;
import com.ferrecorp.repository.NotaCreditoRepository;
import com.ferrecorp.repository.SedeRepository;
import com.ferrecorp.repository.VentaRepository;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** C17 / PS6-9: comprobantes y notas de crédito del mes para el contador; las notas restan. */
@Service
public class ReporteMensualService {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final ComprobanteRepository comprobantes;
    private final NotaCreditoRepository notas;
    private final VentaRepository ventas;
    private final SedeRepository sedes;

    public ReporteMensualService(ComprobanteRepository comprobantes, NotaCreditoRepository notas, VentaRepository ventas,
                                 SedeRepository sedes) {
        this.comprobantes = comprobantes;
        this.notas = notas;
        this.ventas = ventas;
        this.sedes = sedes;
    }

    @Transactional(readOnly = true)
    public ReporteMensualResponse generar(int anio, int mes, Long sedeId, EmpleadoAutenticado actor) {
        if (mes < 1 || mes > 12) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "Mes no válido");
        }
        YearMonth ym = YearMonth.of(anio, mes);
        LocalDateTime ini = ym.atDay(1).atStartOfDay(), fin = ym.plusMonths(1).atDay(1).atStartOfDay();
        Long sede = actor.esGeneral() ? sedeId : actor.sedeId();

        List<Comprobante> cs = comprobantes.findByFechaEmisionGreaterThanEqualAndFechaEmisionLessThanOrderByFechaEmisionAsc(ini, fin);
        List<NotaCredito> ns = notas.findByFechaEmisionGreaterThanEqualAndFechaEmisionLessThanOrderByFechaEmisionAsc(ini, fin);
        Set<Long> ids = new HashSet<>();
        cs.forEach(c -> ids.add(c.getVentaId()));
        ns.forEach(n -> ids.add(n.getVentaId()));
        Map<Long, Venta> porId = ventas.findAllById(ids).stream().collect(Collectors.toMap(Venta::getId, Function.identity()));

        // Filtro por sede con el id de la venta de cada documento.
        java.util.function.Predicate<Long> deLaSede = ventaId -> sede == null
                || (porId.containsKey(ventaId) && Objects.equals(porId.get(ventaId).getTicket().getSede().getId(), sede));

        List<FilaReporteResponse> filas = Stream.concat(
                        cs.stream().filter(c -> deLaSede.test(c.getVentaId()))
                                .map(c -> new FilaReporteResponse(c.getFechaEmision(), c.getTipo().name(), c.numeroCompleto(), null,
                                        sedeDe(porId, c.getVentaId()), doc(c.getClienteTipoDoc(), c.getClienteNumDoc()),
                                        c.getClienteNombre(), c.getSubtotal(), c.getIgv(), c.getTotal(), c.getEstado().name(),
                                        c.getEstadoSunat().name())),
                        ns.stream().filter(n -> deLaSede.test(n.getVentaId()))
                                .map(n -> new FilaReporteResponse(n.getFechaEmision(), "NOTA_CREDITO", n.numeroCompleto(),
                                        n.getComprobante().numeroCompleto(), sedeDe(porId, n.getVentaId()),
                                        doc(n.getComprobante().getClienteTipoDoc(), n.getComprobante().getClienteNumDoc()),
                                        n.getComprobante().getClienteNombre(), n.getSubtotal().negate(), n.getIgv().negate(),
                                        n.getTotal().negate(), "EMITIDO", n.getEstadoSunat().name())))
                .sorted(Comparator.comparing(FilaReporteResponse::fecha))
                .toList();

        // Todo suma: un comprobante anulado aparece en positivo y su nota de crédito en negativo, así que se netean.
        BigDecimal gravada = BigDecimal.ZERO, igv = BigDecimal.ZERO, total = BigDecimal.ZERO;
        for (FilaReporteResponse f : filas) {
            gravada = gravada.add(f.gravada());
            igv = igv.add(f.igv());
            total = total.add(f.total());
        }
        String nombreSede = sede == null ? "Todas las sedes" : sedes.findById(sede).map(s -> s.getNombre()).orElse("Sede " + sede);
        return new ReporteMensualResponse(anio, mes, nombreSede, filas, gravada, igv, total);
    }

    /** PS6-9: CSV con «;», UTF-8 con BOM, para que Excel en español lo abra bien. */
    public byte[] csv(ReporteMensualResponse r) {
        StringBuilder sb = new StringBuilder("﻿");
        sb.append("Fecha;Tipo;Número;Modifica;Sede;Documento cliente;Cliente;Op. gravada;IGV;Total;Estado;Estado SUNAT\r\n");
        for (FilaReporteResponse f : r.filas()) {
            sb.append(String.join(";", f.fecha().format(FECHA), f.tipo(), f.numero(), nn(f.modifica()), csvTexto(f.sede()),
                    nn(f.clienteDocumento()), csvTexto(f.clienteNombre()), numero(f.gravada()), numero(f.igv()),
                    numero(f.total()), f.estado(), f.estadoSunat())).append("\r\n");
        }
        sb.append(";;;;;;TOTAL;").append(numero(r.totalGravada())).append(';').append(numero(r.totalIgv())).append(';')
                .append(numero(r.total())).append(";;\r\n");
        return sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    private static String sedeDe(Map<Long, Venta> porId, Long ventaId) {
        Venta v = porId.get(ventaId);
        return v == null ? "" : v.getTicket().getSede().getNombre();
    }

    private static String doc(com.ferrecorp.model.Cliente.TipoDocumento tipo, String numero) {
        return tipo == null ? "" : tipo + " " + numero;
    }

    private static String nn(String s) {
        return s == null ? "" : s;
    }

    /** Decimal con coma, como lo espera Excel en español. */
    private static String numero(BigDecimal n) {
        return n.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString().replace('.', ',');
    }

    private static String csvTexto(String s) {
        if (s == null) {
            return "";
        }
        String limpio = s.replace("\"", "\"\"");
        return limpio.contains(";") || limpio.contains("\"") ? "\"" + limpio + "\"" : limpio;
    }
}
