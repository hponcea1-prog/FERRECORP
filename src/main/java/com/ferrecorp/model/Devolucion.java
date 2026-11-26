package com.ferrecorp.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Devolución de uno o varios productos de una venta, dentro de las 48 h (RF34, RF38, CU25, D3). */
@Entity
@Table(name = "devolucion")
public class Devolucion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "venta_id", nullable = false, updatable = false)
    private Long ventaId;

    @Column(nullable = false, length = 200, updatable = false)
    private String motivo;

    /** Con IGV: lo que se devuelve al cliente (PS6-1). */
    @Column(name = "monto_devuelto", nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal montoDevuelto;

    /** Sin IGV, para la ganancia (PS6-8). */
    @Column(nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal subtotal;

    @Column(nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal igv;

    @Column(name = "empleado_id", nullable = false, updatable = false)
    private Long empleadoId;

    @Column(nullable = false, updatable = false)
    private LocalDateTime fecha;

    @Column(name = "nota_credito_id")
    private Long notaCreditoId;

    @OneToMany(mappedBy = "devolucion", cascade = CascadeType.PERSIST, fetch = FetchType.EAGER)
    private List<DevolucionDetalle> detalles = new ArrayList<>();

    @PrePersist
    void alCrear() {
        if (fecha == null) {
            fecha = LocalDateTime.now();
        }
    }

    public void agregarDetalle(DevolucionDetalle d) {
        d.setDevolucion(this);
        detalles.add(d);
    }

    public Long getId() { return id; }
    public Long getVentaId() { return ventaId; }
    public void setVentaId(Long ventaId) { this.ventaId = ventaId; }
    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }
    public BigDecimal getMontoDevuelto() { return montoDevuelto; }
    public void setMontoDevuelto(BigDecimal montoDevuelto) { this.montoDevuelto = montoDevuelto; }
    public BigDecimal getSubtotal() { return subtotal; }
    public void setSubtotal(BigDecimal subtotal) { this.subtotal = subtotal; }
    public BigDecimal getIgv() { return igv; }
    public void setIgv(BigDecimal igv) { this.igv = igv; }
    public Long getEmpleadoId() { return empleadoId; }
    public void setEmpleadoId(Long empleadoId) { this.empleadoId = empleadoId; }
    public LocalDateTime getFecha() { return fecha; }
    public Long getNotaCreditoId() { return notaCreditoId; }
    public void setNotaCreditoId(Long notaCreditoId) { this.notaCreditoId = notaCreditoId; }
    public List<DevolucionDetalle> getDetalles() { return detalles; }
}
