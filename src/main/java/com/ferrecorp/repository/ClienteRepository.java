package com.ferrecorp.repository;

import com.ferrecorp.model.Cliente;
import com.ferrecorp.model.Cliente.TipoDocumento;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ClienteRepository extends JpaRepository<Cliente, Long> {

    Optional<Cliente> findByTipoDocumentoAndNumeroDocumento(TipoDocumento tipo, String numero);

    /** CU28 / CU04: busca por número de documento o por nombre. Máximo 100 resultados. */
    @Query("""
            SELECT c FROM Cliente c
            WHERE (:texto IS NULL
                   OR c.numeroDocumento LIKE CONCAT(:texto, '%')
                   OR LOWER(c.nombreRazonSocial) LIKE LOWER(CONCAT('%', :texto, '%')))
            ORDER BY c.nombreRazonSocial ASC
            LIMIT 100
            """)
    List<Cliente> buscar(@Param("texto") String texto);
}
