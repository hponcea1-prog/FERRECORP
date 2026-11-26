package com.ferrecorp.model;

import jakarta.persistence.*;

import java.math.BigDecimal;

/** Producto devuelto: qué línea de la venta y cuántas unidades (CU25 3). */
@Entity
@Table(name = "devolucion_detalle")
public class DevolucionDetalle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "devolucion_id", updatable = false)
    private Devolucion devolucion;

    @Column(name = "venta_detalle_id", nullable = false, updatable = false)
    private Long ventaDetalleId;

    @Column(nullable = false, updatable = false)
    private int cantidad;

    /** cantidad × precio cobrado, con IGV (PS6-1). */
    @Column(nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal monto;

    public Long getId() { return id; }
    void setDevolucion(Devolucion devolucion) { this.devolucion = devolucion; }
    public Long getVentaDetalleId() { return ventaDetalleId; }
    public void setVentaDetalleId(Long ventaDetalleId) { this.ventaDetalleId = ventaDetalleId; }
    public int getCantidad() { return cantidad; }
    public void setCantidad(int cantidad) { this.cantidad = cantidad; }
    public BigDecimal getMonto() { return monto; }
    public void setMonto(BigDecimal monto) { this.monto = monto; }
}
