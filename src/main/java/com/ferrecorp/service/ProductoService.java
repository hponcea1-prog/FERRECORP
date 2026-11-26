package com.ferrecorp.service;

import com.ferrecorp.dto.InventarioDtos.ProductoRequest;
import com.ferrecorp.dto.InventarioDtos.ProductoResponse;
import com.ferrecorp.model.Producto;
import com.ferrecorp.model.Sede;
import com.ferrecorp.model.StockSede;
import com.ferrecorp.repository.ProductoRepository;
import com.ferrecorp.repository.StockSedeRepository;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Catálogo de productos (RF04–RF08, CU11–CU14, D5, C11). */
@Service
public class ProductoService {

    public static final String CODIGO_NOMBRE_SIMILAR = "NOMBRE_SIMILAR";
    public static final String CODIGO_PRECIO_BAJO_COSTO = "PRECIO_BAJO_COSTO";
    private static final BigDecimal IGV_POR_DEFECTO = new BigDecimal("0.18");

    private final ProductoRepository productos;
    private final StockSedeRepository stocks;
    private final SedeService sedeService;
    private final com.ferrecorp.repository.SedeRepository sedes;
    private final ConfiguracionService configuracion;

    public ProductoService(ProductoRepository productos, StockSedeRepository stocks, SedeService sedeService,
                           com.ferrecorp.repository.SedeRepository sedes, ConfiguracionService configuracion) {
        this.productos = productos;
        this.stocks = stocks;
        this.sedeService = sedeService;
        this.sedes = sedes;
        this.configuracion = configuracion;
    }

    /** CU11: registra un producto activo con código automático y stock 0 (D5, C12). */
    @Transactional
    public ProductoResponse registrar(ProductoRequest datos, boolean confirmarSimilar, EmpleadoAutenticado encargado) {
        validarPrecios(datos);
        if (!confirmarSimilar) {
            avisarSiHaySimilares(datos.nombre(), null); // CU11 4.1
        }

        Producto p = new Producto();
        p.setCodigo(String.format("P%04d", productos.maximoCorrelativo() + 1));
        copiar(datos, p);
        p.setActivo(true);
        p.setCreadoPor(encargado.id());
        return ProductoResponse.de(productos.saveAndFlush(p));
    }

    /** CU13: edita los datos del producto. El código y el stock no se editan (D5, C18). */
    @Transactional
    public ProductoResponse editar(Long id, ProductoRequest datos, boolean confirmarSimilar, boolean confirmarPrecioBajoCosto) {
        Producto p = activo(id);
        validarPrecios(datos);
        if (!confirmarSimilar && !ReglasInventario.normalizar(p.getNombre()).equals(ReglasInventario.normalizar(datos.nombre()))) {
            avisarSiHaySimilares(datos.nombre(), id);
        }
        if (!confirmarPrecioBajoCosto) {
            avisarSiQuedaBajoCosto(id, datos.precioVenta(), datos.precioMayorista());
        }
        copiar(datos, p);
        return ProductoResponse.de(productos.save(p));
    }

    /** CU14: baja lógica. El producto deja de aparecer en el listado y en las búsquedas. */
    @Transactional
    public ProductoResponse darDeBaja(Long id, EmpleadoAutenticado encargado) {
        Producto p = activo(id);
        p.darDeBaja(encargado.id());
        return ProductoResponse.de(productos.save(p));
    }

    /** CU12: lista los productos activos con el stock de la sede, la alerta de stock bajo y el filtro. */
    @Transactional(readOnly = true)
    public List<ProductoResponse> listar(String texto, Long sedeId, boolean soloStockBajo, EmpleadoAutenticado actor) {
        Sede sede = sedeService.resolverSede(actor, sedeId);
        String filtro = (texto == null || texto.isBlank()) ? null : texto.trim();
        Map<Long, StockSede> stockPorProducto = stocks.findBySedeId(sede.getId()).stream()
                .collect(Collectors.toMap(StockSede::getProductoId, Function.identity()));

        return productos.buscarActivos(filtro).stream()
                .map(p -> {
                    StockSede s = stockPorProducto.get(p.getId());
                    // PS2-8: sin fila de stock todavía → 0.
                    return ProductoResponse.de(p, s == null ? 0 : s.getStock(),
                            s == null ? BigDecimal.ZERO : s.getCostoPromedio());
                })
                .filter(r -> !soloStockBajo || r.stockBajo())
                .toList();
    }

    Producto activo(Long id) {
        return productos.findById(id)
                .filter(Producto::isActivo)
                .orElseThrow(() -> new NegocioException(HttpStatus.NOT_FOUND, "El producto no existe o fue dado de baja"));
    }

    /** PS2-4 y PS2-1: reglas de precios que la base también exige con CHECK. */
    private static void validarPrecios(ProductoRequest d) {
        boolean hayPrecioMay = d.precioMayorista() != null;
        boolean hayCantMay = d.cantidadMinMayorista() != null;
        if (hayPrecioMay != hayCantMay) {
            throw new NegocioException(HttpStatus.BAD_REQUEST,
                    "Ingrese el precio mayorista y la cantidad mínima juntos, o deje ambos vacíos");
        }
        if (hayPrecioMay) {
            if (d.precioVenta() == null) {
                throw new NegocioException(HttpStatus.BAD_REQUEST,
                        "Para usar precio mayorista, primero fije el precio de venta");
            }
            if (d.precioMayorista().compareTo(d.precioVenta()) >= 0) {
                throw new NegocioException(HttpStatus.BAD_REQUEST,
                        "El precio mayorista debe ser menor que el precio de venta");
            }
        }
    }

    /** RF07: lanza una advertencia con los nombres parecidos; la pantalla permite confirmar o cancelar. */
    private void avisarSiHaySimilares(String nombre, Long excluirId) {
        List<String> similares = productos.findByActivoTrue().stream()
                .filter(p -> !Objects.equals(p.getId(), excluirId))
                .filter(p -> ReglasInventario.nombresSimilares(nombre, p.getNombre()))
                .map(p -> p.getCodigo() + " " + p.getNombre())
                .limit(5)
                .toList();
        if (!similares.isEmpty()) {
            throw new NegocioException(HttpStatus.CONFLICT,
                    "Ya existe un producto con nombre idéntico o similar: " + String.join(", ", similares),
                    CODIGO_NOMBRE_SIMILAR);
        }
    }

    /**
     * PS4-12: avisa (sin bloquear) si el precio de venta o el mayorista, sin IGV, queda por debajo del costo
     * promedio de alguna sede. La pantalla permite confirmar y guardar igual.
     */
    private void avisarSiQuedaBajoCosto(Long productoId, BigDecimal precioVenta, BigDecimal precioMayorista) {
        BigDecimal igv = configuracion.decimal(ConfiguracionService.IGV_TASA, IGV_POR_DEFECTO);
        List<String> avisos = stocks.findByProductoId(productoId).stream()
                .flatMap(s -> ReglasInventario.avisosBajoCosto(precioVenta, precioMayorista, s.getCostoPromedio(), igv,
                        sedes.findById(s.getSedeId()).map(Sede::getNombre).orElse("la sede " + s.getSedeId())).stream())
                .toList();
        if (!avisos.isEmpty()) {
            throw new NegocioException(HttpStatus.CONFLICT, String.join(". ", avisos) + ". Se vendería con pérdida",
                    CODIGO_PRECIO_BAJO_COSTO);
        }
    }

    private static void copiar(ProductoRequest d, Producto p) {
        p.setNombre(d.nombre().trim());
        p.setDescripcion(d.descripcion() == null || d.descripcion().isBlank() ? null : d.descripcion().trim());
        p.setMargenUtilidad(d.margenUtilidad());
        p.setPrecioVenta(d.precioVenta());
        p.setPrecioMayorista(d.precioMayorista());
        p.setCantidadMinMayorista(d.cantidadMinMayorista());
        p.setStockMinimo(d.stockMinimo());
    }
}
