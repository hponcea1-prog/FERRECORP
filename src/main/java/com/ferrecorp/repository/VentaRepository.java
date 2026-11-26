package com.ferrecorp.repository;

import com.ferrecorp.model.Venta;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface VentaRepository extends JpaRepository<Venta, Long> {

    /** Bloquea la venta mientras se anula, para que no se anule dos veces (CU24). */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM Venta v WHERE v.id = :id")
    java.util.Optional<Venta> bloquear(@Param("id") Long id);

    /** PS6-8: ventas completadas del periodo y la sede (NULL = todas). */
    @Query("""
            SELECT v FROM Venta v
            WHERE v.estado = com.ferrecorp.model.Venta.Estado.COMPLETADA
              AND v.fechaVenta >= :desde AND v.fechaVenta < :hasta
              AND (:sedeId IS NULL OR v.ticket.sede.id = :sedeId)
            """)
    List<Venta> completadasEnPeriodo(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta,
                                     @Param("sedeId") Long sedeId);

    /**
     * CU15: ventas con filtros opcionales. {@code sedeId} NULL = todas las sedes.
     * El texto del cliente busca en el nombre o en el número de documento.
     */
    @Query("""
            SELECT DISTINCT v FROM Venta v
            LEFT JOIN v.cliente c
            JOIN v.ticket t
            WHERE v.fechaVenta >= :desde AND v.fechaVenta < :hasta
              AND (:sedeId IS NULL OR t.sede.id = :sedeId)
              AND (:vendedorId IS NULL OR t.vendedor.id = :vendedorId)
              AND (:cliente IS NULL
                   OR LOWER(c.nombreRazonSocial) LIKE LOWER(CONCAT('%', :cliente, '%'))
                   OR c.numeroDocumento LIKE CONCAT(:cliente, '%'))
              AND (:productoId IS NULL OR EXISTS (
                   SELECT 1 FROM VentaDetalle d WHERE d.venta = v AND d.producto.id = :productoId))
            ORDER BY v.fechaVenta DESC
            LIMIT 500
            """)
    List<Venta> buscar(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta,
                       @Param("sedeId") Long sedeId, @Param("vendedorId") Long vendedorId,
                       @Param("cliente") String cliente, @Param("productoId") Long productoId);
}
