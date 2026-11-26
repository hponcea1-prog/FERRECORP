package com.ferrecorp.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Turno de un cajero en una caja (RF19, RF29, CU21, CU22, C08, C10).
 * Las columnas calculadas {@code caja_en_uso} y {@code cajero_en_uso} no se mapean: las llena MySQL (PS4-2).
 */
@Entity
@Table(name = "sesion_caja")
public class SesionCaja {

    public enum Estado { ABIERTA, PAUSADA, CERRADA }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "caja_id", updatable = false)
    private Caja caja;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "cajero_id", updatable = false)
    private Empleado cajero;

    @Column(name = "monto_inicial", nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal montoInicial;

    @Column(name = "fecha_apertura", nullable = false, updatable = false)
    private LocalDateTime fechaApertura;

    @Column(name = "fecha_cierre")
    private LocalDateTime fechaCierre;

    @Column(name = "total_efectivo", precision = 12, scale = 2)
    private BigDecimal totalEfectivo;

    @Column(name = "total_yape", precision = 12, scale = 2)
    private BigDecimal totalYape;

    @Column(name = "total_tarjeta", precision = 12, scale = 2)
    private BigDecimal totalTarjeta;

    @Column(name = "efectivo_esperado", precision = 12, scale = 2)
    private BigDecimal efectivoEsperado;

    @Column(name = "efectivo_contado", precision = 12, scale = 2)
    private BigDecimal efectivoContado;

    /** Negativa = faltante, positiva = sobrante (PS4-9). */
    @Column(precision = 12, scale = 2)
    private BigDecimal diferencia;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Estado estado = Estado.ABIERTA;

    @PrePersist
    void alCrear() {
        if (fechaApertura == null) {
            fechaApertura = LocalDateTime.now();
        }
    }

    public Long getId() { return id; }
    public Caja getCaja() { return caja; }
    public void setCaja(Caja caja) { this.caja = caja; }
    public Empleado getCajero() { return cajero; }
    public void setCajero(Empleado cajero) { this.cajero = cajero; }
    public BigDecimal getMontoInicial() { return montoInicial; }
    public void setMontoInicial(BigDecimal montoInicial) { this.montoInicial = montoInicial; }
    public LocalDateTime getFechaApertura() { return fechaApertura; }
    public LocalDateTime getFechaCierre() { return fechaCierre; }
    public void setFechaCierre(LocalDateTime fechaCierre) { this.fechaCierre = fechaCierre; }
    public BigDecimal getTotalEfectivo() { return totalEfectivo; }
    public void setTotalEfectivo(BigDecimal totalEfectivo) { this.totalEfectivo = totalEfectivo; }
    public BigDecimal getTotalYape() { return totalYape; }
    public void setTotalYape(BigDecimal totalYape) { this.totalYape = totalYape; }
    public BigDecimal getTotalTarjeta() { return totalTarjeta; }
    public void setTotalTarjeta(BigDecimal totalTarjeta) { this.totalTarjeta = totalTarjeta; }
    public BigDecimal getEfectivoEsperado() { return efectivoEsperado; }
    public void setEfectivoEsperado(BigDecimal efectivoEsperado) { this.efectivoEsperado = efectivoEsperado; }
    public BigDecimal getEfectivoContado() { return efectivoContado; }
    public void setEfectivoContado(BigDecimal efectivoContado) { this.efectivoContado = efectivoContado; }
    public BigDecimal getDiferencia() { return diferencia; }
    public void setDiferencia(BigDecimal diferencia) { this.diferencia = diferencia; }
    public Estado getEstado() { return estado; }
    public void setEstado(Estado estado) { this.estado = estado; }
}
