package com.ferrecorp.controller;

import com.ferrecorp.dto.CajaDtos.ConsultaVentasResponse;
import com.ferrecorp.dto.CajaDtos.VentaResponse;
import com.ferrecorp.security.EmpleadoAutenticado;
import com.ferrecorp.service.VentaConsultaService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

/** Registro de ventas, solo para el Encargado (CU15, CU16, RNF05). */
@RestController
@RequestMapping("/api/ventas")
public class VentaController {

    private final VentaConsultaService servicio;
    private final com.ferrecorp.service.AnulacionVentaService anulacion;
    private final com.ferrecorp.service.FacturacionElectronicaService facturacion;
    private final com.ferrecorp.service.DevolucionService devolucion;

    public VentaController(VentaConsultaService servicio, com.ferrecorp.service.AnulacionVentaService anulacion,
                           com.ferrecorp.service.FacturacionElectronicaService facturacion,
                           com.ferrecorp.service.DevolucionService devolucion) {
        this.servicio = servicio;
        this.anulacion = anulacion;
        this.facturacion = facturacion;
        this.devolucion = devolucion;
    }

    /** CU25: registrar una devolución (solo Encargado, RNF15). La nota de crédito se envía después (PS5-6). */
    @PostMapping("/{id}/devoluciones")
    public VentaResponse devolver(@PathVariable Long id,
                                  @jakarta.validation.Valid @RequestBody com.ferrecorp.dto.CajaDtos.DevolucionRequest datos,
                                  @AuthenticationPrincipal EmpleadoAutenticado actual) {
        Long notaId = devolucion.registrar(id, datos, actual);
        facturacion.enviarNotaCredito(notaId);
        return servicio.detalle(id, actual);
    }

    /** CU24: anular la venta (solo Encargado, RNF15). La nota de crédito se envía después de guardar (PS5-6). */
    @PostMapping("/{id}/anular")
    public VentaResponse anular(@PathVariable Long id,
                                @jakarta.validation.Valid @RequestBody com.ferrecorp.dto.CajaDtos.AnulacionTicketRequest datos,
                                @AuthenticationPrincipal EmpleadoAutenticado actual) {
        Long notaId = anulacion.anular(id, datos.motivo(), actual);
        facturacion.enviarNotaCredito(notaId);
        return servicio.detalle(id, actual);
    }

    @GetMapping
    public ConsultaVentasResponse buscar(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) Long sedeId,
            @RequestParam(required = false) Long vendedorId,
            @RequestParam(required = false) String cliente,
            @RequestParam(required = false) Long productoId,
            @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.buscar(desde, hasta, sedeId, vendedorId, cliente, productoId, actual);
    }

    @GetMapping("/{id}")
    public VentaResponse detalle(@PathVariable Long id, @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.detalle(id, actual);
    }
}
