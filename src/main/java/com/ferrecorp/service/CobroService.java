package com.ferrecorp.service;

import com.ferrecorp.dto.CajaDtos.*;
import com.ferrecorp.dto.VentaDtos.TicketResponse;
import com.ferrecorp.model.*;
import com.ferrecorp.model.Venta.MetodoPago;
import com.ferrecorp.repository.*;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Atención y cobro de tickets por el Cajero (CU07, CU08, CU20, CU23, RF20–RF27, D1, D4, RNF06). */
@Service
public class CobroService {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");
    /** C39: cuántos tickets por cobrar se muestran como máximo (los más antiguos primero). */
    static final int MAX_POR_COBRAR = 50;
    private static final DateTimeFormatter AAAAMMDD = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final TicketPedidoRepository tickets;
    private final StockSedeRepository stocks;
    private final VentaRepository ventas;
    private final EmpleadoRepository empleados;
    private final SesionCajaService sesionCajaService;
    private final ComprobanteService comprobanteService;
    private final ConfiguracionService configuracion;

    public CobroService(TicketPedidoRepository tickets, StockSedeRepository stocks, VentaRepository ventas,
                        EmpleadoRepository empleados, SesionCajaService sesionCajaService,
                        ComprobanteService comprobanteService, ConfiguracionService configuracion) {
        this.tickets = tickets;
        this.stocks = stocks;
        this.ventas = ventas;
        this.empleados = empleados;
        this.sesionCajaService = sesionCajaService;
        this.comprobanteService = comprobanteService;
        this.configuracion = configuracion;
    }

    /**
     * CU20 pasos 1–3. Acepta el número completo o solo el correlativo de hoy («7» → T-AAAAMMDD-0007).
     * Requiere la caja abierta o pausada.
     */
    @Transactional(readOnly = true)
    public TicketCajaResponse buscarTicket(String numero, EmpleadoAutenticado cajero) {
        sesionCajaService.sesionActiva(cajero);
        String n = normalizarNumero(numero);
        TicketPedido t = tickets.findBySedeIdAndNumero(cajero.sedeId(), n)
                .orElseThrow(() -> new NegocioException(HttpStatus.NOT_FOUND, "Ticket no encontrado")); // CU20 2.1
        String mensaje = switch (t.getEstado()) { // CU20 2.2
            case PENDIENTE -> null;
            case PAGADO -> "El ticket ya fue pagado";
            case ANULADO -> "El ticket está anulado" + (t.getMotivoAnulacion() == null ? "" : ": " + t.getMotivoAnulacion());
        };
        return new TicketCajaResponse(TicketResponse.de(t), t.getEstado() == TicketPedido.Estado.PENDIENTE, mensaje);
    }

    /**
     * C32: todos los tickets por cobrar de la sede del Cajero, por si el cliente no recuerda su número
     * o el Cajero se confunde al escribirlo. Requiere la caja abierta, igual que buscar por número.
     */
    @Transactional(readOnly = true)
    public TicketsPorCobrarResponse ticketsPorCobrar(EmpleadoAutenticado cajero) {
        sesionCajaService.sesionActiva(cajero);
        // C39: solo los más antiguos, en una consulta; el total se cuenta aparte para mostrarlo en pantalla.
        List<TicketPorCobrarResponse> primeros = tickets.porCobrar(cajero.sedeId(), PageRequest.of(0, MAX_POR_COBRAR))
                .stream().map(TicketPorCobrarResponse::deFila).toList();
        long total = primeros.size() < MAX_POR_COBRAR ? primeros.size() : tickets.contarPorCobrar(cajero.sedeId());
        return new TicketsPorCobrarResponse(total, primeros);
    }

    /** CU23: anular un ticket pendiente con motivo. El stock no cambia. */
    @Transactional
    public TicketResponse anularTicket(Long ticketId, String motivo, EmpleadoAutenticado cajero) {
        sesionCajaService.sesionActiva(cajero);
        TicketPedido t = ticketPendienteBloqueado(ticketId, cajero);
        t.anular(motivo.trim(), cajero.id());
        return TicketResponse.de(tickets.save(t));
    }

    /**
     * CU07 + CU10 en una sola transacción: valida el pago, revisa y descuenta el stock, registra la venta
     * con el costo vigente (D4), marca el ticket como pagado y emite el comprobante. Si algo falla, no se
     * guarda nada y el ticket sigue pendiente (CU20 4.1).
     */
    @Transactional
    public VentaResponse cobrar(Long ticketId, CobroRequest pago, EmpleadoAutenticado cajero) {
        SesionCaja sesion = sesionCajaService.sesionParaCobrar(cajero);
        TicketPedido t = ticketPendienteBloqueado(ticketId, cajero);
        validarPago(pago, t.getTotal());

        Long sedeId = t.getSede().getId();
        // RNF06: bloquea el stock en orden de producto (evita bloqueos cruzados) y verifica que alcance.
        List<TicketDetalle> lineas = t.getDetalles().stream()
                .sorted(Comparator.comparing(d -> d.getProducto().getId())).toList();
        List<StockSede> bloqueados = lineas.stream().map(d -> {
            StockSede s = stocks.bloquear(d.getProducto().getId(), sedeId).orElse(null);
            int disponible = s == null ? 0 : s.getStock();
            if (disponible < d.getCantidad()) { // CU07 6.1
                throw new NegocioException(HttpStatus.CONFLICT, "Stock insuficiente: " + d.getProducto().getCodigo() + " "
                        + d.getProducto().getNombre() + " (disponible: " + disponible + ", pedido: " + d.getCantidad() + ")");
            }
            return s;
        }).toList();

        LocalDateTime ahora = LocalDateTime.now();
        int horas = configuracion.entero(ConfiguracionService.DEVOLUCION_HORAS_MAX, 48);

        Venta v = new Venta();
        v.setTicket(t);
        v.setSesionCaja(sesion);
        v.setCajero(empleados.getReferenceById(cajero.id()));
        v.setCliente(t.getCliente());
        v.setMetodoPago(pago.metodoPago());
        if (pago.metodoPago() == MetodoPago.EFECTIVO) {
            v.setMontoRecibido(pago.montoRecibido());
            v.setVuelto(calcularVuelto(pago.montoRecibido(), t.getTotal())); // CU08
        } else {
            v.setNumeroOperacion(pago.numeroOperacion().trim());
            if (pago.metodoPago() == MetodoPago.TARJETA) {
                v.setTipoTarjeta(pago.tipoTarjeta());
            }
        }
        v.setSubtotal(t.getSubtotal());
        v.setIgv(t.getIgv());
        v.setTotal(t.getTotal()); // PS4-5: se cobra el precio del ticket
        v.setFechaVenta(ahora);
        v.setFechaLimiteDevolucion(ahora.plusHours(horas)); // PS4-8
        for (int i = 0; i < lineas.size(); i++) {
            TicketDetalle d = lineas.get(i);
            VentaDetalle vd = new VentaDetalle();
            vd.setProducto(d.getProducto());
            vd.setCantidad(d.getCantidad());
            vd.setPrecioUnitario(d.getPrecioUnitario());
            vd.setCostoUnitario(bloqueados.get(i).getCostoPromedio()); // D4: costo vigente al cobrar
            vd.setSubtotal(d.getSubtotal());
            v.agregarDetalle(vd);
        }
        v = ventas.saveAndFlush(v);

        // RF27: descuenta el stock (el costo promedio no cambia al vender).
        for (int i = 0; i < lineas.size(); i++) {
            StockSede s = bloqueados.get(i);
            int cantidad = lineas.get(i).getCantidad();
            s.setStock(s.getStock() - cantidad);
            stocks.save(s);
        }

        t.setEstado(TicketPedido.Estado.PAGADO); // CU07 7
        tickets.save(t);
        comprobanteService.emitir(v, t);
        return comprobanteService.respuesta(v);
    }

    // ---------- reglas ----------

    /** CU08: vuelto = recibido − total; si falta dinero, «Monto insuficiente». */
    static BigDecimal calcularVuelto(BigDecimal recibido, BigDecimal total) {
        if (recibido == null || recibido.compareTo(total) < 0) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "Monto insuficiente");
        }
        return recibido.subtract(total);
    }

    /** RF22, C16, C19, PS4-6. */
    static void validarPago(CobroRequest pago, BigDecimal total) {
        switch (pago.metodoPago()) {
            case EFECTIVO -> calcularVuelto(pago.montoRecibido(), total);
            case YAPE -> exigirOperacion(pago, "Ingrese el número de operación de Yape");
            case TARJETA -> {
                if (pago.tipoTarjeta() == null) {
                    throw new NegocioException(HttpStatus.BAD_REQUEST, "Seleccione tarjeta de débito o crédito");
                }
                exigirOperacion(pago, "Ingrese el número de operación del voucher");
            }
        }
    }

    private static void exigirOperacion(CobroRequest pago, String mensaje) {
        if (pago.numeroOperacion() == null || pago.numeroOperacion().isBlank()) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, mensaje);
        }
    }

    static String normalizarNumero(String numero) {
        String n = numero == null ? "" : numero.trim().toUpperCase(Locale.ROOT);
        if (n.matches("\\d{1,4}")) {
            return String.format("T-%s-%04d", LocalDate.now(LIMA).format(AAAAMMDD), Integer.parseInt(n));
        }
        return n;
    }

    private TicketPedido ticketPendienteBloqueado(Long ticketId, EmpleadoAutenticado cajero) {
        TicketPedido t = tickets.bloquear(ticketId)
                .filter(x -> Objects.equals(x.getSede().getId(), cajero.sedeId()))
                .orElseThrow(() -> new NegocioException(HttpStatus.NOT_FOUND, "Ticket no encontrado"));
        if (t.getEstado() != TicketPedido.Estado.PENDIENTE) {
            throw new NegocioException(HttpStatus.CONFLICT,
                    t.getEstado() == TicketPedido.Estado.PAGADO ? "El ticket ya fue pagado" : "El ticket está anulado");
        }
        return t;
    }
}
