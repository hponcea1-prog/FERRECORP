package com.ferrecorp.repository;

import com.ferrecorp.model.Comprobante;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ComprobanteRepository extends JpaRepository<Comprobante, Long> {

    Optional<Comprobante> findByVentaId(Long ventaId);

    List<Comprobante> findByVentaIdIn(Collection<Long> ventaIds);

    /** PS5-7: pendientes con intentos disponibles cuyo último envío fue antes de {@code antesDe}. */
    List<Comprobante> findByEstadoSunatAndIntentosEnvioLessThanAndFechaUltimoEnvioBefore(
            Comprobante.EstadoSunat estado, int intentos, LocalDateTime antesDe);

    /** Pendientes que nunca se intentaron enviar (por ejemplo, los del Sprint 4). */
    List<Comprobante> findByEstadoSunatAndFechaUltimoEnvioIsNull(Comprobante.EstadoSunat estado);

    List<Comprobante> findTop200ByOrderByIdDesc();

    /** C17: comprobantes emitidos en el mes. */
    List<Comprobante> findByFechaEmisionGreaterThanEqualAndFechaEmisionLessThanOrderByFechaEmisionAsc(
            LocalDateTime desde, LocalDateTime hasta);
}
