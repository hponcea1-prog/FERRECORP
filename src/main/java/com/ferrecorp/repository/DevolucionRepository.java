package com.ferrecorp.repository;

import com.ferrecorp.model.Devolucion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DevolucionRepository extends JpaRepository<Devolucion, Long> {

    boolean existsByVentaId(Long ventaId);

    List<Devolucion> findByVentaIdOrderByFechaAsc(Long ventaId);

    Optional<Devolucion> findByNotaCreditoId(Long notaCreditoId);

    /** Devoluciones de varias ventas (para el margen bruto de CU15, PS6-10). */
    List<Devolucion> findByVentaIdIn(Collection<Long> ventaIds);

    /** PS6-8: devoluciones (sin IGV) de las ventas completadas del periodo y la sede. */
    @Query("""
            SELECT COALESCE(SUM(d.subtotal), 0) FROM Devolucion d, Venta v
            WHERE v.id = d.ventaId AND v.estado = com.ferrecorp.model.Venta.Estado.COMPLETADA
              AND v.fechaVenta >= :desde AND v.fechaVenta < :hasta
              AND (:sedeId IS NULL OR v.ticket.sede.id = :sedeId)
            """)
    BigDecimal sumarSubtotal(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta,
                             @Param("sedeId") Long sedeId);
}
