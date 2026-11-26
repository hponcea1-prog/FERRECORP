package com.ferrecorp.repository;

import com.ferrecorp.model.StockSede;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface StockSedeRepository extends JpaRepository<StockSede, Long> {

    /**
     * Crea la fila de stock en 0 si todavía no existe (PS2-8).
     * INSERT IGNORE evita el choque si dos operaciones llegan a la vez.
     */
    @Modifying
    @Query(value = "INSERT IGNORE INTO stock_sede (producto_id, sede_id, stock, costo_promedio) VALUES (:productoId, :sedeId, 0, 0)",
            nativeQuery = true)
    void crearSiNoExiste(@Param("productoId") Long productoId, @Param("sedeId") Long sedeId);

    /** Lee y bloquea la fila (SELECT … FOR UPDATE) hasta que termine la transacción (RNF06). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM StockSede s WHERE s.productoId = :productoId AND s.sedeId = :sedeId")
    Optional<StockSede> bloquear(@Param("productoId") Long productoId, @Param("sedeId") Long sedeId);

    Optional<StockSede> findByProductoIdAndSedeId(Long productoId, Long sedeId);

    List<StockSede> findBySedeId(Long sedeId);

    List<StockSede> findByProductoId(Long productoId);
}
