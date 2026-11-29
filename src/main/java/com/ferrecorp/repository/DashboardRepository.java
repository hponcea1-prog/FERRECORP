package com.ferrecorp.repository;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Consultas agrupadas del dashboard (Sprint 7, HU7.10): todo se suma en MySQL, no venta por venta en Java.
 * Solo lectura. Usa JDBC directo porque son agregados, no entidades.
 *
 * <p>Criterios comunes (PS7-3, PS7-7, iguales a Finanzas PS6-8):
 * solo ventas COMPLETADAS; la sede y el vendedor salen del ticket; las devoluciones restan en el periodo de su venta;
 * el costo es (cantidad − devuelta) × costo guardado al cobrar (D4).
 */
@Repository
public class DashboardRepository {

    /** Totales de las ventas completadas del periodo. {@code costo} sin redondear. */
    public record FilaCifras(int ventas, BigDecimal subtotal, BigDecimal total, BigDecimal devueltoSinIgv,
                             BigDecimal devueltoConIgv, BigDecimal costo) {
    }

    public record FilaAnuladas(int cantidad, BigDecimal total) {
    }

    public record FilaGrupo(String clave, String nombre, int ventas, BigDecimal totalConIgv, BigDecimal ingresos,
                            BigDecimal costo) {
    }

    public record FilaTendencia(LocalDate inicio, int ventas, BigDecimal ingresos, BigDecimal costo) {
    }

    public record FilaHora(int dia, int hora, int ventas, BigDecimal totalConIgv) {
    }

    /** {@code totalConIgv}: lo cobrado por el producto menos lo devuelto. */
    public record FilaProducto(Long id, String codigo, String nombre, boolean activo, int unidades,
                               BigDecimal totalConIgv, BigDecimal costo) {
    }

    public record FilaSinVentas(Long id, String codigo, String nombre, int stock, BigDecimal capital,
                                LocalDateTime ultimaVenta) {
    }

    /** Precios con IGV tal como están en el producto; costo promedio de la sede. */
    public record FilaPrecio(String codigo, String nombre, String sede, BigDecimal precioVenta,
                             BigDecimal precioMayorista, BigDecimal costo) {
    }

    public record FilaFaltantes(int cajas, BigDecimal monto) {
    }

    /** Cómo se agrupan los ingresos (HU7.2). Lista cerrada: el SQL nunca se arma con texto del usuario. */
    public enum Agrupar {
        SEDE("CAST(b.sede_id AS CHAR)", "s.nombre", "JOIN sede s ON s.id = b.sede_id"),
        VENDEDOR("CAST(b.vendedor_id AS CHAR)", "e.nombres", "JOIN empleado e ON e.id = b.vendedor_id"),
        CAJERO("CAST(b.cajero_id AS CHAR)", "e.nombres", "JOIN empleado e ON e.id = b.cajero_id"),
        CAJA("CAST(c.id AS CHAR)", "CONCAT(c.nombre, ' · ', s.nombre)",
                "JOIN sesion_caja sc ON sc.id = b.sesion_caja_id JOIN caja c ON c.id = sc.caja_id JOIN sede s ON s.id = c.sede_id"),
        METODO("b.metodo_pago", "b.metodo_pago", ""),
        COMPROBANTE("b.tipo_comprobante", "b.tipo_comprobante", "");

        final String clave;
        final String nombre;
        final String joins;

        Agrupar(String clave, String nombre, String joins) {
            this.clave = clave;
            this.nombre = nombre;
            this.joins = joins;
        }
    }

    /** Agrupación de la tendencia (PS7-6). La semana empieza el lunes. */
    public enum Tramo {
        DIA("DATE(b.fecha_venta)"),
        SEMANA("DATE_SUB(DATE(b.fecha_venta), INTERVAL WEEKDAY(b.fecha_venta) DAY)"),
        MES("CAST(DATE_FORMAT(b.fecha_venta, '%Y-%m-01') AS DATE)");

        final String expresion;

        Tramo(String expresion) {
            this.expresion = expresion;
        }
    }

    /** Ventas completadas del periodo y la sede (f) y, por venta, lo devuelto (dv) y el costo neto (vc). */
    private static final String VENTAS = """
            WITH f AS (
                SELECT v.id, v.fecha_venta, v.metodo_pago, v.cajero_id, v.sesion_caja_id, v.subtotal, v.total,
                       v.fecha_limite_devolucion, t.sede_id, t.vendedor_id, t.tipo_comprobante
                FROM venta v JOIN ticket_pedido t ON t.id = v.ticket_id
                WHERE v.estado = 'COMPLETADA' AND v.fecha_venta >= :desde AND v.fecha_venta < :hasta
                  AND (:sede IS NULL OR t.sede_id = :sede)
            )""";

    private static final String BASE = VENTAS + """
            ,
            dv AS (
                SELECT d.venta_id, SUM(d.subtotal) sin_igv, SUM(d.monto_devuelto) con_igv
                FROM devolucion d JOIN f ON f.id = d.venta_id GROUP BY d.venta_id
            ),
            vc AS (
                SELECT vd.venta_id, SUM((vd.cantidad - vd.cantidad_devuelta) * vd.costo_unitario) costo
                FROM venta_detalle vd JOIN f ON f.id = vd.venta_id GROUP BY vd.venta_id
            ),
            b AS (
                SELECT f.*, COALESCE(dv.sin_igv, 0) dev_sin_igv, COALESCE(dv.con_igv, 0) dev_con_igv,
                       COALESCE(vc.costo, 0) costo
                FROM f LEFT JOIN dv ON dv.venta_id = f.id LEFT JOIN vc ON vc.venta_id = f.id
            )
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public DashboardRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static MapSqlParameterSource periodo(LocalDateTime desde, LocalDateTime hasta, Long sede) {
        return new MapSqlParameterSource()
                .addValue("desde", Timestamp.valueOf(desde), Types.TIMESTAMP)
                .addValue("hasta", Timestamp.valueOf(hasta), Types.TIMESTAMP)
                .addValue("sede", sede, Types.BIGINT);
    }

    private static BigDecimal dec(ResultSet rs, int i) throws SQLException {
        BigDecimal v = rs.getBigDecimal(i);
        return v == null ? BigDecimal.ZERO : v;
    }

    // ---------- HU7.1 ----------

    public FilaCifras cifras(LocalDateTime desde, LocalDateTime hasta, Long sede) {
        return jdbc.queryForObject(BASE + """
                SELECT COUNT(*), SUM(b.subtotal), SUM(b.total), SUM(b.dev_sin_igv), SUM(b.dev_con_igv), SUM(b.costo) FROM b
                """, periodo(desde, hasta, sede), (rs, i) -> new FilaCifras(rs.getInt(1), dec(rs, 2), dec(rs, 3),
                dec(rs, 4), dec(rs, 5), dec(rs, 6)));
    }

    /** Ventas anuladas cuya venta cae en el periodo (se cuentan por la fecha de la venta). */
    public FilaAnuladas anuladas(LocalDateTime desde, LocalDateTime hasta, Long sede) {
        return jdbc.queryForObject("""
                SELECT COUNT(*), COALESCE(SUM(v.total), 0)
                FROM venta v JOIN ticket_pedido t ON t.id = v.ticket_id
                WHERE v.estado = 'ANULADA' AND v.fecha_venta >= :desde AND v.fecha_venta < :hasta
                  AND (:sede IS NULL OR t.sede_id = :sede)
                """, periodo(desde, hasta, sede), (rs, i) -> new FilaAnuladas(rs.getInt(1), dec(rs, 2)));
    }

    /** Gastos no anulados con fecha entre {@code desde} y {@code hasta}, ambos incluidos (como Finanzas). */
    public BigDecimal gastos(LocalDate desde, LocalDate hasta, Long sede) {
        return jdbc.queryForObject("""
                SELECT COALESCE(SUM(g.monto), 0) FROM gasto g
                WHERE g.anulado = FALSE AND g.fecha >= :d AND g.fecha <= :h AND (:sede IS NULL OR g.sede_id = :sede)
                """, new MapSqlParameterSource().addValue("d", desde).addValue("h", hasta)
                .addValue("sede", sede, Types.BIGINT), BigDecimal.class);
    }

    /** Ventas del periodo que todavía admiten devoluciones (mismo aviso que Finanzas). */
    public int ventasEnPlazo(LocalDateTime desde, LocalDateTime hasta, Long sede, LocalDateTime ahora) {
        return jdbc.queryForObject(VENTAS + """
                SELECT COUNT(*) FROM f
                WHERE f.fecha_limite_devolucion >= :ahora
                  AND EXISTS (SELECT 1 FROM venta_detalle vd WHERE vd.venta_id = f.id AND vd.cantidad > vd.cantidad_devuelta)
                """, periodo(desde, hasta, sede).addValue("ahora", Timestamp.valueOf(ahora), Types.TIMESTAMP), Integer.class);
    }

    // ---------- HU7.2 ----------

    public List<FilaGrupo> grupos(Agrupar por, LocalDateTime desde, LocalDateTime hasta, Long sede) {
        String sql = BASE + "SELECT " + por.clave + " clave, " + por.nombre + " nombre, COUNT(*), "
                + "SUM(b.total - b.dev_con_igv), SUM(b.subtotal - b.dev_sin_igv), SUM(b.costo) "
                + "FROM b " + por.joins + " GROUP BY clave, nombre";
        return jdbc.query(sql, periodo(desde, hasta, sede), (rs, i) -> new FilaGrupo(rs.getString(1), rs.getString(2),
                rs.getInt(3), dec(rs, 4), dec(rs, 5), dec(rs, 6)));
    }

    // ---------- HU7.3 y HU7.4 ----------

    public List<FilaTendencia> tendencia(Tramo tramo, LocalDateTime desde, LocalDateTime hasta, Long sede) {
        String sql = BASE + "SELECT " + tramo.expresion + " inicio, COUNT(*), SUM(b.subtotal - b.dev_sin_igv), SUM(b.costo) "
                + "FROM b GROUP BY inicio ORDER BY inicio";
        return jdbc.query(sql, periodo(desde, hasta, sede), (rs, i) -> new FilaTendencia(
                rs.getDate(1).toLocalDate(), rs.getInt(2), dec(rs, 3), dec(rs, 4)));
    }

    public List<FilaHora> horas(LocalDateTime desde, LocalDateTime hasta, Long sede) {
        return jdbc.query(BASE + """
                SELECT WEEKDAY(b.fecha_venta) dia, HOUR(b.fecha_venta) hora, COUNT(*), SUM(b.total - b.dev_con_igv)
                FROM b GROUP BY dia, hora
                """, periodo(desde, hasta, sede), (rs, i) -> new FilaHora(rs.getInt(1), rs.getInt(2), rs.getInt(3), dec(rs, 4)));
    }

    // ---------- HU7.5 a HU7.7 ----------

    /** Productos activos (con o sin ventas) y los inactivos que se vendieron en el periodo. */
    public List<FilaProducto> productos(LocalDateTime desde, LocalDateTime hasta, Long sede) {
        return jdbc.query(VENTAS + """
                ,
                dd AS (
                    SELECT x.venta_detalle_id, SUM(x.monto) monto
                    FROM devolucion_detalle x JOIN venta_detalle vd ON vd.id = x.venta_detalle_id JOIN f ON f.id = vd.venta_id
                    GROUP BY x.venta_detalle_id
                ),
                lp AS (
                    SELECT vd.producto_id, SUM(vd.cantidad - vd.cantidad_devuelta) unidades,
                           SUM(vd.subtotal - COALESCE(dd.monto, 0)) total,
                           SUM((vd.cantidad - vd.cantidad_devuelta) * vd.costo_unitario) costo
                    FROM venta_detalle vd JOIN f ON f.id = vd.venta_id LEFT JOIN dd ON dd.venta_detalle_id = vd.id
                    GROUP BY vd.producto_id
                )
                SELECT p.id, p.codigo, p.nombre, p.activo, COALESCE(lp.unidades, 0), COALESCE(lp.total, 0), COALESCE(lp.costo, 0)
                FROM producto p LEFT JOIN lp ON lp.producto_id = p.id
                WHERE p.activo = TRUE OR lp.producto_id IS NOT NULL
                """, periodo(desde, hasta, sede), (rs, i) -> new FilaProducto(rs.getLong(1), rs.getString(2),
                rs.getString(3), rs.getBoolean(4), rs.getInt(5), dec(rs, 6), dec(rs, 7)));
    }

    /** Productos activos con stock y sin ventas desde {@code limite} (o nunca vendidos). */
    public List<FilaSinVentas> sinVentas(LocalDateTime limite, Long sede) {
        return jdbc.query("""
                SELECT p.id, p.codigo, p.nombre, SUM(ss.stock) stock, SUM(ss.stock * ss.costo_promedio) capital,
                       (SELECT MAX(v.fecha_venta)
                        FROM venta_detalle vd JOIN venta v ON v.id = vd.venta_id JOIN ticket_pedido t ON t.id = v.ticket_id
                        WHERE vd.producto_id = p.id AND v.estado = 'COMPLETADA' AND (:sede IS NULL OR t.sede_id = :sede)) ultima
                FROM producto p JOIN stock_sede ss ON ss.producto_id = p.id
                WHERE p.activo = TRUE AND (:sede IS NULL OR ss.sede_id = :sede)
                GROUP BY p.id, p.codigo, p.nombre
                HAVING SUM(ss.stock) > 0 AND (ultima IS NULL OR ultima < :limite)
                ORDER BY capital DESC, p.codigo
                """, new MapSqlParameterSource().addValue("sede", sede, Types.BIGINT)
                .addValue("limite", Timestamp.valueOf(limite), Types.TIMESTAMP), (rs, i) -> {
            Timestamp ultima = rs.getTimestamp(6);
            return new FilaSinVentas(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getInt(4), dec(rs, 5),
                    ultima == null ? null : ultima.toLocalDateTime());
        });
    }

    /** Precios de los productos activos frente al costo promedio de cada sede con costo. */
    public List<FilaPrecio> precios(Long sede) {
        return jdbc.query("""
                SELECT p.codigo, p.nombre, s.nombre, p.precio_venta, p.precio_mayorista, ss.costo_promedio
                FROM stock_sede ss JOIN producto p ON p.id = ss.producto_id JOIN sede s ON s.id = ss.sede_id
                WHERE p.activo = TRUE AND ss.costo_promedio > 0 AND (:sede IS NULL OR ss.sede_id = :sede)
                ORDER BY p.codigo, s.nombre
                """, new MapSqlParameterSource().addValue("sede", sede, Types.BIGINT), (rs, i) -> new FilaPrecio(
                rs.getString(1), rs.getString(2), rs.getString(3), rs.getBigDecimal(4), rs.getBigDecimal(5), rs.getBigDecimal(6)));
    }

    // ---------- HU7.8 ----------

    /** Productos activos con stock en o por debajo del mínimo (PS2-6). */
    public int stockBajo(Long sede) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM stock_sede ss JOIN producto p ON p.id = ss.producto_id
                WHERE p.activo = TRUE AND ss.stock <= p.stock_minimo AND (:sede IS NULL OR ss.sede_id = :sede)
                """, new MapSqlParameterSource().addValue("sede", sede, Types.BIGINT), Integer.class);
    }

    /** Cajas cerradas con faltante en el periodo (por la fecha de cierre). */
    public FilaFaltantes faltantes(LocalDateTime desde, LocalDateTime hasta, Long sede) {
        return jdbc.queryForObject("""
                SELECT COUNT(*), COALESCE(SUM(-sc.diferencia), 0)
                FROM sesion_caja sc JOIN caja c ON c.id = sc.caja_id
                WHERE sc.estado = 'CERRADA' AND sc.diferencia < 0
                  AND sc.fecha_cierre >= :desde AND sc.fecha_cierre < :hasta AND (:sede IS NULL OR c.sede_id = :sede)
                """, periodo(desde, hasta, sede), (rs, i) -> new FilaFaltantes(rs.getInt(1), dec(rs, 2)));
    }

    /** Comprobantes y notas de crédito RECHAZADOS o pendientes con {@code minIntentos} o más intentos (PS7-10). */
    public int comprobantesConProblema(int minIntentos, Long sede) {
        return jdbc.queryForObject("""
                SELECT
                  (SELECT COUNT(*) FROM comprobante c JOIN venta v ON v.id = c.venta_id JOIN ticket_pedido t ON t.id = v.ticket_id
                   WHERE (c.estado_sunat = 'RECHAZADO' OR (c.estado_sunat = 'PENDIENTE_ENVIO' AND c.intentos_envio >= :min))
                     AND (:sede IS NULL OR t.sede_id = :sede))
                + (SELECT COUNT(*) FROM nota_credito n JOIN venta v ON v.id = n.venta_id JOIN ticket_pedido t ON t.id = v.ticket_id
                   WHERE (n.estado_sunat = 'RECHAZADO' OR (n.estado_sunat = 'PENDIENTE_ENVIO' AND n.intentos_envio >= :min))
                     AND (:sede IS NULL OR t.sede_id = :sede))
                """, new MapSqlParameterSource().addValue("min", minIntentos).addValue("sede", sede, Types.BIGINT), Integer.class);
    }

    /** Sedes activas sin ninguna venta completada en el día. */
    public List<String> sedesSinVentas(LocalDateTime inicioDia, LocalDateTime finDia, Long sede) {
        return jdbc.queryForList("""
                SELECT s.nombre FROM sede s
                WHERE s.activo = TRUE AND (:sede IS NULL OR s.id = :sede)
                  AND NOT EXISTS (SELECT 1 FROM venta v JOIN ticket_pedido t ON t.id = v.ticket_id
                                  WHERE t.sede_id = s.id AND v.estado = 'COMPLETADA'
                                    AND v.fecha_venta >= :desde AND v.fecha_venta < :hasta)
                ORDER BY s.nombre
                """, periodo(inicioDia, finDia, sede), String.class);
    }
}
