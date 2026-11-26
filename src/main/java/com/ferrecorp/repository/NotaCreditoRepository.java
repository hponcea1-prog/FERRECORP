package com.ferrecorp.repository;

import com.ferrecorp.model.Comprobante;
import com.ferrecorp.model.NotaCredito;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface NotaCreditoRepository extends JpaRepository<NotaCredito, Long> {

    Optional<NotaCredito> findFirstByVentaIdOrderByIdDesc(Long ventaId);

    /** PS5-7: pendientes con intentos disponibles cuyo último envío fue antes de {@code antesDe}. */
    List<NotaCredito> findByEstadoSunatAndIntentosEnvioLessThanAndFechaUltimoEnvioBefore(
            Comprobante.EstadoSunat estado, int intentos, LocalDateTime antesDe);

    List<NotaCredito> findByEstadoSunatAndFechaUltimoEnvioIsNull(Comprobante.EstadoSunat estado);

    List<NotaCredito> findTop200ByOrderByIdDesc();

    /** C17: notas de crédito emitidas en el mes. */
    List<NotaCredito> findByFechaEmisionGreaterThanEqualAndFechaEmisionLessThanOrderByFechaEmisionAsc(
            LocalDateTime desde, LocalDateTime hasta);
}
