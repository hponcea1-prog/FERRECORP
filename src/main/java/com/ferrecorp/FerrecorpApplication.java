package com.ferrecorp;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;

/**
 * Punto de entrada del Sistema Punto de Venta de la ferretería FERRECORP.
 * Se excluye el usuario en memoria de Spring Security: los empleados se validan contra la base (RF01).
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@org.springframework.scheduling.annotation.EnableScheduling // PS5-7: reintento de comprobantes pendientes
public class FerrecorpApplication {

    public static void main(String[] args) {
        SpringApplication.run(FerrecorpApplication.class, args);
    }
}
