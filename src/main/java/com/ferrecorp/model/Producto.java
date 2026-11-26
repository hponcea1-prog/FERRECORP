package com.ferrecorp.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Producto del catálogo, común a todas las sedes (RF04–RF08, D5, C11).
 * No guarda stock: el stock vive en {@link StockSede} y solo cambia por movimientos (C18).
 */
@Entity
@Table(name = "producto")
public class Producto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Código correlativo P0001… asignado por el sistema y no editable (D5). */
    @Column(nullable = false, length = 10, unique = true, updatable = false)
    private String codigo;

    @Column(nullable = false, length = 150)
    private String nombre;

    @Column(length = 500)
    private String descripcion;

    /** % de utilidad, ej. 30.00 (C11). */
    @Column(name = "margen_utilidad", nullable = false, precision = 5, scale = 2)
    private BigDecimal margenUtilidad;

    /** PVP con IGV. NULL hasta que el Encargado lo fije (PS2-1). */
    @Column(name = "precio_venta", precision = 10, scale = 2)
    private BigDecimal precioVenta;

    @Column(name = "precio_mayorista", precision = 10, scale = 2)
    private BigDecimal precioMayorista;

    @Column(name = "cantidad_min_mayorista")
    private Integer cantidadMinMayorista;

    @Column(name = "stock_minimo", nullable = false)
    private int stockMinimo;

    @Column(nullable = false)
    private boolean activo = true;

    @Column(name = "creado_por", nullable = false, updatable = false)
    private Long creadoPor;

    @Column(name = "fecha_creacion", nullable = false, updatable = false)
    private LocalDateTime fechaCreacion;

    @Column(name = "baja_por")
    private Long bajaPor;

    @Column(name = "fecha_baja")
    private LocalDateTime fechaBaja;

    @PrePersist
    void alCrear() {
        if (fechaCreacion == null) {
            fechaCreacion = LocalDateTime.now();
        }
    }

    /** Baja lógica (CU14). */
    public void darDeBaja(Long encargadoId) {
        this.activo = false;
        this.bajaPor = encargadoId;
        this.fechaBaja = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) { this.codigo = codigo; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getDescripcion() { return descripcion; }
    public void setDescripcion(String descripcion) { this.descripcion = descripcion; }
    public BigDecimal getMargenUtilidad() { return margenUtilidad; }
    public void setMargenUtilidad(BigDecimal margenUtilidad) { this.margenUtilidad = margenUtilidad; }
    public BigDecimal getPrecioVenta() { return precioVenta; }
    public void setPrecioVenta(BigDecimal precioVenta) { this.precioVenta = precioVenta; }
    public BigDecimal getPrecioMayorista() { return precioMayorista; }
    public void setPrecioMayorista(BigDecimal precioMayorista) { this.precioMayorista = precioMayorista; }
    public Integer getCantidadMinMayorista() { return cantidadMinMayorista; }
    public void setCantidadMinMayorista(Integer cantidadMinMayorista) { this.cantidadMinMayorista = cantidadMinMayorista; }
    public int getStockMinimo() { return stockMinimo; }
    public void setStockMinimo(int stockMinimo) { this.stockMinimo = stockMinimo; }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }
    public Long getCreadoPor() { return creadoPor; }
    public void setCreadoPor(Long creadoPor) { this.creadoPor = creadoPor; }
    public LocalDateTime getFechaCreacion() { return fechaCreacion; }
    public Long getBajaPor() { return bajaPor; }
    public LocalDateTime getFechaBaja() { return fechaBaja; }
}
