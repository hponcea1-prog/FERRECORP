package com.ferrecorp.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Cobro de un ticket (RF22–RF27, CU07, D4, C14, C16, C19). */
@Entity
@Table(name = "venta")
public class Venta {

    public enum MetodoPago { EFECTIVO, YAPE, TARJETA }

    public enum TipoTarjeta { DEBITO, CREDITO }

    public enum Estado { COMPLETADA, ANULADA }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "ticket_id", updatable = false)
    private TicketPedido ticket;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "sesion_caja_id", updatable = false)
    private SesionCaja sesionCaja;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "cajero_id", updatable = false)
    private Empleado cajero;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "cliente_id", updatable = false)
    private Cliente cliente;

    @Enumerated(EnumType.STRING)
    @Column(name = "metodo_pago", nullable = false, updatable = false)
    private MetodoPago metodoPago;

    @Column(name = "monto_recibido", precision = 10, scale = 2, updatable = false)
    private BigDecimal montoRecibido;

    @Column(precision = 10, scale = 2, updatable = false)
    private BigDecimal vuelto;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_tarjeta", updatable = false)
    private TipoTarjeta tipoTarjeta;

    @Column(name = "numero_operacion", length = 30, updatable = false)
    private String numeroOperacion;

    @Column(nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal subtotal;

    @Column(nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal igv;

    @Column(nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal total;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Estado estado = Estado.COMPLETADA;

    @Column(name = "fecha_venta", nullable = false, updatable = false)
    private LocalDateTime fechaVenta;

    @Column(name = "fecha_limite_devolucion", nullable = false, updatable = false)
    private LocalDateTime fechaLimiteDevolucion;

    @Column(name = "motivo_anulacion", length = 200)
    private String motivoAnulacion;

    @Column(name = "anulado_por")
    private Long anuladoPor;

    @Column(name = "fecha_anulacion")
    private LocalDateTime fechaAnulacion;

    @OneToMany(mappedBy = "venta", cascade = CascadeType.PERSIST, fetch = FetchType.EAGER)
    @OrderBy("id ASC")
    private List<VentaDetalle> detalles = new ArrayList<>();

    /** CU24: anulación por el Encargado, con usuario, fecha, hora y motivo (RNF15). La venta no se borra (RNF16). */
    public void anular(String motivo, Long encargadoId) {
        this.estado = Estado.ANULADA;
        this.motivoAnulacion = motivo;
        this.anuladoPor = encargadoId;
        this.fechaAnulacion = LocalDateTime.now();
    }

    public String getMotivoAnulacion() { return motivoAnulacion; }
    public Long getAnuladoPor() { return anuladoPor; }
    public LocalDateTime getFechaAnulacion() { return fechaAnulacion; }

    public void agregarDetalle(VentaDetalle d) {
        d.setVenta(this);
        detalles.add(d);
    }

    public Long getId() { return id; }
    public TicketPedido getTicket() { return ticket; }
    public void setTicket(TicketPedido ticket) { this.ticket = ticket; }
    public SesionCaja getSesionCaja() { return sesionCaja; }
    public void setSesionCaja(SesionCaja sesionCaja) { this.sesionCaja = sesionCaja; }
    public Empleado getCajero() { return cajero; }
    public void setCajero(Empleado cajero) { this.cajero = cajero; }
    public Cliente getCliente() { return cliente; }
    public void setCliente(Cliente cliente) { this.cliente = cliente; }
    public MetodoPago getMetodoPago() { return metodoPago; }
    public void setMetodoPago(MetodoPago metodoPago) { this.metodoPago = metodoPago; }
    public BigDecimal getMontoRecibido() { return montoRecibido; }
    public void setMontoRecibido(BigDecimal montoRecibido) { this.montoRecibido = montoRecibido; }
    public BigDecimal getVuelto() { return vuelto; }
    public void setVuelto(BigDecimal vuelto) { this.vuelto = vuelto; }
    public TipoTarjeta getTipoTarjeta() { return tipoTarjeta; }
    public void setTipoTarjeta(TipoTarjeta tipoTarjeta) { this.tipoTarjeta = tipoTarjeta; }
    public String getNumeroOperacion() { return numeroOperacion; }
    public void setNumeroOperacion(String numeroOperacion) { this.numeroOperacion = numeroOperacion; }
    public BigDecimal getSubtotal() { return subtotal; }
    public void setSubtotal(BigDecimal subtotal) { this.subtotal = subtotal; }
    public BigDecimal getIgv() { return igv; }
    public void setIgv(BigDecimal igv) { this.igv = igv; }
    public BigDecimal getTotal() { return total; }
    public void setTotal(BigDecimal total) { this.total = total; }
    public Estado getEstado() { return estado; }
    public LocalDateTime getFechaVenta() { return fechaVenta; }
    public void setFechaVenta(LocalDateTime fechaVenta) { this.fechaVenta = fechaVenta; }
    public LocalDateTime getFechaLimiteDevolucion() { return fechaLimiteDevolucion; }
    public void setFechaLimiteDevolucion(LocalDateTime f) { this.fechaLimiteDevolucion = f; }
    public List<VentaDetalle> getDetalles() { return detalles; }
}
