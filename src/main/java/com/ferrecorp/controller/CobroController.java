package com.ferrecorp.controller;

import com.ferrecorp.dto.CajaDtos.*;
import com.ferrecorp.dto.VentaDtos.TicketResponse;
import com.ferrecorp.security.EmpleadoAutenticado;
import com.ferrecorp.service.CobroService;
import com.ferrecorp.service.ComprobanteService;
import com.ferrecorp.service.FacturacionElectronicaService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Atención y cobro de tickets, solo para el Cajero (CU07, CU20, CU23, RNF05). */
@RestController
@RequestMapping("/api/cobro")
public class CobroController {

    private final CobroService servicio;
    private final FacturacionElectronicaService facturacion;
    private final ComprobanteService comprobantes;

    public CobroController(CobroService servicio, FacturacionElectronicaService facturacion, ComprobanteService comprobantes) {
        this.servicio = servicio;
        this.facturacion = facturacion;
        this.comprobantes = comprobantes;
    }

    /** CU20: buscar el ticket por número (o solo el correlativo de hoy). */
    @GetMapping("/tickets")
    public TicketCajaResponse buscar(@RequestParam String numero, @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.buscarTicket(numero, actual);
    }

    /** C32: tickets por cobrar de la sede del Cajero. */
    @GetMapping("/tickets/pendientes")
    public java.util.List<TicketPorCobrarResponse> pendientes(@AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.ticketsPorCobrar(actual);
    }

    /** CU23. */
    @PostMapping("/tickets/{id}/anular")
    public TicketResponse anular(@PathVariable Long id, @Valid @RequestBody AnulacionTicketRequest datos,
                                 @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.anularTicket(id, datos.motivo(), actual);
    }

    /**
     * CU07 + CU10. Primero se guarda el cobro (su propia transacción); después se envía el comprobante
     * con límite de 5 s (PS5-6). Si SUNAT no responde, el cobro ya está hecho y queda «Pendiente de envío».
     */
    @PostMapping("/tickets/{id}/cobrar")
    public VentaResponse cobrar(@PathVariable Long id, @Valid @RequestBody CobroRequest datos,
                                @AuthenticationPrincipal EmpleadoAutenticado actual) {
        VentaResponse cobrada = servicio.cobrar(id, datos, actual);
        facturacion.enviarComprobanteDeVenta(cobrada.id());
        return comprobantes.respuestaDe(cobrada.id());
    }
}
