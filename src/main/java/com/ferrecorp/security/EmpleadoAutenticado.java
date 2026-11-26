package com.ferrecorp.security;

import com.ferrecorp.model.Empleado;
import com.ferrecorp.model.Rol;

/**
 * Empleado que hizo la petición, tal como lo dejó el filtro JWT.
 * {@code sedeId == null} significa Encargado de todas las sedes (T3).
 */
public record EmpleadoAutenticado(Long id, String usuario, Rol rol, Long sedeId) {

    public static EmpleadoAutenticado de(Empleado e) {
        return new EmpleadoAutenticado(e.getId(), e.getUsuario(), e.getRol(),
                e.getSede() == null ? null : e.getSede().getId());
    }

    /** Un Encargado sin sede administra todas las sedes. */
    public boolean esGeneral() {
        return sedeId == null;
    }
}
