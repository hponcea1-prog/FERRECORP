package com.ferrecorp.model;

import jakarta.persistence.*;

/** Parámetro del negocio en formato clave/valor (IGV, montos límite, plazos). */
@Entity
@Table(name = "configuracion")
public class Configuracion {

    @Id
    @Column(length = 50)
    private String clave;

    @Column(nullable = false)
    private String valor;

    @Column(nullable = false, length = 200)
    private String descripcion;

    /** Quién lo cambió por última vez. La fecha la pone MySQL (ON UPDATE CURRENT_TIMESTAMP). */
    @Column(name = "actualizado_por")
    private Long actualizadoPor;

    public String getClave() { return clave; }
    public String getValor() { return valor; }
    public String getDescripcion() { return descripcion; }

    public void actualizar(String valor, Long empleadoId) {
        this.valor = valor;
        this.actualizadoPor = empleadoId;
    }
}
