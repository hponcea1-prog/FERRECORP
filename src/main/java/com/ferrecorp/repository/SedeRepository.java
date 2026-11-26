package com.ferrecorp.repository;

import com.ferrecorp.model.Sede;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SedeRepository extends JpaRepository<Sede, Long> {

    boolean existsByNombreIgnoreCase(String nombre);

    boolean existsByCodigoEstablecimiento(String codigoEstablecimiento);

    List<Sede> findAllByOrderByNombreAsc();

    /** D2: bloquea la sede al cerrar una caja, para que dos cierres simultáneos no se salten la anulación. */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("SELECT s FROM Sede s WHERE s.id = :id")
    java.util.Optional<Sede> bloquear(@org.springframework.data.repository.query.Param("id") Long id);
}
