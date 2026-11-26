package com.ferrecorp.repository;

import com.ferrecorp.model.Gasto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface GastoRepository extends JpaRepository<Gasto, Long> {

    /** Gastos del periodo, con filtros opcionales de sede y categoría (incluye los anulados, para verlos). */
    @Query("""
            SELECT g FROM Gasto g
            WHERE g.fecha >= :desde AND g.fecha <= :hasta
              AND (:sedeId IS NULL OR g.sede.id = :sedeId)
              AND (:categoria IS NULL OR g.categoria = :categoria)
            ORDER BY g.fecha DESC, g.id DESC
            """)
    List<Gasto> buscar(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta,
                       @Param("sedeId") Long sedeId, @Param("categoria") Gasto.Categoria categoria);

    /** PS6-8: total de gastos no anulados por categoría. Cada fila: [categoria, suma]. */
    @Query("""
            SELECT g.categoria, SUM(g.monto) FROM Gasto g
            WHERE g.anulado = FALSE AND g.fecha >= :desde AND g.fecha <= :hasta
              AND (:sedeId IS NULL OR g.sede.id = :sedeId)
            GROUP BY g.categoria
            """)
    List<Object[]> sumarPorCategoria(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta,
                                     @Param("sedeId") Long sedeId);
}
