package com.ferrecorp.repository;

import com.ferrecorp.model.CajaPausa;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CajaPausaRepository extends JpaRepository<CajaPausa, Long> {

    /** La pausa en curso de la sesión (sin fecha de fin). */
    Optional<CajaPausa> findFirstBySesionCajaIdAndFinIsNullOrderByIdDesc(Long sesionCajaId);
}
