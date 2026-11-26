package com.ferrecorp.repository;

import com.ferrecorp.model.IngresoMercaderia;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface IngresoMercaderiaRepository extends JpaRepository<IngresoMercaderia, Long> {

    /** Últimos 100 ingresos de una sede, del más reciente al más antiguo. */
    List<IngresoMercaderia> findTop100BySedeIdOrderByFechaRegistroDescIdDesc(Long sedeId);
}
