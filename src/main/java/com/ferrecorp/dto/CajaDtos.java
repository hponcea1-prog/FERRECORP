package com.ferrecorp.dto;

import com.ferrecorp.dto.VentaDtos.TicketResponse;
import com.ferrecorp.model.*;
import com.ferrecorp.model.Venta.MetodoPago;
import com.ferrecorp.model.Venta.TipoTarjeta;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Objetos de entrada y salida de cajas, cobro, comprobantes y ventas (Sprint 4). */
public final class CajaDtos {

    private CajaDtos() {
    }

    // ---------- Cajas (Encargado) ----------

    public record CajaRequest(
            Long sedeId,
            @NotBlank(message = "Ingrese el nombre de la caja")
            @Size(max = 50, message = "El nombre admite como máximo 50 caracteres")
            String nombre) {
    }

    /** {@code enUsoPor}: nombre del cajero que la tiene abierta o pausada, o null si está libre. */
    public record CajaResponse(Long id, Long sedeId, String sede, String nombre, boolean activo,
                               String enUsoPor, SesionCaja.Estado estadoSesion) {
    }

    // ---------- Sesión del cajero ----------

    public record AperturaRequest(
            @NotNull(message = "Seleccione la caja") Long cajaId,
            @NotNull(message = "Ingrese el monto inicial")
            @DecimalMin(value = "0", message = "El monto inicial no puede ser negativo")
            @Digits(integer = 8, fraction = 2, message = "El monto inicial admite 2 decimales")
            BigDecimal montoInicial) {
    }

    public record PausaRequest(
            @NotBlank(message = "Ingrese el motivo de la pausa")
            @Size(max = 200, message = "El motivo admite como máximo 200 caracteres")
            String motivo) {
    }

    public record CierreRequest(
            @NotNull(message = "Ingrese el efectivo contado")
            @DecimalMin(value = "0", message = "El efectivo contado no puede ser negativo")
            @Digits(integer = 10, fraction = 2, message = "El efectivo contado admite 2 decimales")
            BigDecimal efectivoContado) {
    }

    /** Estado de la caja del cajero; también es el resumen previo y final del cierre (CU22). */
    public record SesionResponse(Long id, Long cajaId, String caja, String sede, SesionCaja.Estado estado,
                                 BigDecimal montoInicial, LocalDateTime fechaApertura, LocalDateTime fechaCierre,
                                 String motivoPausa, long ventas,
                                 BigDecimal totalEfectivo, BigDecimal totalYape, BigDecimal totalTarjeta,
                                 BigDecimal efectivoEsperado, BigDecimal efectivoContado, BigDecimal diferencia,
                                 String resultadoArqueo, Integer ticketsAnulados, BigDecimal montoMinimoApertura) {
    }

    /** Lo que ve el cajero antes de abrir: sus cajas libres y el mínimo que aplica a cada una (C08). */
    public record CajaDisponibleResponse(Long id, String nombre, BigDecimal montoMinimo, boolean primeraDelDia) {
    }

    // ---------- Cobro (CU07, CU08) ----------

    public record AnulacionTicketRequest(
            @NotBlank(message = "Ingrese el motivo de la anulación")
            @Size(max = 200, message = "El motivo admite como máximo 200 caracteres")
            String motivo) {
    }

    public record CobroRequest(
            @NotNull(message = "Seleccione el método de pago") MetodoPago metodoPago,
            @DecimalMin(value = "0", message = "El monto recibido no puede ser negativo")
            @Digits(integer = 8, fraction = 2, message = "El monto recibido admite 2 decimales")
            BigDecimal montoRecibido,
            TipoTarjeta tipoTarjeta,
            @Size(max = 30, message = "El número de operación admite como máximo 30 caracteres")
            String numeroOperacion) {
    }

    // ---------- Comprobante y venta ----------

    public record EmisorResponse(String ruc, String razonSocial, String nombreComercial, String direccionFiscal) {
    }

    /** {@code ventaDetalleId} y {@code cantidadDevuelta} sirven para registrar devoluciones (CU25). */
    public record LineaComprobanteResponse(Long ventaDetalleId, String codigo, String descripcion, int cantidad,
                                           BigDecimal precioUnitario, BigDecimal importe, int cantidadDevuelta) {
    }

    // ---------- Devolución (CU25) ----------

    public record LineaDevolucionRequest(
            @NotNull(message = "Falta el producto") Long ventaDetalleId,
            @NotNull(message = "Ingrese la cantidad") @Min(value = 1, message = "La cantidad a devolver debe ser mayor que cero")
            Integer cantidad) {
    }

    public record DevolucionRequest(
            @NotBlank(message = "Ingrese el motivo de la devolución")
            @Size(max = 200, message = "El motivo admite como máximo 200 caracteres")
            String motivo,
            @NotEmpty(message = "Seleccione al menos un producto a devolver")
            List<@jakarta.validation.Valid LineaDevolucionRequest> lineas) {
    }

    /** Todo lo necesario para imprimir el comprobante (C14) y ver el detalle de la venta (CU16). */
    public record VentaResponse(Long id, String comprobante, Comprobante.Tipo tipoComprobante, LocalDateTime fechaEmision,
                                Comprobante.EstadoSunat estadoSunat, EmisorResponse emisor, String sede, String sedeDireccion,
                                String clienteDocumento, String clienteNombre, String ticket, String vendedor, String cajero,
                                String caja, List<LineaComprobanteResponse> lineas, BigDecimal subtotal, BigDecimal igv,
                                BigDecimal total, MetodoPago metodoPago, BigDecimal montoRecibido, BigDecimal vuelto,
                                TipoTarjeta tipoTarjeta, String numeroOperacion, Venta.Estado estado,
                                LocalDateTime fechaLimiteDevolucion, String estadoPlazo, long minutosRestantes,
                                String sunatDescripcion, String enlacePdf, String motivoAnulacion,
                                String notaCredito, Comprobante.EstadoSunat notaCreditoEstadoSunat) {
    }

    /** Respuesta del ticket buscado por el cajero (CU20). */
    /** C32: un ticket pendiente en la lista del Cajero (sin el detalle de productos). */
    public record TicketPorCobrarResponse(Long id, String numero, LocalDateTime fechaCreacion, String vendedor,
                                          String cliente, String tipoComprobante, BigDecimal total) {

        /** Arma la fila a partir de las columnas de {@code TicketPedidoRepository.porCobrar} (C39). */
        public static TicketPorCobrarResponse deFila(Object[] f) {
            String cliente = f[4] == null ? "Clientes varios" : f[4] + " " + f[5];
            return new TicketPorCobrarResponse((Long) f[0], (String) f[1], (LocalDateTime) f[2], (String) f[3],
                    cliente, ((TicketPedido.TipoComprobante) f[6]).name(), (BigDecimal) f[7]);
        }
    }

    /** C39: los primeros tickets por cobrar (los más antiguos) y cuántos hay en total en la sede. */
    public record TicketsPorCobrarResponse(long total, List<TicketPorCobrarResponse> tickets) {
    }

    public record TicketCajaResponse(TicketResponse ticket, boolean cobrable, String mensaje) {
    }

    // ---------- Consulta de ventas (CU15) ----------

    public record VentaResumenResponse(Long id, String comprobante, LocalDateTime fecha, String sede, String cliente,
                                       String vendedor, String cajero, MetodoPago metodoPago, BigDecimal total,
                                       Venta.Estado estado, LocalDateTime fechaLimiteDevolucion, String estadoPlazo,
                                       long minutosRestantes) {
    }

    /** {@code margenBruto}: ingresos − devoluciones − costo, sin IGV, de las ventas filtradas (PS6-10). */
    public record ConsultaVentasResponse(List<VentaResumenResponse> ventas, int cantidad, BigDecimal total,
                                         BigDecimal margenBruto) {
    }
}
