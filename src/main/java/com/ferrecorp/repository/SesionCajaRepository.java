package com.ferrecorp.repository;

import com.ferrecorp.model.SesionCaja;
import com.ferrecorp.model.SesionCaja.Estado;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SesionCajaRepository extends JpaRepository<SesionCaja, Long> {

    /** La sesión abierta o pausada del cajero (como máximo una, PS4-2). */
    Optional<SesionCaja> findFirstByCajeroIdAndEstadoIn(Long cajeroId, Collection<Estado> estados);

    /** Sesiones abiertas o pausadas de varias cajas (para saber cuáles están ocupadas). */
    List<SesionCaja> findByCajaIdInAndEstadoIn(Collection<Long> cajaIds, Collection<Estado> estados);

    /** C08 / PS4-3: ¿esta caja ya se abrió hoy? */
    boolean existsByCajaIdAndFechaAperturaGreaterThanEqual(Long cajaId, LocalDateTime desde);

    /** D2 / PS4-4: sesiones abiertas o pausadas de la sede, sin contar la que se está cerrando. */
    @Query("""
            SELECT COUNT(s) FROM SesionCaja s
            WHERE s.caja.sede.id = :sedeId AND s.estado <> com.ferrecorp.model.SesionCaja.Estado.CERRADA AND s.id <> :excluir
            """)
    long contarAbiertasEnSede(@Param("sedeId") Long sedeId, @Param("excluir") Long excluirSesionId);

    /** Bloquea la sesión del cajero mientras se cobra o se cierra. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM SesionCaja s WHERE s.id = :id")
    Optional<SesionCaja> bloquear(@Param("id") Long id);

    /** Total cobrado en la sesión con un método de pago (ventas completadas). */
    @Query("""
            SELECT COALESCE(SUM(v.total), 0) FROM Venta v
            WHERE v.sesionCaja.id = :sesionId AND v.metodoPago = :metodo
              AND v.estado = com.ferrecorp.model.Venta.Estado.COMPLETADA
            """)
    BigDecimal totalPorMetodo(@Param("sesionId") Long sesionId, @Param("metodo") com.ferrecorp.model.Venta.MetodoPago metodo);

    @Query("SELECT COUNT(v) FROM Venta v WHERE v.sesionCaja.id = :sesionId")
    long contarVentas(@Param("sesionId") Long sesionId);
}
