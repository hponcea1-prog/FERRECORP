package com.ferrecorp.dto;

import com.ferrecorp.model.IngresoMercaderia;
import com.ferrecorp.model.MovimientoStock;
import com.ferrecorp.model.MovimientoStock.Motivo;
import com.ferrecorp.model.Producto;
import com.ferrecorp.model.Proveedor;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Objetos de entrada y salida de la API de inventario (Sprint 2). */
public final class InventarioDtos {

    private InventarioDtos() {
    }

    // ---------- Productos (CU11–CU14) ----------

    public record ProductoRequest(
            @NotBlank(message = "Ingrese el nombre del producto")
            @Size(max = 150, message = "El nombre admite como máximo 150 caracteres")
            String nombre,

            @Size(max = 500, message = "La descripción admite como máximo 500 caracteres")
            String descripcion,

            @NotNull(message = "Ingrese el % de utilidad")
            @DecimalMin(value = "0", message = "El % de utilidad no puede ser negativo")
            @DecimalMax(value = "999.99", message = "El % de utilidad no puede superar 999.99")
            @Digits(integer = 3, fraction = 2, message = "El % de utilidad admite 2 decimales")
            BigDecimal margenUtilidad,

            @DecimalMin(value = "0.01", message = "El precio de venta debe ser mayor que 0")
            @Digits(integer = 8, fraction = 2, message = "El precio de venta admite 2 decimales")
            BigDecimal precioVenta,

            @DecimalMin(value = "0.01", message = "El precio mayorista debe ser mayor que 0")
            @Digits(integer = 8, fraction = 2, message = "El precio mayorista admite 2 decimales")
            BigDecimal precioMayorista,

            @Min(value = 2, message = "La cantidad mínima mayorista debe ser 2 o más")
            Integer cantidadMinMayorista,

            @NotNull(message = "Ingrese el stock mínimo")
            @Min(value = 0, message = "El stock mínimo no puede ser negativo")
            Integer stockMinimo) {
    }

    /** Producto con el stock de la sede consultada. */
    public record ProductoResponse(Long id, String codigo, String nombre, String descripcion,
                                   BigDecimal margenUtilidad, BigDecimal precioVenta,
                                   BigDecimal precioMayorista, Integer cantidadMinMayorista,
                                   int stockMinimo, Integer stock, BigDecimal costoPromedio,
                                   boolean stockBajo, boolean activo) {

        public static ProductoResponse de(Producto p, Integer stock, BigDecimal costoPromedio) {
            boolean bajo = stock != null && stock <= p.getStockMinimo(); // PS2-6
            return new ProductoResponse(p.getId(), p.getCodigo(), p.getNombre(), p.getDescripcion(),
                    p.getMargenUtilidad(), p.getPrecioVenta(), p.getPrecioMayorista(),
                    p.getCantidadMinMayorista(), p.getStockMinimo(), stock, costoPromedio, bajo, p.isActivo());
        }

        public static ProductoResponse de(Producto p) {
            return de(p, null, null);
        }
    }

    // ---------- Proveedores ----------

    public record ProveedorRequest(
            @NotBlank(message = "Ingrese el nombre del proveedor")
            @Size(max = 150, message = "El nombre admite como máximo 150 caracteres")
            String nombre,

            @Pattern(regexp = "^$|\\d{11}", message = "El RUC debe tener 11 dígitos")
            String ruc,

            @Size(max = 20, message = "El teléfono admite como máximo 20 caracteres")
            String telefono) {
    }

    public record ProveedorResponse(Long id, String nombre, String ruc, String telefono, boolean activo) {

        public static ProveedorResponse de(Proveedor p) {
            return new ProveedorResponse(p.getId(), p.getNombre(), p.getRuc(), p.getTelefono(), p.isActivo());
        }
    }

    // ---------- Ingreso de mercadería (CU26) ----------

    public record IngresoRequest(
            @NotNull(message = "Seleccione el producto") Long productoId,
            Long sedeId,
            @NotNull(message = "Seleccione el proveedor") Long proveedorId,

            @NotNull(message = "Ingrese la cantidad")
            @Min(value = 1, message = "La cantidad debe ser mayor que cero")
            Integer cantidad,

            @NotNull(message = "Ingrese el costo unitario")
            @DecimalMin(value = "0.0001", message = "El costo unitario debe ser mayor que cero")
            @Digits(integer = 8, fraction = 4, message = "El costo unitario admite 4 decimales")
            BigDecimal costoUnitario,

            @NotNull(message = "Ingrese la fecha del ingreso")
            LocalDate fechaIngreso,

            LocalDate fechaVencimiento,

            /** HU2.8: si es true, el precio de venta pasa a {@code nuevoPrecioVenta}. */
            boolean actualizarPrecio,

            @DecimalMin(value = "0.01", message = "El precio de venta debe ser mayor que 0")
            @Digits(integer = 8, fraction = 2, message = "El precio de venta admite 2 decimales")
            BigDecimal nuevoPrecioVenta) {
    }

    /** Vista previa del ingreso, antes de guardarlo (HU2.8). */
    /** {@code advertencias}: precios que quedarían por debajo del nuevo costo promedio (PS4-12). */
    public record SimulacionIngresoResponse(int stockActual, BigDecimal costoPromedioActual,
                                            int stockNuevo, BigDecimal costoPromedioNuevo,
                                            BigDecimal pvpSugerido, BigDecimal precioVentaActual,
                                            List<String> advertencias) {
    }

    public record IngresoResponse(Long id, String productoCodigo, String productoNombre, String sedeNombre,
                                  String proveedorNombre, int cantidad, BigDecimal costoUnitario,
                                  LocalDate fechaIngreso, LocalDate fechaVencimiento, LocalDateTime fechaRegistro) {

        public static IngresoResponse de(IngresoMercaderia i) {
            return new IngresoResponse(i.getId(), i.getProducto().getCodigo(), i.getProducto().getNombre(),
                    i.getSede().getNombre(), i.getProveedor().getNombre(), i.getCantidad(), i.getCostoUnitario(),
                    i.getFechaIngreso(), i.getFechaVencimiento(), i.getFechaRegistro());
        }
    }

    public record IngresoRegistradoResponse(String mensaje, IngresoResponse ingreso, int stockNuevo,
                                            BigDecimal costoPromedioNuevo, BigDecimal pvpSugerido,
                                            BigDecimal precioVenta, List<String> advertencias) {
    }

    // ---------- Ajuste y kardex (C18) ----------

    public record AjusteRequest(
            @NotNull(message = "Seleccione el producto") Long productoId,
            Long sedeId,
            @NotNull(message = "Ingrese la cantidad a ajustar") Integer cantidad,
            @NotNull(message = "Seleccione el motivo del ajuste") Motivo motivo,
            @Size(max = 200, message = "La observación admite como máximo 200 caracteres") String observacion) {
    }

    public record MovimientoResponse(Long id, LocalDateTime fecha, MovimientoStock.Tipo tipo, int cantidad,
                                     int stockResultante, BigDecimal costoUnitario, Motivo motivo,
                                     String observacion, String empleado) {

        public static MovimientoResponse de(MovimientoStock m) {
            return new MovimientoResponse(m.getId(), m.getFecha(), m.getTipo(), m.getCantidad(),
                    m.getStockResultante(), m.getCostoUnitario(), m.getMotivo(), m.getObservacion(),
                    m.getEmpleado().getNombres());
        }
    }
}
