package com.ferrecorp.repository;

import com.ferrecorp.model.Caja;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CajaRepository extends JpaRepository<Caja, Long> {

    boolean existsBySedeIdAndNombreIgnoreCase(Long sedeId, String nombre);

    List<Caja> findBySedeIdOrderByNombreAsc(Long sedeId);

    List<Caja> findAllByOrderBySedeNombreAscNombreAsc();
}
