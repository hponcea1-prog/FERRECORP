package com.ferrecorp.service;

import com.ferrecorp.dto.InventarioDtos.ProveedorRequest;
import com.ferrecorp.dto.InventarioDtos.ProveedorResponse;
import com.ferrecorp.model.Proveedor;
import com.ferrecorp.repository.ProveedorRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Proveedores de mercadería (RF09, P2). Son comunes a todas las sedes (PS2-5). */
@Service
public class ProveedorService {

    private final ProveedorRepository proveedores;

    public ProveedorService(ProveedorRepository proveedores) {
        this.proveedores = proveedores;
    }

    @Transactional(readOnly = true)
    public List<ProveedorResponse> listar() {
        return proveedores.findAllByOrderByActivoDescNombreAsc().stream().map(ProveedorResponse::de).toList();
    }

    @Transactional
    public ProveedorResponse registrar(ProveedorRequest datos) {
        String ruc = vacioANull(datos.ruc());
        if (ruc != null && proveedores.existsByRuc(ruc)) {
            throw new NegocioException(HttpStatus.CONFLICT, "Ya existe un proveedor con ese RUC");
        }
        Proveedor p = new Proveedor();
        p.setNombre(datos.nombre().trim());
        p.setRuc(ruc);
        p.setTelefono(vacioANull(datos.telefono()));
        p.setActivo(true);
        return ProveedorResponse.de(proveedores.save(p));
    }

    /** Baja lógica: el proveedor deja de ofrecerse en los ingresos, pero su historial se conserva. */
    @Transactional
    public ProveedorResponse darDeBaja(Long id) {
        Proveedor p = proveedores.findById(id)
                .filter(Proveedor::isActivo)
                .orElseThrow(() -> new NegocioException(HttpStatus.NOT_FOUND, "El proveedor no existe o ya fue dado de baja"));
        p.setActivo(false);
        return ProveedorResponse.de(proveedores.save(p));
    }

    Proveedor activo(Long id) {
        return proveedores.findById(id)
                .filter(Proveedor::isActivo)
                .orElseThrow(() -> new NegocioException(HttpStatus.BAD_REQUEST, "El proveedor no existe o está dado de baja"));
    }

    private static String vacioANull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
