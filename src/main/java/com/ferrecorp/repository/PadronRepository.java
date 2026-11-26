package com.ferrecorp.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Padrón local de DNI y RUC (C27). Usa JDBC directo porque la carga es masiva (miles de filas
 * por lote) y no hace falta mapear entidades.
 */
@Repository
public class PadronRepository {

    public record FilaDni(String dni, String nombres) {
    }

    public record FilaRuc(String ruc, String razonSocial, String estado, String condicion, String direccion, String origen) {
    }

    private final JdbcTemplate jdbc;

    public PadronRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<FilaDni> buscarDni(String dni) {
        return jdbc.query("SELECT dni, nombres FROM padron_dni WHERE dni = ?",
                (rs, i) -> new FilaDni(rs.getString(1), rs.getString(2)), dni).stream().findFirst();
    }

    public Optional<FilaRuc> buscarRuc(String ruc) {
        return jdbc.query("SELECT ruc, razon_social, estado, condicion, direccion, origen FROM padron_ruc WHERE ruc = ?",
                (rs, i) -> new FilaRuc(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getString(5), rs.getString(6)), ruc).stream().findFirst();
    }

    /** Inserta o actualiza (si el documento ya estaba) un lote de DNI. */
    public void guardarDni(List<FilaDni> filas) {
        jdbc.batchUpdate("""
                INSERT INTO padron_dni (dni, nombres, origen) VALUES (?, ?, 'SIMULADO')
                ON DUPLICATE KEY UPDATE nombres = VALUES(nombres), fecha_carga = CURRENT_TIMESTAMP
                """, filas, 1000, (ps, f) -> {
            ps.setString(1, f.dni());
            ps.setString(2, f.nombres());
        });
    }

    /** Inserta o actualiza un lote de RUC. */
    public void guardarRuc(List<FilaRuc> filas) {
        jdbc.batchUpdate("""
                INSERT INTO padron_ruc (ruc, razon_social, estado, condicion, direccion, origen) VALUES (?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE razon_social = VALUES(razon_social), estado = VALUES(estado),
                    condicion = VALUES(condicion), direccion = VALUES(direccion), origen = VALUES(origen),
                    fecha_carga = CURRENT_TIMESTAMP
                """, filas, 1000, (ps, f) -> {
            ps.setString(1, f.ruc());
            ps.setString(2, f.razonSocial());
            ps.setString(3, f.estado());
            ps.setString(4, f.condicion());
            ps.setString(5, f.direccion());
            ps.setString(6, f.origen());
        });
    }

    public long contarDni() {
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM padron_dni", Long.class);
        return n == null ? 0 : n;
    }

    public long contarRuc() {
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM padron_ruc", Long.class);
        return n == null ? 0 : n;
    }

    /** Vacía el padrón (los datos de prueba se usan por un periodo corto). No toca los clientes ya registrados. */
    public int vaciarDni() {
        return jdbc.update("DELETE FROM padron_dni");
    }

    public int vaciarRuc() {
        return jdbc.update("DELETE FROM padron_ruc");
    }
}
