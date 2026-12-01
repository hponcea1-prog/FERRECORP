package com.ferrecorp.repository;

import com.ferrecorp.model.TicketPedido;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public interface TicketPedidoRepository extends JpaRepository<TicketPedido, Long> {

    /**
     * Avanza el contador de tickets de la sede y el día en una sola instrucción atómica (PS3-1).
     * La fila queda bloqueada hasta el final de la transacción, así que dos tickets no comparten número.
     */
    @Modifying
    @Query(value = """
            INSERT INTO ticket_correlativo (sede_id, fecha, ultimo) VALUES (:sedeId, :fecha, LAST_INSERT_ID(1))
            ON DUPLICATE KEY UPDATE ultimo = LAST_INSERT_ID(ultimo + 1)
            """, nativeQuery = true)
    void avanzarCorrelativo(@Param("sedeId") Long sedeId, @Param("fecha") LocalDate fecha);

    /** Número que dejó {@link #avanzarCorrelativo} en esta misma conexión. */
    @Query(value = "SELECT LAST_INSERT_ID()", nativeQuery = true)
    long ultimoCorrelativo();

    /** CU20: buscar el ticket por número dentro de la sede del cajero. */
    java.util.Optional<TicketPedido> findBySedeIdAndNumero(Long sedeId, String numero);

    /** Bloquea el ticket mientras se cobra o se anula, para que no se cobre dos veces. */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM TicketPedido t WHERE t.id = :id")
    java.util.Optional<TicketPedido> bloquear(@Param("id") Long id);

    /** D2 / PS4-4: anula los tickets pendientes de la sede creados antes de {@code hasta}. Devuelve cuántos. */
    @Modifying
    @Query("""
            UPDATE TicketPedido t SET t.estado = com.ferrecorp.model.TicketPedido.Estado.ANULADO,
                   t.motivoAnulacion = :motivo, t.anuladoPor = :empleadoId, t.fechaAnulacion = :ahora
            WHERE t.sede.id = :sedeId AND t.estado = com.ferrecorp.model.TicketPedido.Estado.PENDIENTE
              AND t.fechaCreacion < :hasta
            """)
    int anularPendientesDeSede(@Param("sedeId") Long sedeId, @Param("hasta") LocalDateTime hasta,
                               @Param("motivo") String motivo, @Param("empleadoId") Long empleadoId,
                               @Param("ahora") LocalDateTime ahora);

    /**
     * C32 / C39: tickets por cobrar de la sede, del más antiguo al más reciente (orden de llegada a caja).
     * Trae solo las columnas de la lista en una consulta (sin cargar líneas ni entidades) y hasta {@code limite} filas.
     * Columnas: id, numero, fechaCreacion, vendedor, documento del cliente, nombre del cliente, tipo de comprobante, total.
     */
    @Query("""
            SELECT t.id, t.numero, t.fechaCreacion, v.nombres, c.numeroDocumento, c.nombreRazonSocial,
                   t.tipoComprobante, t.total
            FROM TicketPedido t JOIN t.vendedor v LEFT JOIN t.cliente c
            WHERE t.sede.id = :sedeId AND t.estado = com.ferrecorp.model.TicketPedido.Estado.PENDIENTE
            ORDER BY t.fechaCreacion ASC, t.id ASC
            """)
    List<Object[]> porCobrar(@Param("sedeId") Long sedeId, org.springframework.data.domain.Pageable limite);

    /** C39: cuántos tickets por cobrar tiene la sede en total (la lista muestra solo los primeros). */
    @Query("SELECT COUNT(t) FROM TicketPedido t WHERE t.sede.id = :sedeId AND t.estado = com.ferrecorp.model.TicketPedido.Estado.PENDIENTE")
    long contarPorCobrar(@Param("sedeId") Long sedeId);

    /** PS3-8: tickets del vendedor en un rango de fechas (su día). */
    List<TicketPedido> findByVendedorIdAndFechaCreacionBetweenOrderByFechaCreacionDesc(
            Long vendedorId, LocalDateTime desde, LocalDateTime hasta);
}
