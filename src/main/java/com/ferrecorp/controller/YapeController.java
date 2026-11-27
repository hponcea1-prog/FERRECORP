package com.ferrecorp.controller;

import com.ferrecorp.dto.Dtos.MensajeResponse;
import com.ferrecorp.security.EmpleadoAutenticado;
import com.ferrecorp.service.YapeService;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/** QR de Yape del negocio (RF24, C16). Verlo: Cajero y Encargado. Cambiarlo: Encargado general. */
@RestController
@RequestMapping("/api/yape/qr")
public class YapeController {

    private final YapeService servicio;

    public YapeController(YapeService servicio) {
        this.servicio = servicio;
    }

    /** 200 con la imagen, o 204 si todavía no hay QR. */
    @GetMapping
    public ResponseEntity<byte[]> ver() {
        return servicio.obtener()
                .map(q -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(q.tipoContenido()))
                        .cacheControl(CacheControl.noStore())
                        .body(q.bytes()))
                .orElse(ResponseEntity.noContent().build());
    }

    @PostMapping
    public MensajeResponse subir(@RequestParam("imagen") MultipartFile imagen,
                                 @AuthenticationPrincipal EmpleadoAutenticado actual) throws IOException {
        servicio.guardar(imagen.getBytes(), actual);
        return new MensajeResponse("QR de Yape guardado");
    }

    @DeleteMapping
    public MensajeResponse quitar(@AuthenticationPrincipal EmpleadoAutenticado actual) {
        servicio.eliminar(actual);
        return new MensajeResponse("QR de Yape quitado");
    }
}
