package com.ferrecorp.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Ticket de pedido que genera el Vendedor y se cobra en caja (RF13, RF16–RF18, CU02, C07). */
@Entity
@Table(name = "ticket_pedido")
public class TicketPedido {

    public enum TipoComprobante { BOLETA, FACTURA }

    /** C07: boleta simple (sin documento), boleta con DNI o factura con RUC. */
    public enum Identificacion { SIN_DOCUMENTO, DNI, RUC }

    public enum Estado { PENDIENTE, PAGADO, ANULADO }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "sede_id", updatable = false)
    private Sede sede;

    /** T-AAAAMMDD-NNNN, único por sede (P7, PS3-1). */
    @Column(nullable = false, length = 15, updatable = false)
    private String numero;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "vendedor_id", updatable = false)
    private Empleado vendedor;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_comprobante", nullable = false, updatable = false)
    private TipoComprobante tipoComprobante;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Identificacion identificacion;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "cliente_id", updatable = false)
    private Cliente cliente;

    /** Valor sin IGV (PS3-5). */
    @Column(nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal subtotal;

    @Column(nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal igv;

    /** Lo que paga el cliente, IGV incluido. */
    @Column(nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal total;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Estado estado = Estado.PENDIENTE;

    @Column(name = "fecha_creacion", nullable = false, updatable = false)
    private LocalDateTime fechaCreacion;

    @Column(name = "motivo_anulacion", length = 200)
    private String motivoAnulacion;

    @Column(name = "anulado_por")
    private Long anuladoPor;

    @Column(name = "fecha_anulacion")
    private LocalDateTime fechaAnulacion;

    @OneToMany(mappedBy = "ticket", cascade = CascadeType.PERSIST, fetch = FetchType.EAGER)
    @OrderBy("id ASC")
    private List<TicketDetalle> detalles = new ArrayList<>();

    @PrePersist
    void alCrear() {
        if (fechaCreacion == null) {
            fechaCreacion = LocalDateTime.now();
        }
    }

    /** CU23: anula el ticket pendiente con motivo, usuario, fecha y hora. */
    public void anular(String motivo, Long empleadoId) {
        this.estado = Estado.ANULADO;
        this.motivoAnulacion = motivo;
        this.anuladoPor = empleadoId;
        this.fechaAnulacion = LocalDateTime.now();
    }

    public void agregarDetalle(TicketDetalle d) {
        d.setTicket(this);
        detalles.add(d);
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Sede getSede() { return sede; }
    public void setSede(Sede sede) { this.sede = sede; }
    public String getNumero() { return numero; }
    public void setNumero(String numero) { this.numero = numero; }
    public Empleado getVendedor() { return vendedor; }
    public void setVendedor(Empleado vendedor) { this.vendedor = vendedor; }
    public TipoComprobante getTipoComprobante() { return tipoComprobante; }
    public void setTipoComprobante(TipoComprobante tipoComprobante) { this.tipoComprobante = tipoComprobante; }
    public Identificacion getIdentificacion() { return identificacion; }
    public void setIdentificacion(Identificacion identificacion) { this.identificacion = identificacion; }
    public Cliente getCliente() { return cliente; }
    public void setCliente(Cliente cliente) { this.cliente = cliente; }
    public BigDecimal getSubtotal() { return subtotal; }
    public void setSubtotal(BigDecimal subtotal) { this.subtotal = subtotal; }
    public BigDecimal getIgv() { return igv; }
    public void setIgv(BigDecimal igv) { this.igv = igv; }
    public BigDecimal getTotal() { return total; }
    public void setTotal(BigDecimal total) { this.total = total; }
    public Estado getEstado() { return estado; }
    public void setEstado(Estado estado) { this.estado = estado; }
    public LocalDateTime getFechaCreacion() { return fechaCreacion; }
    public String getMotivoAnulacion() { return motivoAnulacion; }
    public Long getAnuladoPor() { return anuladoPor; }
    public LocalDateTime getFechaAnulacion() { return fechaAnulacion; }
    public List<TicketDetalle> getDetalles() { return detalles; }
}
