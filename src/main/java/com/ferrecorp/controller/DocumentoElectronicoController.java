package com.ferrecorp.controller;

import com.ferrecorp.model.Comprobante;
import com.ferrecorp.security.EmpleadoAutenticado;
import com.ferrecorp.service.DocumentoElectronicoService;
import com.ferrecorp.service.DocumentoElectronicoService.DocumentoResponse;
import com.ferrecorp.service.FacturacionElectronicaService;
import com.ferrecorp.service.NegocioException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** HU5.7 / PS5-9: comprobantes y notas de crédito con su estado SUNAT, solo para el Encargado. */
@RestController
@RequestMapping("/api/comprobantes")
public class DocumentoElectronicoController {

    private final DocumentoElectronicoService servicio;
    private final FacturacionElectronicaService facturacion;

    public DocumentoElectronicoController(DocumentoElectronicoService servicio, FacturacionElectronicaService facturacion) {
        this.servicio = servicio;
        this.facturacion = facturacion;
    }

    @GetMapping
    public List<DocumentoResponse> listar(@RequestParam(required = false) Comprobante.EstadoSunat estado,
                                          @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.listar(estado, actual);
    }

    /** ¿Hay facturador configurado? La pantalla lo muestra para explicar los pendientes. */
    @GetMapping("/facturador")
    public Map<String, Boolean> facturador() {
        return Map.of("configurado", facturacion.configurado());
    }

    /** Reenvío manual. {@code tipo}: COMPROBANTE o NOTA_CREDITO. */
    @PostMapping("/{tipo}/{id}/reenviar")
    public List<DocumentoResponse> reenviar(@PathVariable String tipo, @PathVariable Long id,
                                            @AuthenticationPrincipal EmpleadoAutenticado actual) {
        if (!List.of("COMPROBANTE", "NOTA_CREDITO").contains(tipo)) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "Tipo de documento no válido");
        }
        facturacion.reenviar(tipo, id);
        return servicio.listar(null, actual);
    }
}
