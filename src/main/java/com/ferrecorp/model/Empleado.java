package com.ferrecorp.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * Empleado que usa el sistema (RF01, RF35–RF37).
 * La baja es lógica: se marca {@code activo = false} y se conserva su historial (CU19, RNF16).
 */
@Entity
@Table(name = "empleado")
public class Empleado {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String nombres;

    @Column(nullable = false, length = 50, unique = true)
    private String usuario;

    /** Contraseña cifrada con bcrypt (RNF03). Nunca se guarda en texto plano. */
    @Column(name = "password_hash", nullable = false, length = 60)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Rol rol;

    /** Sede del empleado. NULL solo para un Encargado que administra todas las sedes (T3). */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "sede_id")
    private Sede sede;

    @Column(nullable = false)
    private boolean activo = true;

    /** Encargado que lo registró. NULL solo para el primer Encargado (T2). */
    @Column(name = "creado_por")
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

    /** Marca al empleado como inactivo y registra quién lo dio de baja (CU19, paso 4). */
    public void darDeBaja(Long encargadoId) {
        this.activo = false;
        this.bajaPor = encargadoId;
        this.fechaBaja = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getNombres() { return nombres; }
    public void setNombres(String nombres) { this.nombres = nombres; }
    public String getUsuario() { return usuario; }
    public void setUsuario(String usuario) { this.usuario = usuario; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public Rol getRol() { return rol; }
    public void setRol(Rol rol) { this.rol = rol; }
    public Sede getSede() { return sede; }
    public void setSede(Sede sede) { this.sede = sede; }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }
    public Long getCreadoPor() { return creadoPor; }
    public void setCreadoPor(Long creadoPor) { this.creadoPor = creadoPor; }
    public LocalDateTime getFechaCreacion() { return fechaCreacion; }
    public Long getBajaPor() { return bajaPor; }
    public LocalDateTime getFechaBaja() { return fechaBaja; }
}
