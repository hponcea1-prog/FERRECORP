package com.ferrecorp.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Nota de crédito electrónica que anula o corrige un comprobante (C17, RF33; RF34 en el Sprint 6). */
@Entity
@Table(name = "nota_credito")
public class NotaCredito implements DocumentoElectronico {

    public enum Tipo { NC_BOLETA, NC_FACTURA }

    /** Nubefact: 1 = anulación de la operación, 7 = devolución por ítem. */
    public enum MotivoSunat { ANULACION_OPERACION, DEVOLUCION_ITEMS }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "comprobante_id", updatable = false)
    private Comprobante comprobante;

    @Column(name = "venta_id", nullable = false, updatable = false)
    private Long ventaId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Tipo tipo;

    @Column(nullable = false, length = 4, updatable = false)
    private String serie;

    @Column(nullable = false, updatable = false)
    private int numero;

    @Enumerated(EnumType.STRING)
    @Column(name = "motivo_sunat", nullable = false, updatable = false)
    private MotivoSunat motivoSunat;

    @Column(nullable = false, length = 200, updatable = false)
    private String motivo;

    @Column(nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal subtotal;

    @Column(nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal igv;

    @Column(nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal total;

    @Column(name = "fecha_emision", nullable = false, updatable = false)
    private LocalDateTime fechaEmision;

    @Column(name = "empleado_id", nullable = false, updatable = false)
    private Long empleadoId;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_sunat", nullable = false)
    private Comprobante.EstadoSunat estadoSunat = Comprobante.EstadoSunat.PENDIENTE_ENVIO;

    @Column(name = "sunat_descripcion", length = 500)
    private String sunatDescripcion;

    @Column(name = "enlace_pdf", length = 500)
    private String enlacePdf;

    @Column(name = "json_enviado", columnDefinition = "MEDIUMTEXT")
    private String jsonEnviado;

    @Column(name = "cdr_respuesta", columnDefinition = "MEDIUMTEXT")
    private String cdrRespuesta;

    @Column(name = "intentos_envio", nullable = false)
    private int intentosEnvio;

    @Column(name = "fecha_ultimo_envio")
    private LocalDateTime fechaUltimoEnvio;

    @PrePersist
    void alCrear() {
        if (fechaEmision == null) {
            fechaEmision = LocalDateTime.now();
        }
    }

    @Override public Long getId() { return id; }
    public Comprobante getComprobante() { return comprobante; }
    public void setComprobante(Comprobante comprobante) { this.comprobante = comprobante; }
    public Long getVentaId() { return ventaId; }
    public void setVentaId(Long ventaId) { this.ventaId = ventaId; }
    public Tipo getTipo() { return tipo; }
    public void setTipo(Tipo tipo) { this.tipo = tipo; }
    @Override public String getSerie() { return serie; }
    public void setSerie(String serie) { this.serie = serie; }
    @Override public int getNumero() { return numero; }
    public void setNumero(int numero) { this.numero = numero; }
    public MotivoSunat getMotivoSunat() { return motivoSunat; }
    public void setMotivoSunat(MotivoSunat motivoSunat) { this.motivoSunat = motivoSunat; }
    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }
    public BigDecimal getSubtotal() { return subtotal; }
    public void setSubtotal(BigDecimal subtotal) { this.subtotal = subtotal; }
    public BigDecimal getIgv() { return igv; }
    public void setIgv(BigDecimal igv) { this.igv = igv; }
    public BigDecimal getTotal() { return total; }
    public void setTotal(BigDecimal total) { this.total = total; }
    public LocalDateTime getFechaEmision() { return fechaEmision; }
    public void setFechaEmision(LocalDateTime fechaEmision) { this.fechaEmision = fechaEmision; }
    public Long getEmpleadoId() { return empleadoId; }
    public void setEmpleadoId(Long empleadoId) { this.empleadoId = empleadoId; }
    @Override public Comprobante.EstadoSunat getEstadoSunat() { return estadoSunat; }
    @Override public void setEstadoSunat(Comprobante.EstadoSunat e) { this.estadoSunat = e; }
    @Override public String getSunatDescripcion() { return sunatDescripcion; }
    @Override public void setSunatDescripcion(String d) { this.sunatDescripcion = d; }
    @Override public String getEnlacePdf() { return enlacePdf; }
    @Override public void setEnlacePdf(String e) { this.enlacePdf = e; }
    @Override public String getJsonEnviado() { return jsonEnviado; }
    @Override public void setJsonEnviado(String j) { this.jsonEnviado = j; }
    @Override public void setCdrRespuesta(String r) { this.cdrRespuesta = r; }
    @Override public int getIntentosEnvio() { return intentosEnvio; }
    @Override public void setIntentosEnvio(int i) { this.intentosEnvio = i; }
    @Override public LocalDateTime getFechaUltimoEnvio() { return fechaUltimoEnvio; }
    @Override public void setFechaUltimoEnvio(LocalDateTime f) { this.fechaUltimoEnvio = f; }
}
