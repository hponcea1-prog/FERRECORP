package com.ferrecorp.controller;

import com.ferrecorp.dto.Dtos.MensajeResponse;
import com.ferrecorp.service.NegocioException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Convierte los errores en respuestas {"mensaje": "..."} que la pantalla muestra como alerta. */
@RestControllerAdvice
public class ManejadorErrores {

    private static final Logger log = LoggerFactory.getLogger(ManejadorErrores.class);

    @ExceptionHandler(NegocioException.class)
    public ResponseEntity<MensajeResponse> negocio(NegocioException e) {
        return ResponseEntity.status(e.getEstado()).body(new MensajeResponse(e.getMessage(), e.getCodigo()));
    }

    /** CU17 flujo 3.1: datos incompletos o inválidos. Primero se avisa de los campos vacíos. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<MensajeResponse> validacion(MethodArgumentNotValidException e) {
        var errores = e.getBindingResult().getFieldErrors();
        String mensaje = errores.stream()
                .filter(err -> "NotBlank".equals(err.getCode()) || "NotNull".equals(err.getCode()))
                .findFirst()
                .or(() -> errores.stream().findFirst())
                .map(err -> err.getDefaultMessage())
                .orElse("Complete los datos solicitados");
        return ResponseEntity.badRequest().body(new MensajeResponse(mensaje));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<MensajeResponse> ilegible(HttpMessageNotReadableException e) {
        return ResponseEntity.badRequest().body(new MensajeResponse("Los datos enviados no son válidos"));
    }

    /** Respaldo de los UNIQUE de la base si dos registros llegan a la vez. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<MensajeResponse> integridad(DataIntegrityViolationException e) {
        log.warn("Violación de integridad: {}", e.getMostSpecificCause().getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new MensajeResponse("El registro ya existe o los datos no son válidos"));
    }
}
