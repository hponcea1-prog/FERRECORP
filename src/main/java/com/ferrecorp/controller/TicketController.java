package com.ferrecorp.controller;

import com.ferrecorp.dto.VentaDtos.*;
import com.ferrecorp.security.EmpleadoAutenticado;
import com.ferrecorp.service.TicketService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Ticket de pedido, solo para el Vendedor (CU02, CU03, RNF05). */
@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final TicketService servicio;

    public TicketController(TicketService servicio) {
        this.servicio = servicio;
    }

    /** CU03: buscar productos de la sede (sin costo). */
    @GetMapping("/productos")
    public List<ProductoVentaResponse> productos(@RequestParam(required = false) String texto,
                                                 @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.buscarProductos(texto, actual);
    }

    /** CU02 paso 3: calcular el ticket en armado. No guarda nada. */
    @PostMapping("/cotizar")
    public CotizacionResponse cotizar(@Valid @RequestBody TicketRequest datos,
                                      @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.cotizar(datos, actual);
    }

    /** CU02 pasos 6–8: confirmar y generar el ticket. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TicketResponse confirmar(@Valid @RequestBody TicketRequest datos,
                                    @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.confirmar(datos, actual);
    }

    /** PS3-8: mis tickets de hoy. */
    @GetMapping("/hoy")
    public List<TicketResponse> hoy(@AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.misTicketsDeHoy(actual);
    }

    /** PS3-8: reimprimir. */
    @GetMapping("/{id}")
    public TicketResponse obtener(@PathVariable Long id, @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.obtener(id, actual);
    }
}
