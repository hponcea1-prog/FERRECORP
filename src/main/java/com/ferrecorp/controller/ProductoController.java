package com.ferrecorp.controller;

import com.ferrecorp.dto.InventarioDtos.ProductoRequest;
import com.ferrecorp.dto.InventarioDtos.ProductoResponse;
import com.ferrecorp.security.EmpleadoAutenticado;
import com.ferrecorp.service.ProductoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Productos del inventario, solo para el Encargado (CU11–CU14, RNF05). */
@RestController
@RequestMapping("/api/productos")
public class ProductoController {

    private final ProductoService servicio;

    public ProductoController(ProductoService servicio) {
        this.servicio = servicio;
    }

    /** CU12: listar, buscar por nombre o código y filtrar stock bajo. */
    @GetMapping
    public List<ProductoResponse> listar(@RequestParam(required = false) String texto,
                                         @RequestParam(required = false) Long sedeId,
                                         @RequestParam(defaultValue = "false") boolean soloStockBajo,
                                         @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.listar(texto, sedeId, soloStockBajo, actual);
    }

    /** CU11. Con {@code confirmarSimilar=true} se registra aunque el nombre se parezca a otro (CU11 4.1). */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProductoResponse registrar(@Valid @RequestBody ProductoRequest datos,
                                      @RequestParam(defaultValue = "false") boolean confirmarSimilar,
                                      @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.registrar(datos, confirmarSimilar, actual);
    }

    /** CU13. */
    @PutMapping("/{id}")
    public ProductoResponse editar(@PathVariable Long id, @Valid @RequestBody ProductoRequest datos,
                                   @RequestParam(defaultValue = "false") boolean confirmarSimilar,
                                   @RequestParam(defaultValue = "false") boolean confirmarPrecioBajoCosto) {
        // PS4-12: con confirmarPrecioBajoCosto=true se guarda aunque el precio quede bajo el costo.
        return servicio.editar(id, datos, confirmarSimilar, confirmarPrecioBajoCosto);
    }

    /** CU14. La confirmación (paso 2) la pide la pantalla. */
    @PatchMapping("/{id}/baja")
    public ProductoResponse darDeBaja(@PathVariable Long id, @AuthenticationPrincipal EmpleadoAutenticado actual) {
        return servicio.darDeBaja(id, actual);
    }
}
