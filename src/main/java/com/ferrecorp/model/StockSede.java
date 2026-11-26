package com.ferrecorp.model;

import jakarta.persistence.*;

import java.math.BigDecimal;

/** Stock y costo promedio ponderado de un producto en una sede (C09, D4, RNF06). */
@Entity
@Table(name = "stock_sede")
public class StockSede {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "producto_id", nullable = false, updatable = false)
    private Long productoId;

    @Column(name = "sede_id", nullable = false, updatable = false)
    private Long sedeId;

    @Column(nullable = false)
    private int stock;

    @Column(name = "costo_promedio", nullable = false, precision = 12, scale = 4)
    private BigDecimal costoPromedio = BigDecimal.ZERO;

    public Long getId() { return id; }
    public Long getProductoId() { return productoId; }
    public void setProductoId(Long productoId) { this.productoId = productoId; }
    public Long getSedeId() { return sedeId; }
    public void setSedeId(Long sedeId) { this.sedeId = sedeId; }
    public int getStock() { return stock; }
    public void setStock(int stock) { this.stock = stock; }
    public BigDecimal getCostoPromedio() { return costoPromedio; }
    public void setCostoPromedio(BigDecimal costoPromedio) { this.costoPromedio = costoPromedio; }
}
