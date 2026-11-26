package com.ferrecorp.repository;

import com.ferrecorp.model.Producto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ProductoRepository extends JpaRepository<Producto, Long> {

    /** Mayor número usado en los códigos P0001… (D5). Devuelve 0 si no hay productos. */
    @Query(value = "SELECT COALESCE(MAX(CAST(SUBSTRING(codigo, 2) AS UNSIGNED)), 0) FROM producto", nativeQuery = true)
    long maximoCorrelativo();

    List<Producto> findByActivoTrue();

    /** Productos activos cuyo nombre o código contiene el texto (CU12 paso 4). */
    @Query("""
            SELECT p FROM Producto p
            WHERE p.activo = TRUE
              AND (:texto IS NULL
                   OR LOWER(p.nombre) LIKE LOWER(CONCAT('%', :texto, '%'))
                   OR LOWER(p.codigo) LIKE LOWER(CONCAT('%', :texto, '%')))
            ORDER BY p.nombre ASC
            """)
    List<Producto> buscarActivos(@Param("texto") String texto);
}
