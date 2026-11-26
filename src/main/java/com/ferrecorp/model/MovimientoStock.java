package com.ferrecorp.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Línea del kardex: todo cambio de stock queda registrado (C18, P4). */
@Entity
@Table(name = "movimiento_stock")
public class MovimientoStock {

    /** Tipos de movimiento. VENTA, ANULACION_VENTA y DEVOLUCION se usan desde el Sprint 4. */
    public enum Tipo { INGRESO, VENTA, ANULACION_VENTA, DEVOLUCION, AJUSTE }

    /** Motivos de un ajuste de inventario (C18). */
    public enum Motivo { CONTEO_FISICO, MERMA, ROTURA, ROBO, OTRO }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "producto_id", nullable = false, updatable = false)
    private Long productoId;

    @Column(name = "sede_id", nullable = false, updatable = false)
    private Long sedeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Tipo tipo;

    /** Positiva si entra, negativa si sale. */
    @Column(nullable = false, updatable = false)
    private int cantidad;

    @Column(name = "stock_resultante", nullable = false, updatable = false)
    private int stockResultante;

    @Column(name = "costo_unitario", nullable = false, updatable = false, precision = 12, scale = 4)
    private BigDecimal costoUnitario;

    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private Motivo motivo;

    @Column(length = 200, updatable = false)
    private String observacion;

    /** Id del ingreso, venta o devolución que originó el movimiento. */
    @Column(name = "referencia_id", updatable = false)
    private Long referenciaId;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "empleado_id", updatable = false)
    private Empleado empleado;

    @Column(nullable = false, updatable = false)
    private LocalDateTime fecha;

    @PrePersist
    void alCrear() {
        if (fecha == null) {
            fecha = LocalDateTime.now();
        }
    }

    public Long getId() { return id; }
    public Long getProductoId() { return productoId; }
    public void setProductoId(Long productoId) { this.productoId = productoId; }
    public Long getSedeId() { return sedeId; }
    public void setSedeId(Long sedeId) { this.sedeId = sedeId; }
    public Tipo getTipo() { return tipo; }
    public void setTipo(Tipo tipo) { this.tipo = tipo; }
    public int getCantidad() { return cantidad; }
    public void setCantidad(int cantidad) { this.cantidad = cantidad; }
    public int getStockResultante() { return stockResultante; }
    public void setStockResultante(int stockResultante) { this.stockResultante = stockResultante; }
    public BigDecimal getCostoUnitario() { return costoUnitario; }
    public void setCostoUnitario(BigDecimal costoUnitario) { this.costoUnitario = costoUnitario; }
    public Motivo getMotivo() { return motivo; }
    public void setMotivo(Motivo motivo) { this.motivo = motivo; }
    public String getObservacion() { return observacion; }
    public void setObservacion(String observacion) { this.observacion = observacion; }
    public Long getReferenciaId() { return referenciaId; }
    public void setReferenciaId(Long referenciaId) { this.referenciaId = referenciaId; }
    public Empleado getEmpleado() { return empleado; }
    public void setEmpleado(Empleado empleado) { this.empleado = empleado; }
    public LocalDateTime getFecha() { return fecha; }
}
