package com.ferrecorp.model;

import jakarta.persistence.*;

import java.math.BigDecimal;

/** Línea de la venta. Guarda el costo promedio vigente al cobrar, para la ganancia histórica (D4). */
@Entity
@Table(name = "venta_detalle")
public class VentaDetalle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "venta_id", updatable = false)
    private Venta venta;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "producto_id", updatable = false)
    private Producto producto;

    @Column(nullable = false, updatable = false)
    private int cantidad;

    @Column(name = "precio_unitario", nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal precioUnitario;

    @Column(name = "costo_unitario", nullable = false, precision = 12, scale = 4, updatable = false)
    private BigDecimal costoUnitario;

    @Column(nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal subtotal;

    @Column(name = "cantidad_devuelta", nullable = false)
    private int cantidadDevuelta;

    public Long getId() { return id; }
    void setVenta(Venta venta) { this.venta = venta; }
    public Producto getProducto() { return producto; }
    public void setProducto(Producto producto) { this.producto = producto; }
    public int getCantidad() { return cantidad; }
    public void setCantidad(int cantidad) { this.cantidad = cantidad; }
    public BigDecimal getPrecioUnitario() { return precioUnitario; }
    public void setPrecioUnitario(BigDecimal precioUnitario) { this.precioUnitario = precioUnitario; }
    public BigDecimal getCostoUnitario() { return costoUnitario; }
    public void setCostoUnitario(BigDecimal costoUnitario) { this.costoUnitario = costoUnitario; }
    public BigDecimal getSubtotal() { return subtotal; }
    public void setSubtotal(BigDecimal subtotal) { this.subtotal = subtotal; }
    public int getCantidadDevuelta() { return cantidadDevuelta; }

    /** Unidades que todavía se pueden devolver (CU25 3.1). */
    public int disponibleParaDevolver() { return cantidad - cantidadDevuelta; }

    /** Suma lo devuelto; la base de datos exige que no supere lo vendido (chk_vdet_devuelta). */
    public void registrarDevolucion(int unidades) { this.cantidadDevuelta += unidades; }
}
