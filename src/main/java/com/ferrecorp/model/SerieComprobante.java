package com.ferrecorp.model;

import jakarta.persistence.*;

/** Serie y último número usado de cada tipo de comprobante en una sede (RF26, C09, PS4-1). */
@Entity
@Table(name = "serie_comprobante")
public class SerieComprobante {

    public enum Tipo { BOLETA, FACTURA, NC_BOLETA, NC_FACTURA }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "sede_id", nullable = false, updatable = false)
    private Long sedeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Tipo tipo;

    @Column(nullable = false, length = 4, updatable = false)
    private String serie;

    @Column(name = "ultimo_numero", nullable = false)
    private int ultimoNumero;

    /** Toma el siguiente número. Debe llamarse con la fila bloqueada. */
    public int siguiente() {
        return ++ultimoNumero;
    }

    public Long getId() { return id; }
    public Long getSedeId() { return sedeId; }
    public Tipo getTipo() { return tipo; }
    public String getSerie() { return serie; }
    public int getUltimoNumero() { return ultimoNumero; }
}
