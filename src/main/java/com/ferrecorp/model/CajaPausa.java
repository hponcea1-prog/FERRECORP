package com.ferrecorp.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** Pausa de una sesión de caja, sin arqueo (C10). */
@Entity
@Table(name = "caja_pausa")
public class CajaPausa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "sesion_caja_id", nullable = false, updatable = false)
    private Long sesionCajaId;

    @Column(nullable = false, updatable = false)
    private LocalDateTime inicio;

    private LocalDateTime fin;

    @Column(nullable = false, length = 200, updatable = false)
    private String motivo;

    @PrePersist
    void alCrear() {
        if (inicio == null) {
            inicio = LocalDateTime.now();
        }
    }

    public Long getId() { return id; }
    public Long getSesionCajaId() { return sesionCajaId; }
    public void setSesionCajaId(Long sesionCajaId) { this.sesionCajaId = sesionCajaId; }
    public LocalDateTime getInicio() { return inicio; }
    public LocalDateTime getFin() { return fin; }
    public void setFin(LocalDateTime fin) { this.fin = fin; }
    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }
}
