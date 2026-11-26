package com.ferrecorp.service;

import com.ferrecorp.dto.Dtos.EmpleadoResponse;
import com.ferrecorp.dto.Dtos.RegistroEmpleadoRequest;
import com.ferrecorp.model.Empleado;
import com.ferrecorp.model.Rol;
import com.ferrecorp.model.Sede;
import com.ferrecorp.repository.EmpleadoRepository;
import com.ferrecorp.repository.SedeRepository;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

/** Registro, listado y baja de empleados (RF35–RF37, CU17–CU19). */
@Service
public class EmpleadoService {

    static final String USUARIO_EXISTE = "El usuario ya existe";
    static final String BAJA_PROPIA = "No puede dar de baja su propia cuenta";
    static final String SEDE_OBLIGATORIA = "Seleccione la sede del empleado";
    static final String SOLO_SU_SEDE = "Solo puede administrar empleados de su sede";

    private final EmpleadoRepository empleados;
    private final SedeRepository sedes;
    private final PasswordEncoder passwordEncoder;

    public EmpleadoService(EmpleadoRepository empleados, SedeRepository sedes, PasswordEncoder passwordEncoder) {
        this.empleados = empleados;
        this.sedes = sedes;
        this.passwordEncoder = passwordEncoder;
    }

    /** CU17: registra un empleado activo con su rol y su contraseña cifrada. */
    @Transactional
    public EmpleadoResponse registrar(RegistroEmpleadoRequest datos, EmpleadoAutenticado encargado) {
        String usuario = datos.usuario().trim();

        // CU17 flujo 4.1
        if (empleados.existsByUsuario(usuario)) {
            throw new NegocioException(HttpStatus.CONFLICT, USUARIO_EXISTE);
        }

        // Vendedores y Cajeros siempre tienen sede; solo un Encargado puede ser de todas las sedes (T3).
        Sede sede = null;
        if (datos.sedeId() != null) {
            sede = sedes.findById(datos.sedeId())
                    .filter(Sede::isActivo)
                    .orElseThrow(() -> new NegocioException(HttpStatus.BAD_REQUEST, "La sede seleccionada no existe o está inactiva"));
        } else if (datos.rol() != Rol.ENCARGADO) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, SEDE_OBLIGATORIA);
        }

        // Un Encargado de sede solo registra empleados de su propia sede.
        if (!encargado.esGeneral() && (sede == null || !Objects.equals(sede.getId(), encargado.sedeId()))) {
            throw new NegocioException(HttpStatus.FORBIDDEN, SOLO_SU_SEDE);
        }

        Empleado nuevo = new Empleado();
        nuevo.setNombres(datos.nombres().trim());
        nuevo.setUsuario(usuario);
        nuevo.setPasswordHash(passwordEncoder.encode(datos.password())); // RNF03: bcrypt
        nuevo.setRol(datos.rol());
        nuevo.setSede(sede);
        nuevo.setActivo(true);
        nuevo.setCreadoPor(encargado.id());
        return EmpleadoResponse.de(empleados.save(nuevo));
    }

    /** CU18: lista los empleados y permite buscar por nombre. */
    @Transactional(readOnly = true)
    public List<EmpleadoResponse> listar(String nombre, EmpleadoAutenticado encargado) {
        String filtro = (nombre == null || nombre.isBlank()) ? null : nombre.trim();
        return empleados.buscar(filtro, encargado.sedeId()).stream()
                .map(EmpleadoResponse::de)
                .toList();
    }

    /** CU19: da de baja (lógica) a un empleado. No permite la baja de la propia cuenta. */
    @Transactional
    public EmpleadoResponse darDeBaja(Long empleadoId, EmpleadoAutenticado encargado) {
        // CU19 flujo 2.1
        if (Objects.equals(empleadoId, encargado.id())) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, BAJA_PROPIA);
        }

        Empleado empleado = empleados.findById(empleadoId)
                .orElseThrow(() -> new NegocioException(HttpStatus.NOT_FOUND, "Empleado no encontrado"));

        if (!encargado.esGeneral()
                && (empleado.getSede() == null || !Objects.equals(empleado.getSede().getId(), encargado.sedeId()))) {
            throw new NegocioException(HttpStatus.FORBIDDEN, SOLO_SU_SEDE);
        }

        // Pre condición de CU19: el empleado debe estar activo.
        if (!empleado.isActivo()) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "El empleado ya está dado de baja");
        }

        empleado.darDeBaja(encargado.id());
        return EmpleadoResponse.de(empleados.save(empleado));
    }
}
