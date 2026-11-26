package com.ferrecorp.service;

import com.ferrecorp.model.Empleado;
import com.ferrecorp.model.Rol;
import com.ferrecorp.repository.EmpleadoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * HU1.8 (T2): crea el primer Encargado al arrancar, solo si no hay ningún empleado.
 * El usuario y la contraseña vienen de las variables de entorno
 * FERRECORP_ADMIN_USER y FERRECORP_ADMIN_PASSWORD; nunca del código.
 */
@Component
public class InicializadorEncargado implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(InicializadorEncargado.class);

    private final EmpleadoRepository empleados;
    private final PasswordEncoder passwordEncoder;
    private final String usuario;
    private final String password;
    private final String nombres;

    public InicializadorEncargado(EmpleadoRepository empleados, PasswordEncoder passwordEncoder,
                                  @Value("${ferrecorp.admin.usuario:}") String usuario,
                                  @Value("${ferrecorp.admin.password:}") String password,
                                  @Value("${ferrecorp.admin.nombres:Encargado general}") String nombres) {
        this.empleados = empleados;
        this.passwordEncoder = passwordEncoder;
        this.usuario = usuario;
        this.password = password;
        this.nombres = nombres;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (empleados.count() > 0) {
            return;
        }
        if (usuario.isBlank() || password.isBlank()) {
            log.warn("No hay empleados registrados. Define FERRECORP_ADMIN_USER y FERRECORP_ADMIN_PASSWORD "
                    + "y reinicia el sistema para crear el primer Encargado.");
            return;
        }
        if (password.length() < 8) {
            log.warn("FERRECORP_ADMIN_PASSWORD debe tener al menos 8 caracteres. No se creó el primer Encargado.");
            return;
        }

        Empleado encargado = new Empleado();
        encargado.setNombres(nombres.trim());
        encargado.setUsuario(usuario.trim());
        encargado.setPasswordHash(passwordEncoder.encode(password));
        encargado.setRol(Rol.ENCARGADO);
        encargado.setSede(null);      // T3: administra todas las sedes
        encargado.setCreadoPor(null); // T2: nadie lo registró
        empleados.save(encargado);
        log.info("Primer Encargado creado con el usuario '{}'.", encargado.getUsuario());
    }
}
