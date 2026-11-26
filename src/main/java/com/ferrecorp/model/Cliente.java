package com.ferrecorp.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** Cliente: persona con DNI o empresa con RUC (RF10, RF11, CU27, CU28). */
@Entity
@Table(name = "cliente")
public class Cliente {

    public enum TipoDocumento { DNI, RUC }

    /** De dónde salió el nombre. SIMULADO = padrón de prueba, nunca datos reales (C27). */
    public enum OrigenDatos { RENIEC, SUNAT, MANUAL, SIMULADO }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_documento", nullable = false, updatable = false)
    private TipoDocumento tipoDocumento;

    @Column(name = "numero_documento", nullable = false, length = 11, updatable = false)
    private String numeroDocumento;

    @Column(name = "nombre_razon_social", nullable = false, length = 200)
    private String nombreRazonSocial;

    /** Dirección fiscal; obligatoria para facturar (PS5-4). */
    @Column(length = 250)
    private String direccion;

    @Enumerated(EnumType.STRING)
    @Column(name = "origen_datos", nullable = false)
    private OrigenDatos origenDatos = OrigenDatos.MANUAL;

    @Column(name = "registrado_por", nullable = false, updatable = false)
    private Long registradoPor;

    @Column(name = "fecha_registro", nullable = false, updatable = false)
    private LocalDateTime fechaRegistro;

    @PrePersist
    void alCrear() {
        if (fechaRegistro == null) {
            fechaRegistro = LocalDateTime.now();
        }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public TipoDocumento getTipoDocumento() { return tipoDocumento; }
    public void setTipoDocumento(TipoDocumento tipoDocumento) { this.tipoDocumento = tipoDocumento; }
    public String getNumeroDocumento() { return numeroDocumento; }
    public void setNumeroDocumento(String numeroDocumento) { this.numeroDocumento = numeroDocumento; }
    public String getNombreRazonSocial() { return nombreRazonSocial; }
    public void setNombreRazonSocial(String nombreRazonSocial) { this.nombreRazonSocial = nombreRazonSocial; }
    public String getDireccion() { return direccion; }
    public void setDireccion(String direccion) { this.direccion = direccion; }
    public OrigenDatos getOrigenDatos() { return origenDatos; }
    public void setOrigenDatos(OrigenDatos origenDatos) { this.origenDatos = origenDatos; }
    public Long getRegistradoPor() { return registradoPor; }
    public void setRegistradoPor(Long registradoPor) { this.registradoPor = registradoPor; }
    public LocalDateTime getFechaRegistro() { return fechaRegistro; }
}
