package com.ferrecorp.repository;

import com.ferrecorp.model.Comprobante;
import com.ferrecorp.model.NotaCredito;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface NotaCreditoRepository extends JpaRepository<NotaCredito, Long> {

    Optional<NotaCredito> findFirstByVentaIdOrderByIdDesc(Long ventaId);

    /** PS5-7: pendientes con intentos disponibles cuyo último envío fue antes de {@code antesDe}. */
    List<NotaCredito> findByEstadoSunatAndIntentosEnvioLessThanAndFechaUltimoEnvioBefore(
            Comprobante.EstadoSunat estado, int intentos, LocalDateTime antesDe);

    List<NotaCredito> findByEstadoSunatAndFechaUltimoEnvioIsNull(Comprobante.EstadoSunat estado);

    List<NotaCredito> findTop200ByOrderByIdDesc();

    /**
     * C39: filas de la pantalla «Comprobantes» para las notas de crédito, sin columnas JSON.
     * Columnas: id, ventaId, serie, numero, serie y número del comprobante que modifica, fechaEmision,
     * cliente del comprobante, total, estadoSunat, sunatDescripcion, intentosEnvio, enlacePdf, nombre de la sede.
     */
    @org.springframework.data.jpa.repository.Query("""
            SELECT n.id, n.ventaId, n.serie, n.numero, cp.serie, cp.numero, n.fechaEmision, cp.clienteNombre, n.total,
                   n.estadoSunat, n.sunatDescripcion, n.intentosEnvio, n.enlacePdf, s.nombre
            FROM NotaCredito n JOIN n.comprobante cp JOIN Venta v ON v.id = n.ventaId JOIN v.ticket t JOIN t.sede s
            WHERE (:sedeId IS NULL OR s.id = :sedeId) AND (:estado IS NULL OR n.estadoSunat = :estado)
            ORDER BY n.id DESC
            """)
    List<Object[]> filasRecientes(@org.springframework.data.repository.query.Param("sedeId") Long sedeId,
                                  @org.springframework.data.repository.query.Param("estado") Comprobante.EstadoSunat estado,
                                  org.springframework.data.domain.Pageable limite);

    /** C17: notas de crédito emitidas en el mes. */
    List<NotaCredito> findByFechaEmisionGreaterThanEqualAndFechaEmisionLessThanOrderByFechaEmisionAsc(
            LocalDateTime desde, LocalDateTime hasta);
}
