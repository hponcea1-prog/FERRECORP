package com.ferrecorp.model;

import jakarta.persistence.*;

import java.math.BigDecimal;

/** Línea del ticket. El precio es el normal o el mayorista según la cantidad (C11, PS3-4). */
@Entity
@Table(name = "ticket_detalle")
public class TicketDetalle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_id", updatable = false)
    private TicketPedido ticket;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "producto_id", updatable = false)
    private Producto producto;

    @Column(nullable = false, updatable = false)
    private int cantidad;

    /** Con IGV. */
    @Column(name = "precio_unitario", nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal precioUnitario;

    @Column(name = "es_mayorista", nullable = false, updatable = false)
    private boolean esMayorista;

    /** cantidad × precio_unitario, con IGV. */
    @Column(nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal subtotal;

    public Long getId() { return id; }
    public TicketPedido getTicket() { return ticket; }
    void setTicket(TicketPedido ticket) { this.ticket = ticket; }
    public Producto getProducto() { return producto; }
    public void setProducto(Producto producto) { this.producto = producto; }
    public int getCantidad() { return cantidad; }
    public void setCantidad(int cantidad) { this.cantidad = cantidad; }
    public BigDecimal getPrecioUnitario() { return precioUnitario; }
    public void setPrecioUnitario(BigDecimal precioUnitario) { this.precioUnitario = precioUnitario; }
    public boolean isEsMayorista() { return esMayorista; }
    public void setEsMayorista(boolean esMayorista) { this.esMayorista = esMayorista; }
    public BigDecimal getSubtotal() { return subtotal; }
    public void setSubtotal(BigDecimal subtotal) { this.subtotal = subtotal; }
}
