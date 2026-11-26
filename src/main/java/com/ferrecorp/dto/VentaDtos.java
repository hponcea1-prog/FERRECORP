package com.ferrecorp.dto;

import com.ferrecorp.model.Cliente;
import com.ferrecorp.model.Cliente.TipoDocumento;
import com.ferrecorp.model.TicketDetalle;
import com.ferrecorp.model.TicketPedido;
import com.ferrecorp.model.TicketPedido.TipoComprobante;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Objetos de entrada y salida de clientes y tickets de pedido (Sprint 3). */
public final class VentaDtos {

    private VentaDtos() {
    }

    // ---------- Clientes (CU27, CU28) ----------

    public record ClienteRequest(
            @NotNull(message = "Seleccione el tipo de documento") TipoDocumento tipoDocumento,
            @NotBlank(message = "Ingrese el número de documento")
            @Pattern(regexp = "\\d{8}|\\d{11}", message = "El DNI debe tener 8 dígitos y el RUC 11")
            String numeroDocumento,
            @NotBlank(message = "Ingrese el nombre o la razón social")
            @Size(max = 200, message = "El nombre admite como máximo 200 caracteres")
            String nombreRazonSocial,
            @Size(max = 250, message = "La dirección admite como máximo 250 caracteres")
            String direccion) {
    }

    public record ClienteResponse(Long id, TipoDocumento tipoDocumento, String numeroDocumento,
                                  String nombreRazonSocial, String direccion, String tipoCliente,
                                  Cliente.OrigenDatos origenDatos) {

        public static ClienteResponse de(Cliente c) {
            return new ClienteResponse(c.getId(), c.getTipoDocumento(), c.getNumeroDocumento(), c.getNombreRazonSocial(),
                    c.getDireccion(), c.getTipoDocumento() == TipoDocumento.DNI ? "Persona" : "Empresa", c.getOrigenDatos());
        }
    }

    /** CU05/CU06: resultado de la consulta. {@code fuente}: REGISTRO (ya existía), RENIEC o SUNAT. */
    public record ConsultaDocumentoResponse(ClienteResponse cliente, String fuente, String advertencia) {
    }

    public record DireccionRequest(
            @NotBlank(message = "Ingrese la dirección fiscal")
            @Size(max = 250, message = "La dirección admite como máximo 250 caracteres")
            String direccion) {
    }

    /** CU27 4.1: indica si el cliente ya existía para no duplicarlo. */
    public record ClienteRegistradoResponse(ClienteResponse cliente, boolean yaExistia) {
    }

    // ---------- Productos para el Vendedor (CU03) ----------

    /** Producto visto por el Vendedor: sin costo. */
    public record ProductoVentaResponse(Long id, String codigo, String nombre, BigDecimal precioVenta,
                                        BigDecimal precioMayorista, Integer cantidadMinMayorista, int stock,
                                        boolean sinStock, boolean sinPrecio) {
    }

    // ---------- Ticket (CU02) ----------

    public record LineaRequest(
            @NotNull(message = "Falta el producto") Long productoId,
            @NotNull(message = "Ingrese la cantidad") @Min(value = 1, message = "La cantidad debe ser mayor que cero") Integer cantidad) {
    }

    /** Ticket en armado: para cotizar solo hacen falta las líneas. */
    public record TicketRequest(
            @NotEmpty(message = "Agregue al menos un producto al ticket") List<@Valid LineaRequest> lineas,
            TipoComprobante tipoComprobante,
            Long clienteId) {
    }

    public record LineaResponse(Long productoId, String codigo, String nombre, int cantidad, BigDecimal precioUnitario,
                                boolean esMayorista, BigDecimal subtotal, int stockDisponible) {

        public static LineaResponse de(TicketDetalle d) {
            return new LineaResponse(d.getProducto().getId(), d.getProducto().getCodigo(), d.getProducto().getNombre(),
                    d.getCantidad(), d.getPrecioUnitario(), d.isEsMayorista(), d.getSubtotal(), 0);
        }
    }

    /** Cálculo del ticket sin guardarlo (CU02 paso 3) y estado de la regla de identificación (C07). */
    public record CotizacionResponse(List<LineaResponse> lineas, BigDecimal subtotal, BigDecimal igv, BigDecimal total,
                                     BigDecimal montoMaxBoletaSinDni, boolean dniObligatorio) {
    }

    public record TicketResponse(Long id, String numero, String sede, String vendedor, TipoComprobante tipoComprobante,
                                 TicketPedido.Identificacion identificacion, ClienteResponse cliente,
                                 List<LineaResponse> lineas, BigDecimal subtotal, BigDecimal igv, BigDecimal total,
                                 TicketPedido.Estado estado, LocalDateTime fechaCreacion) {

        public static TicketResponse de(TicketPedido t) {
            return new TicketResponse(t.getId(), t.getNumero(), t.getSede().getNombre(), t.getVendedor().getNombres(),
                    t.getTipoComprobante(), t.getIdentificacion(),
                    t.getCliente() == null ? null : ClienteResponse.de(t.getCliente()),
                    t.getDetalles().stream().map(LineaResponse::de).toList(),
                    t.getSubtotal(), t.getIgv(), t.getTotal(), t.getEstado(), t.getFechaCreacion());
        }
    }
}
