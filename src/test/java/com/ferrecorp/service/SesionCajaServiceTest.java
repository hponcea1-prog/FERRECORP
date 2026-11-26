package com.ferrecorp.service;

import com.ferrecorp.dto.CajaDtos.AperturaRequest;
import com.ferrecorp.dto.CajaDtos.CierreRequest;
import com.ferrecorp.model.*;
import com.ferrecorp.model.SesionCaja.Estado;
import com.ferrecorp.repository.*;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** CU21 (abrir), C08 (mínimo de la primera apertura), CU22 (arqueo) y D2 (anulación al cerrar la última caja). */
@ExtendWith(MockitoExtension.class)
class SesionCajaServiceTest {

    @Mock CajaRepository cajas;
    @Mock SesionCajaRepository sesiones;
    @Mock CajaPausaRepository pausas;
    @Mock EmpleadoRepository empleados;
    @Mock SedeRepository sedes;
    @Mock TicketPedidoRepository tickets;
    @Mock ConfiguracionService configuracion;

    SesionCajaService servicio;
    final EmpleadoAutenticado cajero = new EmpleadoAutenticado(9L, "caja", Rol.CAJERO, 10L);
    Caja caja;

    @BeforeEach
    void preparar() {
        servicio = new SesionCajaService(cajas, sesiones, pausas, empleados, sedes, tickets, configuracion);
        Sede sede = new Sede();
        sede.setId(10L);
        sede.setNombre("Sede");
        caja = new Caja();
        caja.setId(1L);
        caja.setSede(sede);
        caja.setNombre("Caja 1");
        caja.setActivo(true);
        lenient().when(cajas.findById(1L)).thenReturn(Optional.of(caja));
        lenient().when(sesiones.findFirstByCajeroIdAndEstadoIn(eq(9L), any())).thenReturn(Optional.empty());
        lenient().when(sesiones.findByCajaIdInAndEstadoIn(any(), any())).thenReturn(List.of());
        lenient().when(configuracion.decimal(eq(ConfiguracionService.MONTO_MIN_APERTURA_CAJA), any())).thenReturn(new BigDecimal("100.00"));
        lenient().when(sesiones.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(sesiones.totalPorMetodo(any(), any())).thenReturn(BigDecimal.ZERO);
    }

    @Test
    void primeraAperturaDelDiaExigeElMinimo() { // C08
        when(sesiones.existsByCajaIdAndFechaAperturaGreaterThanEqual(eq(1L), any())).thenReturn(false);
        assertThatThrownBy(() -> servicio.abrir(new AperturaRequest(1L, new BigDecimal("99.99")), cajero))
                .hasMessageContaining("al menos S/ 100.00");
        servicio.abrir(new AperturaRequest(1L, new BigDecimal("100.00")), cajero);
    }

    @Test
    void reaperturaDelMismoDiaAceptaCero() { // PS4-3
        when(sesiones.existsByCajaIdAndFechaAperturaGreaterThanEqual(eq(1L), any())).thenReturn(true);
        var r = servicio.abrir(new AperturaRequest(1L, BigDecimal.ZERO), cajero);
        assertThat(r.estado()).isEqualTo(Estado.ABIERTA);
    }

    @Test
    void cajeroConCajaAbiertaNoAbreOtra() { // CU21 1.1
        when(sesiones.findFirstByCajeroIdAndEstadoIn(eq(9L), any())).thenReturn(Optional.of(new SesionCaja()));
        assertThatThrownBy(() -> servicio.abrir(new AperturaRequest(1L, new BigDecimal("100")), cajero))
                .hasMessage("La caja ya está abierta");
    }

    private SesionCaja sesionAbierta() {
        SesionCaja s = mock(SesionCaja.class, withSettings().defaultAnswer(CALLS_REAL_METHODS));
        s.setCaja(caja);
        s.setCajero(new Empleado());
        s.setMontoInicial(new BigDecimal("100.00"));
        s.setEstado(Estado.ABIERTA);
        lenient().doReturn(55L).when(s).getId();
        when(sesiones.findFirstByCajeroIdAndEstadoIn(eq(9L), any())).thenReturn(Optional.of(s));
        lenient().when(sesiones.bloquear(55L)).thenReturn(Optional.of(s));
        return s;
    }

    @Test
    void cierreCalculaFaltanteYAnulaPendientesSiEsLaUltimaCaja() { // CU22, D2
        SesionCaja s = sesionAbierta();
        when(sesiones.totalPorMetodo(55L, Venta.MetodoPago.EFECTIVO)).thenReturn(new BigDecimal("250.00"));
        when(sesiones.contarAbiertasEnSede(10L, 55L)).thenReturn(0L);
        when(tickets.anularPendientesDeSede(eq(10L), any(), eq(SesionCajaService.MOTIVO_ANULACION_AUTOMATICA), eq(9L), any()))
                .thenReturn(3);

        var r = servicio.cerrar(new CierreRequest(new BigDecimal("340.00")), cajero);

        assertThat(s.getEfectivoEsperado()).isEqualByComparingTo("350.00"); // 100 inicial + 250 efectivo
        assertThat(s.getDiferencia()).isEqualByComparingTo("-10.00");
        assertThat(r.resultadoArqueo()).isEqualTo("FALTANTE");
        assertThat(s.getEstado()).isEqualTo(Estado.CERRADA);
        assertThat(r.ticketsAnulados()).isEqualTo(3);
        verify(sedes).bloquear(10L);
    }

    @Test
    void siQuedanOtrasCajasAbiertasNoAnulaTickets() { // CU22 5.1
        sesionAbierta();
        when(sesiones.contarAbiertasEnSede(10L, 55L)).thenReturn(1L);
        var r = servicio.cerrar(new CierreRequest(new BigDecimal("100.00")), cajero);
        assertThat(r.ticketsAnulados()).isNull();
        assertThat(r.resultadoArqueo()).isEqualTo("CUADRA");
        verify(tickets, never()).anularPendientesDeSede(any(), any(), any(), any(), any());
    }

    @Test
    void conLaCajaEnPausaNoSeCobra() { // C10
        SesionCaja s = sesionAbierta();
        s.setEstado(Estado.PAUSADA);
        assertThatThrownBy(() -> servicio.sesionParaCobrar(cajero)).hasMessage("La caja está en pausa: reanúdela para cobrar");
    }
}
