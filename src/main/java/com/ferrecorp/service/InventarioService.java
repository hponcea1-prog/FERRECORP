package com.ferrecorp.service;

import com.ferrecorp.dto.InventarioDtos.*;
import com.ferrecorp.model.*;
import com.ferrecorp.repository.*;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * Movimientos de stock: ingreso de mercadería (CU26), ajustes (C18) y kardex.
 * Todo cambio de stock bloquea la fila de {@code stock_sede} y deja una línea en el kardex.
 */
@Service
public class InventarioService {

    private static final BigDecimal IGV_POR_DEFECTO = new BigDecimal("0.18");
    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    private final ProductoService productoService;
    private final ProveedorService proveedorService;
    private final SedeService sedeService;
    private final ConfiguracionService configuracion;
    private final ProductoRepository productos;
    private final StockSedeRepository stocks;
    private final IngresoMercaderiaRepository ingresos;
    private final MovimientoStockRepository movimientos;
    private final EmpleadoRepository empleados;

    public InventarioService(ProductoService productoService, ProveedorService proveedorService, SedeService sedeService,
                             ConfiguracionService configuracion, ProductoRepository productos, StockSedeRepository stocks,
                             IngresoMercaderiaRepository ingresos, MovimientoStockRepository movimientos,
                             EmpleadoRepository empleados) {
        this.productoService = productoService;
        this.proveedorService = proveedorService;
        this.sedeService = sedeService;
        this.configuracion = configuracion;
        this.productos = productos;
        this.stocks = stocks;
        this.ingresos = ingresos;
        this.movimientos = movimientos;
        this.empleados = empleados;
    }

    /** HU2.8: muestra cómo quedarían el stock, el costo promedio y el PVP sugerido, sin guardar nada. */
    @Transactional(readOnly = true)
    public SimulacionIngresoResponse simular(IngresoRequest d, EmpleadoAutenticado actor) {
        Producto producto = productoService.activo(d.productoId());
        Sede sede = sedeService.resolverSede(actor, d.sedeId());
        StockSede actual = stocks.findByProductoIdAndSedeId(producto.getId(), sede.getId()).orElse(null);
        int stock = actual == null ? 0 : actual.getStock();
        BigDecimal promedio = actual == null ? BigDecimal.ZERO : actual.getCostoPromedio();

        BigDecimal nuevoPromedio = ReglasInventario.nuevoCostoPromedio(stock, promedio, d.cantidad(), d.costoUnitario());
        BigDecimal precio = d.actualizarPrecio() && d.nuevoPrecioVenta() != null ? d.nuevoPrecioVenta() : producto.getPrecioVenta();
        return new SimulacionIngresoResponse(stock, promedio, stock + d.cantidad(), nuevoPromedio,
                pvpSugerido(nuevoPromedio, producto), producto.getPrecioVenta(),
                avisosBajoCosto(precio, producto.getPrecioMayorista(), nuevoPromedio, sede.getNombre()));
    }

    /** CU26: suma el stock de la sede, recalcula el costo promedio (D4) y registra el ingreso y el kardex. */
    @Transactional
    public IngresoRegistradoResponse registrarIngreso(IngresoRequest d, EmpleadoAutenticado actor) {
        Producto producto = productoService.activo(d.productoId());
        Sede sede = sedeService.resolverSede(actor, d.sedeId());
        Proveedor proveedor = proveedorService.activo(d.proveedorId());

        if (d.fechaIngreso().isAfter(LocalDate.now(LIMA))) { // PS2-7
            throw new NegocioException(HttpStatus.BAD_REQUEST, "La fecha del ingreso no puede ser futura");
        }

        StockSede stock = bloquearStock(producto.getId(), sede.getId());
        BigDecimal nuevoPromedio = ReglasInventario.nuevoCostoPromedio(
                stock.getStock(), stock.getCostoPromedio(), d.cantidad(), d.costoUnitario());
        stock.setStock(stock.getStock() + d.cantidad());
        stock.setCostoPromedio(nuevoPromedio);
        stocks.save(stock);

        IngresoMercaderia ingreso = new IngresoMercaderia();
        ingreso.setProducto(producto);
        ingreso.setSede(sede);
        ingreso.setProveedor(proveedor);
        ingreso.setCantidad(d.cantidad());
        ingreso.setCostoUnitario(d.costoUnitario());
        ingreso.setFechaIngreso(d.fechaIngreso());
        ingreso.setFechaVencimiento(d.fechaVencimiento());
        ingreso.setEmpleadoId(actor.id());
        ingreso = ingresos.save(ingreso);

        registrarMovimiento(producto.getId(), sede.getId(), MovimientoStock.Tipo.INGRESO, d.cantidad(),
                stock.getStock(), d.costoUnitario(), null, null, ingreso.getId(), actor);

        BigDecimal sugerido = pvpSugerido(nuevoPromedio, producto);

        // HU2.8: el Encargado decide si actualiza el precio de venta (RN02: solo él fija los precios).
        if (d.actualizarPrecio()) {
            if (d.nuevoPrecioVenta() == null) {
                throw new NegocioException(HttpStatus.BAD_REQUEST, "Ingrese el nuevo precio de venta");
            }
            if (producto.getPrecioMayorista() != null
                    && producto.getPrecioMayorista().compareTo(d.nuevoPrecioVenta()) >= 0) {
                throw new NegocioException(HttpStatus.BAD_REQUEST,
                        "El nuevo precio de venta debe ser mayor que el precio mayorista (S/ "
                                + producto.getPrecioMayorista() + "). Edite primero el producto.");
            }
            producto.setPrecioVenta(d.nuevoPrecioVenta());
            productos.save(producto);
        }

        // PS4-12: el ingreso se registra igual, pero se avisa si algún precio quedó por debajo del nuevo costo.
        return new IngresoRegistradoResponse("Ingreso registrado. Nuevo stock: " + stock.getStock(),
                IngresoResponse.de(ingreso), stock.getStock(), nuevoPromedio, sugerido, producto.getPrecioVenta(),
                avisosBajoCosto(producto.getPrecioVenta(), producto.getPrecioMayorista(), nuevoPromedio, sede.getNombre()));
    }

    /** C18: ajuste de inventario con motivo. El stock nunca queda bajo cero (RNF06). */
    @Transactional
    public MovimientoResponse ajustar(AjusteRequest d, EmpleadoAutenticado actor) {
        if (d.cantidad() == 0) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "La cantidad del ajuste no puede ser cero");
        }
        Producto producto = productoService.activo(d.productoId());
        Sede sede = sedeService.resolverSede(actor, d.sedeId());

        StockSede stock = bloquearStock(producto.getId(), sede.getId());
        int resultante = stock.getStock() + d.cantidad();
        if (resultante < 0) {
            throw new NegocioException(HttpStatus.BAD_REQUEST,
                    "El ajuste dejaría el stock en negativo (stock actual: " + stock.getStock() + ")");
        }
        stock.setStock(resultante);
        stocks.save(stock);

        // Un ajuste usa el costo promedio vigente y no lo cambia (modelo de datos, 3.2).
        MovimientoStock m = registrarMovimiento(producto.getId(), sede.getId(), MovimientoStock.Tipo.AJUSTE,
                d.cantidad(), resultante, stock.getCostoPromedio(), d.motivo(),
                d.observacion() == null || d.observacion().isBlank() ? null : d.observacion().trim(), null, actor);
        return MovimientoResponse.de(m);
    }

    /** HU2.10: kardex de un producto en una sede. */
    @Transactional(readOnly = true)
    public List<MovimientoResponse> kardex(Long productoId, Long sedeId, EmpleadoAutenticado actor) {
        Sede sede = sedeService.resolverSede(actor, sedeId);
        if (!productos.existsById(productoId)) {
            throw new NegocioException(HttpStatus.NOT_FOUND, "El producto no existe");
        }
        return movimientos.findByProductoIdAndSedeIdOrderByFechaDescIdDesc(productoId, sede.getId()).stream()
                .map(MovimientoResponse::de)
                .toList();
    }

    /** Historial de ingresos de la sede (CU26 post condición). */
    @Transactional(readOnly = true)
    public List<IngresoResponse> historialIngresos(Long sedeId, EmpleadoAutenticado actor) {
        Sede sede = sedeService.resolverSede(actor, sedeId);
        return ingresos.findTop100BySedeIdOrderByFechaRegistroDescIdDesc(sede.getId()).stream()
                .map(IngresoResponse::de)
                .toList();
    }

    // ---------- apoyo ----------

    /** Crea la fila de stock si falta (PS2-8) y la bloquea hasta el final de la transacción (RNF06). */
    private StockSede bloquearStock(Long productoId, Long sedeId) {
        stocks.crearSiNoExiste(productoId, sedeId);
        return stocks.bloquear(productoId, sedeId)
                .orElseThrow(() -> new IllegalStateException("No se pudo crear el stock de la sede"));
    }

    private List<String> avisosBajoCosto(BigDecimal precio, BigDecimal mayorista, BigDecimal costo, String sede) {
        BigDecimal igv = configuracion.decimal(ConfiguracionService.IGV_TASA, IGV_POR_DEFECTO);
        return ReglasInventario.avisosBajoCosto(precio, mayorista, costo, igv, sede);
    }

    private BigDecimal pvpSugerido(BigDecimal costo, Producto producto) {
        BigDecimal igv = configuracion.decimal(ConfiguracionService.IGV_TASA, IGV_POR_DEFECTO);
        return ReglasInventario.pvpSugerido(costo, producto.getMargenUtilidad(), igv);
    }

    /** Línea del kardex. También la usa el cobro (tipo VENTA). */
    MovimientoStock registrarMovimiento(Long productoId, Long sedeId, MovimientoStock.Tipo tipo, int cantidad,
                                                int resultante, BigDecimal costo, MovimientoStock.Motivo motivo,
                                                String observacion, Long referenciaId, EmpleadoAutenticado actor) {
        MovimientoStock m = new MovimientoStock();
        m.setProductoId(productoId);
        m.setSedeId(sedeId);
        m.setTipo(tipo);
        m.setCantidad(cantidad);
        m.setStockResultante(resultante);
        m.setCostoUnitario(costo);
        m.setMotivo(motivo);
        m.setObservacion(observacion);
        m.setReferenciaId(referenciaId);
        m.setEmpleado(empleados.getReferenceById(actor.id()));
        return movimientos.save(m);
    }
}
