package com.ferrecorp.service;

import com.ferrecorp.model.Comprobante;
import com.ferrecorp.repository.ComprobanteRepository;
import com.ferrecorp.repository.NotaCreditoRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.stream.Stream;

/**
 * PS5-7: cada minuto revisa los documentos «Pendiente de envío» y reintenta los que ya esperaron
 * {@code facturacion_reintento_minutos}, hasta {@code facturacion_max_intentos} intentos.
 * Sin facturador configurado no hace nada.
 */
@Component
public class ReintentoFacturacion {

    private static final Comprobante.EstadoSunat PENDIENTE = Comprobante.EstadoSunat.PENDIENTE_ENVIO;

    private final FacturacionElectronicaService facturacion;
    private final ComprobanteRepository comprobantes;
    private final NotaCreditoRepository notas;
    private final ConfiguracionService configuracion;

    public ReintentoFacturacion(FacturacionElectronicaService facturacion, ComprobanteRepository comprobantes,
                                NotaCreditoRepository notas, ConfiguracionService configuracion) {
        this.facturacion = facturacion;
        this.comprobantes = comprobantes;
        this.notas = notas;
        this.configuracion = configuracion;
    }

    @Scheduled(initialDelay = 60_000, fixedDelay = 60_000)
    public void reintentarPendientes() {
        if (!facturacion.configurado()) {
            return;
        }
        int minutos = configuracion.entero("facturacion_reintento_minutos", 5);
        int maximo = configuracion.entero("facturacion_max_intentos", 10);
        LocalDateTime antesDe = LocalDateTime.now().minusMinutes(minutos);

        Stream.concat(comprobantes.findByEstadoSunatAndFechaUltimoEnvioIsNull(PENDIENTE).stream(),
                        comprobantes.findByEstadoSunatAndIntentosEnvioLessThanAndFechaUltimoEnvioBefore(PENDIENTE, maximo, antesDe).stream())
                .map(Comprobante::getId).distinct()
                .forEach(facturacion::enviarComprobante);

        Stream.concat(notas.findByEstadoSunatAndFechaUltimoEnvioIsNull(PENDIENTE).stream(),
                        notas.findByEstadoSunatAndIntentosEnvioLessThanAndFechaUltimoEnvioBefore(PENDIENTE, maximo, antesDe).stream())
                .map(n -> n.getId()).distinct()
                .forEach(facturacion::enviarNotaCredito);
    }
}
