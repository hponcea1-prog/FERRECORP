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

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(EmpleadoService.class);

    static final String USUARIO_EXISTE = "El usuario ya existe";
    static final String BAJA_PROPIA = "No puede dar de baja su propia cuenta";
    static final String SEDE_OBLIGATORIA = "Seleccione la sede del empleado";
    static final String SOLO_SU_SEDE = "Solo puede administrar empleados de su sede";
    static final String SOLO_GENERAL = "Solo el Encargado general puede cambiar contraseñas";
    static final String CONFIRMACION_INCORRECTA = "Su contraseña no es correcta";

    private final EmpleadoRepository empleados;
    private final SedeRepository sedes;
    private final PasswordEncoder passwordEncoder;
    private final com.ferrecorp.security.ProteccionLogin proteccion;
    private final com.ferrecorp.security.SesionesActivas sesiones;

    public EmpleadoService(EmpleadoRepository empleados, SedeRepository sedes, PasswordEncoder passwordEncoder,
                           com.ferrecorp.security.ProteccionLogin proteccion,
                           com.ferrecorp.security.SesionesActivas sesiones) {
        this.empleados = empleados;
        this.sedes = sedes;
        this.passwordEncoder = passwordEncoder;
        this.proteccion = proteccion;
        this.sesiones = sesiones;
    }

    /**
     * C35: el Encargado general cambia la contraseña de un empleado activo, confirmando antes la suya.
     * Las contraseñas no se pueden «ver»: se guardan con bcrypt, que no se puede revertir (informe, Seguridad).
     * Los fallos de confirmación cuentan para el bloqueo por intentos (C29), y el empleado sale de su sesión (C31).
     */
    @Transactional
    public EmpleadoResponse cambiarPassword(Long empleadoId, String passwordEncargado, String nuevaPassword,
                                            EmpleadoAutenticado encargado, String ip) {
        if (!encargado.esGeneral()) {
            throw new NegocioException(HttpStatus.FORBIDDEN, SOLO_GENERAL);
        }
        long minutos = proteccion.minutosBloqueado(encargado.usuario(), ip);
        if (minutos > 0) {
            throw new NegocioException(HttpStatus.TOO_MANY_REQUESTS,
                    String.format("Demasiados intentos fallidos. Espere %d minuto(s)", minutos));
        }
        Empleado yo = empleados.findById(encargado.id())
                .orElseThrow(() -> new NegocioException(HttpStatus.FORBIDDEN, SOLO_GENERAL));
        if (!passwordEncoder.matches(passwordEncargado, yo.getPasswordHash())) {
            proteccion.registrarFallo(encargado.usuario(), ip);
            throw new NegocioException(HttpStatus.BAD_REQUEST, CONFIRMACION_INCORRECTA);
        }
        proteccion.registrarExito(encargado.usuario());

        Empleado empleado = empleados.findById(empleadoId)
                .orElseThrow(() -> new NegocioException(HttpStatus.NOT_FOUND, "Empleado no encontrado"));
        if (!empleado.isActivo()) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "El empleado está dado de baja");
        }
        empleado.setPasswordHash(passwordEncoder.encode(nuevaPassword)); // RNF03: bcrypt
        Empleado guardado = empleados.save(empleado);
        if (!empleadoId.equals(encargado.id())) {
            sesiones.cerrarDe(empleadoId); // con la contraseña nueva tiene que volver a entrar
        }
        log.info("Contraseña del empleado {} cambiada por el Encargado general {}", empleadoId, encargado.id());
        return EmpleadoResponse.de(guardado);
    }

    /** CU17: registra un empleado activo con su rol y su contraseña cifrada. */
    @Transactional
    public EmpleadoResponse registrar(RegistroEmpleadoRequest datos, EmpleadoAutenticado encargado) {
        String usuario = datos.usuario().trim();

        // CU17 flujo 4.1
        if (empleados.existsByUsuario(usuario)) {
            throw new NegocioException(HttpStatus.CONFLICT, USUARIO_EXISTE);
        }

        // C37: todo empleado nuevo tiene sede, también los Encargados. El único Encargado general (sin sede, T3)
        // es el que crea el sistema al instalarse (InicializadorEncargado); desde la pantalla no se crean otros.
        if (datos.sedeId() == null) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, SEDE_OBLIGATORIA);
        }
        Sede sede = sedes.findById(datos.sedeId())
                .filter(Sede::isActivo)
                .orElseThrow(() -> new NegocioException(HttpStatus.BAD_REQUEST, "La sede seleccionada no existe o está inactiva"));

        // Un Encargado de sede solo registra empleados de su propia sede.
        if (!encargado.esGeneral() && !Objects.equals(sede.getId(), encargado.sedeId())) {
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
