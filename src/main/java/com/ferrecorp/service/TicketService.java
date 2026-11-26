package com.ferrecorp.service;

import com.ferrecorp.dto.VentaDtos.*;
import com.ferrecorp.model.*;
import com.ferrecorp.model.TicketPedido.Identificacion;
import com.ferrecorp.model.TicketPedido.TipoComprobante;
import com.ferrecorp.repository.*;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Ticket de pedido del Vendedor (RF12, RF13, RF16–RF18, CU02, CU03, C07, C11). */
@Service
public class TicketService {

    public static final String MONTO_MAX_BOLETA_SIN_DNI = "monto_max_boleta_sin_dni";
    private static final BigDecimal LIMITE_POR_DEFECTO = new BigDecimal("700.00");
    private static final BigDecimal IGV_POR_DEFECTO = new BigDecimal("0.18");
    private static final ZoneId LIMA = ZoneId.of("America/Lima");
    private static final DateTimeFormatter AAAAMMDD = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final ProductoRepository productos;
    private final StockSedeRepository stocks;
    private final TicketPedidoRepository tickets;
    private final EmpleadoRepository empleados;
    private final SedeRepository sedes;
    private final ClienteService clienteService;
    private final ConfiguracionService configuracion;

    public TicketService(ProductoRepository productos, StockSedeRepository stocks, TicketPedidoRepository tickets,
                         EmpleadoRepository empleados, SedeRepository sedes, ClienteService clienteService,
                         ConfiguracionService configuracion) {
        this.productos = productos;
        this.stocks = stocks;
        this.tickets = tickets;
        this.empleados = empleados;
        this.sedes = sedes;
        this.clienteService = clienteService;
        this.configuracion = configuracion;
    }

    /** CU03: productos activos con precio y stock de la sede del Vendedor. Nunca muestra el costo. */
    @Transactional(readOnly = true)
    public List<ProductoVentaResponse> buscarProductos(String texto, EmpleadoAutenticado vendedor) {
        String filtro = (texto == null || texto.isBlank()) ? null : texto.trim();
        Map<Long, Integer> stock = stockDeSede(sedeDe(vendedor));
        return productos.buscarActivos(filtro).stream()
                .limit(50)
                .map(p -> {
                    int s = stock.getOrDefault(p.getId(), 0);
                    return new ProductoVentaResponse(p.getId(), p.getCodigo(), p.getNombre(), p.getPrecioVenta(),
                            p.getPrecioMayorista(), p.getCantidadMinMayorista(), s, s <= 0, p.getPrecioVenta() == null);
                })
                .toList();
    }

    /** CU02 paso 3: calcula líneas, mayorista y totales con el stock de la sede, sin guardar nada. */
    @Transactional(readOnly = true)
    public CotizacionResponse cotizar(TicketRequest datos, EmpleadoAutenticado vendedor) {
        Calculo c = calcular(datos.lineas(), sedeDe(vendedor));
        BigDecimal limite = limiteBoletaSinDni();
        return new CotizacionResponse(c.lineas, c.subtotal, c.igv, c.total, limite, c.total.compareTo(limite) > 0);
    }

    /** CU02 pasos 6–8: valida todo otra vez, numera y guarda el ticket como PENDIENTE. El stock no cambia. */
    @Transactional
    public TicketResponse confirmar(TicketRequest datos, EmpleadoAutenticado vendedor) {
        if (datos.tipoComprobante() == null) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "Seleccione Boleta o Factura");
        }
        Long sedeId = sedeDe(vendedor);
        Calculo c = calcular(datos.lineas(), sedeId);

        Cliente cliente = datos.clienteId() == null ? null : clienteService.obtener(datos.clienteId());
        Identificacion identificacion = validarIdentificacion(datos.tipoComprobante(), cliente, c.total, limiteBoletaSinDni());

        // PS3-1: número correlativo atómico por sede y día.
        LocalDate hoy = LocalDate.now(LIMA);
        tickets.avanzarCorrelativo(sedeId, hoy);
        long correlativo = tickets.ultimoCorrelativo();

        TicketPedido t = new TicketPedido();
        t.setSede(sedes.getReferenceById(sedeId));
        t.setNumero(String.format("T-%s-%04d", hoy.format(AAAAMMDD), correlativo));
        t.setVendedor(empleados.getReferenceById(vendedor.id()));
        t.setTipoComprobante(datos.tipoComprobante());
        t.setIdentificacion(identificacion);
        t.setCliente(cliente);
        t.setSubtotal(c.subtotal);
        t.setIgv(c.igv);
        t.setTotal(c.total);
        t.setEstado(TicketPedido.Estado.PENDIENTE);
        for (Linea l : c.internas) {
            TicketDetalle d = new TicketDetalle();
            d.setProducto(l.producto);
            d.setCantidad(l.cantidad);
            d.setPrecioUnitario(l.precio);
            d.setEsMayorista(l.mayorista);
            d.setSubtotal(l.subtotal);
            t.agregarDetalle(d);
        }
        return TicketResponse.de(tickets.saveAndFlush(t));
    }

    /** PS3-8: tickets del Vendedor en el día de hoy. */
    @Transactional(readOnly = true)
    public List<TicketResponse> misTicketsDeHoy(EmpleadoAutenticado vendedor) {
        LocalDate hoy = LocalDate.now(LIMA);
        return tickets.findByVendedorIdAndFechaCreacionBetweenOrderByFechaCreacionDesc(
                        vendedor.id(), hoy.atStartOfDay(), hoy.plusDays(1).atStartOfDay().minusNanos(1))
                .stream().map(TicketResponse::de).toList();
    }

    /** Reimpresión (PS3-8): el Vendedor solo ve tickets de su sede. */
    @Transactional(readOnly = true)
    public TicketResponse obtener(Long id, EmpleadoAutenticado actor) {
        TicketPedido t = tickets.findById(id)
                .filter(x -> Objects.equals(x.getSede().getId(), actor.sedeId()))
                .orElseThrow(() -> new NegocioException(HttpStatus.NOT_FOUND, "Ticket no encontrado"));
        return TicketResponse.de(t);
    }

    // ---------------------------------------------------------------- reglas

    /**
     * C07, RF17, RF18, PS3-9:
     * - Factura: cliente con RUC obligatorio.
     * - Boleta de hasta el límite: sin documento o con DNI.
     * - Boleta de más del límite: DNI obligatorio.
     * - Un RUC no va en boleta.
     */
    static Identificacion validarIdentificacion(TipoComprobante tipo, Cliente cliente, BigDecimal total, BigDecimal limite) {
        if (tipo == TipoComprobante.FACTURA) {
            if (cliente == null || cliente.getTipoDocumento() != Cliente.TipoDocumento.RUC) {
                throw new NegocioException(HttpStatus.BAD_REQUEST, "Para emitir factura identifique al cliente con su RUC");
            }
            if (cliente.getDireccion() == null || cliente.getDireccion().isBlank()) { // PS5-4
                throw new NegocioException(HttpStatus.BAD_REQUEST,
                        "El cliente no tiene dirección fiscal: complétela para emitir factura", "FALTA_DIRECCION");
            }
            return Identificacion.RUC;
        }
        if (cliente != null && cliente.getTipoDocumento() == Cliente.TipoDocumento.RUC) {
            throw new NegocioException(HttpStatus.BAD_REQUEST,
                    "Un cliente con RUC debe llevar factura. Para boleta, identifíquelo con DNI");
        }
        if (cliente == null) {
            if (total.compareTo(limite) > 0) {
                throw new NegocioException(HttpStatus.BAD_REQUEST,
                        "El total supera S/ " + limite.setScale(2, RoundingMode.HALF_UP) + ": ingrese el DNI del cliente");
            }
            return Identificacion.SIN_DOCUMENTO;
        }
        return Identificacion.DNI;
    }

    /** PS3-5: los precios incluyen IGV; subtotal = total ÷ (1 + IGV), IGV = total − subtotal. */
    static BigDecimal[] desglosarIgv(BigDecimal total, BigDecimal tasaIgv) {
        BigDecimal subtotal = total.divide(BigDecimal.ONE.add(tasaIgv), 2, RoundingMode.HALF_UP);
        return new BigDecimal[]{subtotal, total.subtract(subtotal)};
    }

    private record Linea(Producto producto, int cantidad, BigDecimal precio, boolean mayorista, BigDecimal subtotal, int stock) {
    }

    private record Calculo(List<Linea> internas, List<LineaResponse> lineas,
                           BigDecimal subtotal, BigDecimal igv, BigDecimal total) {
    }

    private Calculo calcular(List<LineaRequest> pedido, Long sedeId) {
        // PS3-4: el mismo producto dos veces suma en una sola línea (se conserva el orden de llegada).
        Map<Long, Integer> cantidades = new LinkedHashMap<>();
        for (LineaRequest l : pedido) {
            cantidades.merge(l.productoId(), l.cantidad(), Integer::sum);
        }

        Map<Long, Producto> porId = productos.findAllById(cantidades.keySet()).stream()
                .collect(Collectors.toMap(Producto::getId, Function.identity()));
        Map<Long, Integer> stock = stockDeSede(sedeId);

        List<Linea> lineas = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (Map.Entry<Long, Integer> e : cantidades.entrySet()) {
            Producto p = porId.get(e.getKey());
            if (p == null || !p.isActivo()) {
                throw new NegocioException(HttpStatus.BAD_REQUEST, "Producto no encontrado"); // CU03 2.1
            }
            if (p.getPrecioVenta() == null) {
                throw new NegocioException(HttpStatus.BAD_REQUEST, p.getCodigo() + " " + p.getNombre() + " todavía no tiene precio");
            }
            int disponible = stock.getOrDefault(p.getId(), 0);
            int cantidad = e.getValue();
            if (disponible <= 0) {
                throw new NegocioException(HttpStatus.BAD_REQUEST, p.getCodigo() + " " + p.getNombre() + ": Sin stock"); // CU03 3.1
            }
            if (cantidad > disponible) {
                throw new NegocioException(HttpStatus.BAD_REQUEST,
                        "Stock insuficiente: " + p.getCodigo() + " " + p.getNombre() + " (disponible: " + disponible + ")"); // CU02 7.1
            }
            // C11: desde la cantidad mínima mayorista se cobra el precio mayorista.
            boolean mayorista = p.getCantidadMinMayorista() != null && p.getPrecioMayorista() != null
                    && cantidad >= p.getCantidadMinMayorista();
            BigDecimal precio = mayorista ? p.getPrecioMayorista() : p.getPrecioVenta();
            BigDecimal subtotal = precio.multiply(BigDecimal.valueOf(cantidad)).setScale(2, RoundingMode.HALF_UP);
            lineas.add(new Linea(p, cantidad, precio, mayorista, subtotal, disponible));
            total = total.add(subtotal);
        }

        BigDecimal[] partes = desglosarIgv(total, configuracion.decimal(ConfiguracionService.IGV_TASA, IGV_POR_DEFECTO));
        List<LineaResponse> respuesta = lineas.stream()
                .map(l -> new LineaResponse(l.producto.getId(), l.producto.getCodigo(), l.producto.getNombre(), l.cantidad,
                        l.precio, l.mayorista, l.subtotal, l.stock))
                .toList();
        return new Calculo(lineas, respuesta, partes[0], partes[1], total);
    }

    private Map<Long, Integer> stockDeSede(Long sedeId) {
        return stocks.findBySedeId(sedeId).stream()
                .collect(Collectors.toMap(StockSede::getProductoId, StockSede::getStock));
    }

    private BigDecimal limiteBoletaSinDni() {
        return configuracion.decimal(MONTO_MAX_BOLETA_SIN_DNI, LIMITE_POR_DEFECTO);
    }

    private static Long sedeDe(EmpleadoAutenticado vendedor) {
        if (vendedor.sedeId() == null) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "El empleado no tiene sede asignada");
        }
        return vendedor.sedeId();
    }
}
