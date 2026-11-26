package com.ferrecorp.repository;

import com.ferrecorp.model.MovimientoStock;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MovimientoStockRepository extends JpaRepository<MovimientoStock, Long> {

    /** Kardex de un producto en una sede, del más reciente al más antiguo. */
    List<MovimientoStock> findByProductoIdAndSedeIdOrderByFechaDescIdDesc(Long productoId, Long sedeId);
}
