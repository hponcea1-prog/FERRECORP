package com.ferrecorp.repository;

import com.ferrecorp.model.Comprobante;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ComprobanteRepository extends JpaRepository<Comprobante, Long> {

    Optional<Comprobante> findByVentaId(Long ventaId);

    List<Comprobante> findByVentaIdIn(Collection<Long> ventaIds);

    /** PS5-7: pendientes con intentos disponibles cuyo último envío fue antes de {@code antesDe}. */
    List<Comprobante> findByEstadoSunatAndIntentosEnvioLessThanAndFechaUltimoEnvioBefore(
            Comprobante.EstadoSunat estado, int intentos, LocalDateTime antesDe);

    /** Pendientes que nunca se intentaron enviar (por ejemplo, los del Sprint 4). */
    List<Comprobante> findByEstadoSunatAndFechaUltimoEnvioIsNull(Comprobante.EstadoSunat estado);

    List<Comprobante> findTop200ByOrderByIdDesc();

    /**
     * C39: filas de la pantalla «Comprobantes» sin las columnas JSON (MEDIUMTEXT) ni cargar la venta entera.
     * Columnas: tipo, id, ventaId, serie, numero, fechaEmision, clienteNombre, total, estado, estadoSunat,
     * sunatDescripcion, intentosEnvio, enlacePdf, nombre de la sede.
     */
    @org.springframework.data.jpa.repository.Query("""
            SELECT c.tipo, c.id, c.ventaId, c.serie, c.numero, c.fechaEmision, c.clienteNombre, c.total, c.estado,
                   c.estadoSunat, c.sunatDescripcion, c.intentosEnvio, c.enlacePdf, s.nombre
            FROM Comprobante c JOIN Venta v ON v.id = c.ventaId JOIN v.ticket t JOIN t.sede s
            WHERE (:sedeId IS NULL OR s.id = :sedeId) AND (:estado IS NULL OR c.estadoSunat = :estado)
            ORDER BY c.id DESC
            """)
    List<Object[]> filasRecientes(@org.springframework.data.repository.query.Param("sedeId") Long sedeId,
                                  @org.springframework.data.repository.query.Param("estado") Comprobante.EstadoSunat estado,
                                  org.springframework.data.domain.Pageable limite);

    /** C17: comprobantes emitidos en el mes. */
    List<Comprobante> findByFechaEmisionGreaterThanEqualAndFechaEmisionLessThanOrderByFechaEmisionAsc(
            LocalDateTime desde, LocalDateTime hasta);
}
