package com.ferrecorp.service;

import com.ferrecorp.dto.CajaDtos.*;
import com.ferrecorp.model.*;
import com.ferrecorp.model.SesionCaja.Estado;
import com.ferrecorp.repository.*;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

/** Apertura, pausa y cierre de la caja del Cajero (RF19, RF29, CU21, CU22, C08, C10, D2). */
@Service
public class SesionCajaService {

    static final String MOTIVO_ANULACION_AUTOMATICA = "Anulado automáticamente al cerrar la última caja del día";
    private static final BigDecimal MINIMO_POR_DEFECTO = new BigDecimal("100.00");
    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    private final CajaRepository cajas;
    private final SesionCajaRepository sesiones;
    private final CajaPausaRepository pausas;
    private final EmpleadoRepository empleados;
    private final SedeRepository sedes;
    private final TicketPedidoRepository tickets;
    private final ConfiguracionService configuracion;

    public SesionCajaService(CajaRepository cajas, SesionCajaRepository sesiones, CajaPausaRepository pausas,
                             EmpleadoRepository empleados, SedeRepository sedes, TicketPedidoRepository tickets,
                             ConfiguracionService configuracion) {
        this.cajas = cajas;
        this.sesiones = sesiones;
        this.pausas = pausas;
        this.empleados = empleados;
        this.sedes = sedes;
        this.tickets = tickets;
        this.configuracion = configuracion;
    }

    /** Cajas activas y libres de la sede del cajero, con el mínimo de apertura de cada una (C08, PS4-3). */
    @Transactional(readOnly = true)
    public List<CajaDisponibleResponse> disponibles(EmpleadoAutenticado cajero) {
        List<Caja> deSede = cajas.findBySedeIdOrderByNombreAsc(sedeDe(cajero)).stream().filter(Caja::isActivo).toList();
        if (deSede.isEmpty()) {
            return List.of();
        }
        Set<Long> ocupadas = sesiones.findByCajaIdInAndEstadoIn(deSede.stream().map(Caja::getId).toList(), CajaService.EN_USO)
                .stream().map(s -> s.getCaja().getId()).collect(Collectors.toSet());
        return deSede.stream().filter(c -> !ocupadas.contains(c.getId())).map(c -> {
            boolean primera = esPrimeraAperturaDelDia(c.getId());
            return new CajaDisponibleResponse(c.getId(), c.getNombre(), primera ? minimoApertura() : BigDecimal.ZERO, primera);
        }).toList();
    }

    /** La caja abierta o pausada del cajero, con sus totales en vivo; vacío si no tiene. */
    @Transactional(readOnly = true)
    public Optional<SesionResponse> miSesion(EmpleadoAutenticado cajero) {
        return sesiones.findFirstByCajeroIdAndEstadoIn(cajero.id(), CajaService.EN_USO).map(s -> respuesta(s, true, null));
    }

    /** CU21 con C08: la primera apertura del día de la caja exige el mínimo configurado. */
    @Transactional
    public SesionResponse abrir(AperturaRequest datos, EmpleadoAutenticado cajero) {
        if (sesiones.findFirstByCajeroIdAndEstadoIn(cajero.id(), CajaService.EN_USO).isPresent()) {
            throw new NegocioException(HttpStatus.CONFLICT, "La caja ya está abierta"); // CU21 1.1
        }
        Caja caja = cajas.findById(datos.cajaId())
                .filter(c -> c.isActivo() && Objects.equals(c.getSede().getId(), sedeDe(cajero)))
                .orElseThrow(() -> new NegocioException(HttpStatus.BAD_REQUEST, "La caja no existe, está inactiva o es de otra sede"));
        sesiones.findByCajaIdInAndEstadoIn(List.of(caja.getId()), CajaService.EN_USO).stream().findFirst().ifPresent(s -> {
            throw new NegocioException(HttpStatus.CONFLICT, caja.getNombre() + " está en uso por " + s.getCajero().getNombres());
        });
        BigDecimal minimo = esPrimeraAperturaDelDia(caja.getId()) ? minimoApertura() : BigDecimal.ZERO;
        if (datos.montoInicial().compareTo(minimo) < 0) {
            throw new NegocioException(HttpStatus.BAD_REQUEST,
                    "La primera apertura del día exige al menos S/ " + minimo.setScale(2) + " para tener vuelto");
        }

        SesionCaja s = new SesionCaja();
        s.setCaja(caja);
        s.setCajero(empleados.getReferenceById(cajero.id()));
        s.setMontoInicial(datos.montoInicial());
        s.setEstado(Estado.ABIERTA);
        try {
            s = sesiones.saveAndFlush(s);
        } catch (DataIntegrityViolationException e) {
            // PS4-2: otro cajero ganó la caja en el mismo instante.
            throw new NegocioException(HttpStatus.CONFLICT, "La caja acaba de ser abierta por otro cajero");
        }
        return respuesta(s, true, null);
    }

    /** C10: pausa sin arqueo; no se puede cobrar hasta reanudar. */
    @Transactional
    public SesionResponse pausar(String motivo, EmpleadoAutenticado cajero) {
        SesionCaja s = sesionActiva(cajero);
        if (s.getEstado() == Estado.PAUSADA) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "La caja ya está en pausa");
        }
        CajaPausa p = new CajaPausa();
        p.setSesionCajaId(s.getId());
        p.setMotivo(motivo.trim());
        pausas.save(p);
        s.setEstado(Estado.PAUSADA);
        return respuesta(sesiones.save(s), true, null);
    }

    @Transactional
    public SesionResponse reanudar(EmpleadoAutenticado cajero) {
        SesionCaja s = sesionActiva(cajero);
        if (s.getEstado() != Estado.PAUSADA) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "La caja no está en pausa");
        }
        terminarPausa(s.getId());
        s.setEstado(Estado.ABIERTA);
        return respuesta(sesiones.save(s), true, null);
    }

    /**
     * CU22: arqueo y cierre. Si era la última caja abierta o pausada de la sede, anula los tickets
     * pendientes de hoy y anteriores (D2, PS4-4).
     */
    @Transactional
    public SesionResponse cerrar(CierreRequest datos, EmpleadoAutenticado cajero) {
        SesionCaja actual = sesionActiva(cajero);
        Long sedeId = actual.getCaja().getSede().getId();
        sedes.bloquear(sedeId); // dos cierres a la vez en la misma sede se ejecutan uno tras otro
        SesionCaja s = sesiones.bloquear(actual.getId()).orElseThrow();

        BigDecimal efectivo = sesiones.totalPorMetodo(s.getId(), Venta.MetodoPago.EFECTIVO);
        BigDecimal esperado = s.getMontoInicial().add(efectivo); // PS4-9
        s.setTotalEfectivo(efectivo);
        s.setTotalYape(sesiones.totalPorMetodo(s.getId(), Venta.MetodoPago.YAPE));
        s.setTotalTarjeta(sesiones.totalPorMetodo(s.getId(), Venta.MetodoPago.TARJETA));
        s.setEfectivoEsperado(esperado);
        s.setEfectivoContado(datos.efectivoContado());
        s.setDiferencia(datos.efectivoContado().subtract(esperado));
        s.setFechaCierre(LocalDateTime.now());
        if (s.getEstado() == Estado.PAUSADA) {
            terminarPausa(s.getId());
        }
        s.setEstado(Estado.CERRADA);
        sesiones.saveAndFlush(s);

        Integer anulados = null;
        if (sesiones.contarAbiertasEnSede(sedeId, s.getId()) == 0) {
            LocalDateTime finDeHoy = LocalDate.now(LIMA).plusDays(1).atStartOfDay();
            anulados = tickets.anularPendientesDeSede(sedeId, finDeHoy, MOTIVO_ANULACION_AUTOMATICA,
                    cajero.id(), LocalDateTime.now());
        }
        return respuesta(s, false, anulados);
    }

    /** Sesión ABIERTA del cajero, lista para cobrar. La usa el cobro. */
    SesionCaja sesionParaCobrar(EmpleadoAutenticado cajero) {
        SesionCaja s = sesionActiva(cajero);
        if (s.getEstado() == Estado.PAUSADA) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "La caja está en pausa: reanúdela para cobrar");
        }
        return sesiones.bloquear(s.getId()).orElseThrow();
    }

    SesionCaja sesionActiva(EmpleadoAutenticado cajero) {
        return sesiones.findFirstByCajeroIdAndEstadoIn(cajero.id(), CajaService.EN_USO)
                .orElseThrow(() -> new NegocioException(HttpStatus.BAD_REQUEST, "Abra su caja primero"));
    }

    // ---------- apoyo ----------

    private boolean esPrimeraAperturaDelDia(Long cajaId) {
        return !sesiones.existsByCajaIdAndFechaAperturaGreaterThanEqual(cajaId, LocalDate.now(LIMA).atStartOfDay());
    }

    private BigDecimal minimoApertura() {
        return configuracion.decimal(ConfiguracionService.MONTO_MIN_APERTURA_CAJA, MINIMO_POR_DEFECTO);
    }

    private void terminarPausa(Long sesionId) {
        pausas.findFirstBySesionCajaIdAndFinIsNullOrderByIdDesc(sesionId).ifPresent(p -> {
            p.setFin(LocalDateTime.now());
            pausas.save(p);
        });
    }

    static String resultadoArqueo(BigDecimal diferencia) {
        if (diferencia == null) {
            return null;
        }
        int signo = diferencia.signum();
        return signo == 0 ? "CUADRA" : signo < 0 ? "FALTANTE" : "SOBRANTE";
    }

    private SesionResponse respuesta(SesionCaja s, boolean calcularEnVivo, Integer anulados) {
        BigDecimal ef = s.getTotalEfectivo();
        BigDecimal ya = s.getTotalYape();
        BigDecimal ta = s.getTotalTarjeta();
        BigDecimal esperado = s.getEfectivoEsperado();
        if (calcularEnVivo && s.getId() != null) {
            ef = sesiones.totalPorMetodo(s.getId(), Venta.MetodoPago.EFECTIVO);
            ya = sesiones.totalPorMetodo(s.getId(), Venta.MetodoPago.YAPE);
            ta = sesiones.totalPorMetodo(s.getId(), Venta.MetodoPago.TARJETA);
            esperado = s.getMontoInicial().add(ef);
        }
        String motivoPausa = s.getEstado() == Estado.PAUSADA
                ? pausas.findFirstBySesionCajaIdAndFinIsNullOrderByIdDesc(s.getId()).map(CajaPausa::getMotivo).orElse(null)
                : null;
        return new SesionResponse(s.getId(), s.getCaja().getId(), s.getCaja().getNombre(), s.getCaja().getSede().getNombre(),
                s.getEstado(), s.getMontoInicial(), s.getFechaApertura(), s.getFechaCierre(), motivoPausa,
                s.getId() == null ? 0 : sesiones.contarVentas(s.getId()), ef, ya, ta, esperado, s.getEfectivoContado(),
                s.getDiferencia(), resultadoArqueo(s.getDiferencia()), anulados, null);
    }

    private static Long sedeDe(EmpleadoAutenticado e) {
        if (e.sedeId() == null) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "El empleado no tiene sede asignada");
        }
        return e.sedeId();
    }
}
