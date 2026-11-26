package com.ferrecorp.controller;

import com.ferrecorp.dto.VentaDtos.ClienteRegistradoResponse;
import com.ferrecorp.dto.VentaDtos.ClienteRequest;
import com.ferrecorp.dto.VentaDtos.ClienteResponse;
import com.ferrecorp.security.EmpleadoAutenticado;
import com.ferrecorp.service.ClienteService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Clientes: el Encargado los lista (CU28) y el Vendedor los busca y registra durante el ticket (CU04, CU27, PS3-2). */
@RestController
@RequestMapping("/api/clientes")
public class ClienteController {

    private final ClienteService servicio;
    private final com.ferrecorp.service.ConsultaDocumentoService consultaDocumento;

    public ClienteController(ClienteService servicio, com.ferrecorp.service.ConsultaDocumentoService consultaDocumento) {
        this.servicio = servicio;
        this.consultaDocumento = consultaDocumento;
    }

    @GetMapping
    public List<ClienteResponse> buscar(@RequestParam(required = false) String texto) {
        return servicio.buscar(texto);
    }

    /** CU05 / CU06: identifica por DNI o RUC; primero el registro, luego RENIEC o SUNAT (PS5-2). */
    @GetMapping("/consulta")
    public com.ferrecorp.dto.VentaDtos.ConsultaDocumentoResponse consultar(
            @RequestParam com.ferrecorp.model.Cliente.TipoDocumento tipo, @RequestParam String numero,
            @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return consultaDocumento.consultar(tipo, numero, actual);
    }

    /** PS5-4: completar la dirección fiscal para poder facturar. */
    @PatchMapping("/{id}/direccion")
    public ClienteResponse direccion(@PathVariable Long id,
                                     @Valid @RequestBody com.ferrecorp.dto.VentaDtos.DireccionRequest datos) {
        return servicio.actualizarDireccion(id, datos.direccion());
    }

    /** Devuelve 200 tanto si se creó como si ya existía (CU27 4.1); {@code yaExistia} lo indica. */
    @PostMapping
    public ClienteRegistradoResponse registrar(@Valid @RequestBody ClienteRequest datos,
                                              @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.registrar(datos, actual);
    }
}
