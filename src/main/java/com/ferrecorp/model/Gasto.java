package com.ferrecorp.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Gasto operativo del módulo de Finanzas (D4, C15). No se borra: se anula con motivo (PS6-7). */
@Entity
@Table(name = "gasto")
public class Gasto {

    public enum Categoria { SUELDOS, SERVICIOS_BASICOS, ALQUILER, OTROS }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "sede_id", updatable = false)
    private Sede sede;

    @Column(nullable = false, updatable = false)
    private LocalDate fecha;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Categoria categoria;

    /** Tal como se pagó, sin separar IGV (PS6-7). */
    @Column(nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal monto;

    @Column(nullable = false, length = 200, updatable = false)
    private String descripcion;

    @Column(name = "empleado_id", nullable = false, updatable = false)
    private Long empleadoId;

    /** Solo en sueldos. */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "empleado_pagado_id", updatable = false)
    private Empleado empleadoPagado;

    @Column(name = "fecha_registro", nullable = false, updatable = false)
    private LocalDateTime fechaRegistro;

    @Column(nullable = false)
    private boolean anulado;

    @Column(name = "motivo_anulacion", length = 200)
    private String motivoAnulacion;

    @Column(name = "anulado_por")
    private Long anuladoPor;

    @Column(name = "fecha_anulacion")
    private LocalDateTime fechaAnulacion;

    @PrePersist
    void alCrear() {
        if (fechaRegistro == null) {
            fechaRegistro = LocalDateTime.now();
        }
    }

    public void anular(String motivo, Long empleadoId) {
        this.anulado = true;
        this.motivoAnulacion = motivo;
        this.anuladoPor = empleadoId;
        this.fechaAnulacion = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Sede getSede() { return sede; }
    public void setSede(Sede sede) { this.sede = sede; }
    public LocalDate getFecha() { return fecha; }
    public void setFecha(LocalDate fecha) { this.fecha = fecha; }
    public Categoria getCategoria() { return categoria; }
    public void setCategoria(Categoria categoria) { this.categoria = categoria; }
    public BigDecimal getMonto() { return monto; }
    public void setMonto(BigDecimal monto) { this.monto = monto; }
    public String getDescripcion() { return descripcion; }
    public void setDescripcion(String descripcion) { this.descripcion = descripcion; }
    public Long getEmpleadoId() { return empleadoId; }
    public void setEmpleadoId(Long empleadoId) { this.empleadoId = empleadoId; }
    public Empleado getEmpleadoPagado() { return empleadoPagado; }
    public void setEmpleadoPagado(Empleado empleadoPagado) { this.empleadoPagado = empleadoPagado; }
    public LocalDateTime getFechaRegistro() { return fechaRegistro; }
    public boolean isAnulado() { return anulado; }
    public String getMotivoAnulacion() { return motivoAnulacion; }
}
