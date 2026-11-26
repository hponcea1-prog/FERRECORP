package com.ferrecorp.repository;

import com.ferrecorp.model.Empleado;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface EmpleadoRepository extends JpaRepository<Empleado, Long> {

    Optional<Empleado> findByUsuario(String usuario);

    boolean existsByUsuario(String usuario);

    /**
     * Lista y busca empleados por nombre (CU18).
     * Si {@code sedeId} es NULL se listan todas las sedes; si no, solo esa sede.
     */
    @Query("""
            SELECT e FROM Empleado e LEFT JOIN e.sede s
            WHERE (:nombre IS NULL OR LOWER(e.nombres) LIKE LOWER(CONCAT('%', :nombre, '%')))
              AND (:sedeId IS NULL OR s.id = :sedeId)
            ORDER BY e.activo DESC, e.nombres ASC
            """)
    List<Empleado> buscar(@Param("nombre") String nombre, @Param("sedeId") Long sedeId);
}
