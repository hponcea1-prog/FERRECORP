package com.ferrecorp.service;

import com.ferrecorp.model.Comprobante;
import com.ferrecorp.repository.ComprobanteRepository;
import com.ferrecorp.repository.NotaCreditoRepository;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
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

    public DocumentoElectronicoService(ComprobanteRepository comprobantes, NotaCreditoRepository notas) {
        this.comprobantes = comprobantes;
        this.notas = notas;
    }

    /** Cuántos comprobantes y cuántas notas, como máximo, muestra la pantalla. */
    static final int MAXIMO = 200;

    /**
     * Los 200 comprobantes y las 200 notas más recientes; el Encargado de sede ve solo los suyos (PS4-11).
     * C39: dos consultas con solo las columnas de la tabla (antes se cargaban el JSON enviado a SUNAT y la venta entera
     * de cada documento). La sede y el estado se filtran en la base, así que el de sede ve sus 200 más recientes.
     */
    @Transactional(readOnly = true)
    public List<DocumentoResponse> listar(Comprobante.EstadoSunat estado, EmpleadoAutenticado actor) {
        Long sede = actor.esGeneral() ? null : actor.sedeId();
        Pageable limite = PageRequest.of(0, MAXIMO);
        return Stream.concat(
                        comprobantes.filasRecientes(sede, estado, limite).stream().map(f -> new DocumentoResponse(
                                ((Comprobante.Tipo) f[0]).name(), (Long) f[1], (Long) f[2], numero(f[3], f[4]), null,
                                (LocalDateTime) f[5], (String) f[13], (String) f[6], (BigDecimal) f[7],
                                ((Comprobante.Estado) f[8]).name(), (Comprobante.EstadoSunat) f[9], (String) f[10],
                                (Integer) f[11], (String) f[12])),
                        notas.filasRecientes(sede, estado, limite).stream().map(f -> new DocumentoResponse(
                                "NOTA_CREDITO", (Long) f[0], (Long) f[1], numero(f[2], f[3]), numero(f[4], f[5]),
                                (LocalDateTime) f[6], (String) f[13], (String) f[7], (BigDecimal) f[8], "EMITIDO",
                                (Comprobante.EstadoSunat) f[9], (String) f[10], (Integer) f[11], (String) f[12])))
                .sorted(Comparator.comparing(DocumentoResponse::fecha).reversed())
                .toList();
    }

    /** Igual que {@code DocumentoElectronico.numeroCompleto()}: B001-00000008. */
    private static String numero(Object serie, Object numero) {
        return serie + "-" + String.format("%08d", (Integer) numero);
    }
}
