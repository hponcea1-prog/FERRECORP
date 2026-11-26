package com.ferrecorp.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Boleta o factura electrónica de una venta (RF25, RF26, RF28, CU10, C14). */
@Entity
@Table(name = "comprobante")
public class Comprobante implements DocumentoElectronico {

    public enum Tipo { BOLETA, FACTURA }

    public enum Estado { EMITIDO, ANULADO }

    /** Hasta el Sprint 5 todo nace PENDIENTE_ENVIO (PS4-7). */
    public enum EstadoSunat { PENDIENTE_ENVIO, ACEPTADO, RECHAZADO }

    public static final String CLIENTES_VARIOS = "CLIENTES VARIOS";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "venta_id", nullable = false, updatable = false)
    private Long ventaId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Tipo tipo;

    @Column(nullable = false, length = 4, updatable = false)
    private String serie;

    @Column(nullable = false, updatable = false)
    private int numero;

    @Column(name = "fecha_emision", nullable = false, updatable = false)
    private LocalDateTime fechaEmision;

    @Enumerated(EnumType.STRING)
    @Column(name = "cliente_tipo_doc", updatable = false)
    private Cliente.TipoDocumento clienteTipoDoc;

    @Column(name = "cliente_num_doc", length = 11, updatable = false)
    private String clienteNumDoc;

    @Column(name = "cliente_nombre", nullable = false, length = 200, updatable = false)
    private String clienteNombre;

    @Column(nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal subtotal;

    @Column(nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal igv;

    @Column(nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal total;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Estado estado = Estado.EMITIDO;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_sunat", nullable = false)
    private EstadoSunat estadoSunat = EstadoSunat.PENDIENTE_ENVIO;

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

    @Column(name = "motivo_anulacion", length = 200)
    private String motivoAnulacion;

    @Column(name = "anulado_por")
    private Long anuladoPor;

    @Column(name = "fecha_anulacion")
    private LocalDateTime fechaAnulacion;

    /** CU24 5: el comprobante queda anulado con usuario, fecha, hora y motivo (RNF15, RNF16). */
    public void anular(String motivo, Long empleadoId) {
        this.estado = Estado.ANULADO;
        this.motivoAnulacion = motivo;
        this.anuladoPor = empleadoId;
        this.fechaAnulacion = LocalDateTime.now();
    }

    @Override public void setEstadoSunat(EstadoSunat estadoSunat) { this.estadoSunat = estadoSunat; }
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
    public String getMotivoAnulacion() { return motivoAnulacion; }
    public LocalDateTime getFechaAnulacion() { return fechaAnulacion; }

    public Long getId() { return id; }
    public Long getVentaId() { return ventaId; }
    public void setVentaId(Long ventaId) { this.ventaId = ventaId; }
    public Tipo getTipo() { return tipo; }
    public void setTipo(Tipo tipo) { this.tipo = tipo; }
    public String getSerie() { return serie; }
    public void setSerie(String serie) { this.serie = serie; }
    public int getNumero() { return numero; }
    public void setNumero(int numero) { this.numero = numero; }
    public LocalDateTime getFechaEmision() { return fechaEmision; }
    public void setFechaEmision(LocalDateTime fechaEmision) { this.fechaEmision = fechaEmision; }
    public Cliente.TipoDocumento getClienteTipoDoc() { return clienteTipoDoc; }
    public void setClienteTipoDoc(Cliente.TipoDocumento clienteTipoDoc) { this.clienteTipoDoc = clienteTipoDoc; }
    public String getClienteNumDoc() { return clienteNumDoc; }
    public void setClienteNumDoc(String clienteNumDoc) { this.clienteNumDoc = clienteNumDoc; }
    public String getClienteNombre() { return clienteNombre; }
    public void setClienteNombre(String clienteNombre) { this.clienteNombre = clienteNombre; }
    public BigDecimal getSubtotal() { return subtotal; }
    public void setSubtotal(BigDecimal subtotal) { this.subtotal = subtotal; }
    public BigDecimal getIgv() { return igv; }
    public void setIgv(BigDecimal igv) { this.igv = igv; }
    public BigDecimal getTotal() { return total; }
    public void setTotal(BigDecimal total) { this.total = total; }
    public Estado getEstado() { return estado; }
    public EstadoSunat getEstadoSunat() { return estadoSunat; }
}
