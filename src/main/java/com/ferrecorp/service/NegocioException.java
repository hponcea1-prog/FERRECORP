package com.ferrecorp.service;

import org.springframework.http.HttpStatus;

/**
 * Error de una regla de negocio. El mensaje se muestra tal cual al usuario,
 * por eso usa los textos de los casos de uso (ej. «El usuario ya existe»).
 * El {@code codigo} opcional permite a la pantalla reaccionar a un caso concreto.
 */
public class NegocioException extends RuntimeException {

    private final HttpStatus estado;
    private final String codigo;

    public NegocioException(HttpStatus estado, String mensaje) {
        this(estado, mensaje, null);
    }

    public NegocioException(HttpStatus estado, String mensaje, String codigo) {
        super(mensaje);
        this.estado = estado;
        this.codigo = codigo;
    }

    public HttpStatus getEstado() {
        return estado;
    }

    public String getCodigo() {
        return codigo;
    }
}
