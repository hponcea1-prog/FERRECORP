package com.ferrecorp.repository;

import com.ferrecorp.model.SerieComprobante;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface SerieComprobanteRepository extends JpaRepository<SerieComprobante, Long> {

    /** Bloquea la serie al emitir, para que dos cajas no saquen el mismo número (RF26). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM SerieComprobante s WHERE s.sedeId = :sedeId AND s.tipo = :tipo")
    Optional<SerieComprobante> bloquear(@Param("sedeId") Long sedeId, @Param("tipo") SerieComprobante.Tipo tipo);

    /** PS4-1: crea las cuatro series de una sede nueva (B/F + 3 dígitos, BC/FC + 2 dígitos). */
    @Modifying
    @Query(value = """
            INSERT IGNORE INTO serie_comprobante (sede_id, tipo, serie) VALUES
            (:sedeId, 'BOLETA',     CONCAT('B',  LPAD(:sedeId, 3, '0'))),
            (:sedeId, 'FACTURA',    CONCAT('F',  LPAD(:sedeId, 3, '0'))),
            (:sedeId, 'NC_BOLETA',  CONCAT('BC', LPAD(:sedeId, 2, '0'))),
            (:sedeId, 'NC_FACTURA', CONCAT('FC', LPAD(:sedeId, 2, '0')))
            """, nativeQuery = true)
    void crearSeriesDeSede(@Param("sedeId") Long sedeId);
}
