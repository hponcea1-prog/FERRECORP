package com.ferrecorp.controller;

import com.ferrecorp.dto.Dtos.MensajeResponse;
import com.ferrecorp.security.EmpleadoAutenticado;
import com.ferrecorp.service.NegocioException;
import com.ferrecorp.service.PadronService;
import com.ferrecorp.service.PadronService.EstadoPadron;
import com.ferrecorp.service.PadronService.ResultadoImportacion;
import com.ferrecorp.service.PadronService.Tipo;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/** Padrón local de DNI y RUC (C27), solo para el Encargado. Cargar y vaciar: solo el Encargado general. */
@RestController
@RequestMapping("/api/padron")
public class PadronController {

    private final PadronService servicio;

    public PadronController(PadronService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public EstadoPadron estado() {
        return servicio.estado();
    }

    @PostMapping("/{tipo}/importar")
    public ResultadoImportacion importar(@PathVariable Tipo tipo, @RequestParam("archivo") MultipartFile archivo,
                                         @RequestParam(defaultValue = "false") boolean rucOficial,
                                         @AuthenticationPrincipal EmpleadoAutenticado actual) throws IOException {
        if (archivo.isEmpty()) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "Seleccione un archivo con datos");
        }
        return servicio.importar(tipo, archivo.getBytes(), rucOficial, actual);
    }

    @DeleteMapping("/{tipo}")
    public MensajeResponse vaciar(@PathVariable Tipo tipo, @AuthenticationPrincipal EmpleadoAutenticado actual) {
        int n = servicio.vaciar(tipo, actual);
        return new MensajeResponse("Padrón de " + tipo + " vaciado: " + n + " registro(s) eliminados");
    }
}
