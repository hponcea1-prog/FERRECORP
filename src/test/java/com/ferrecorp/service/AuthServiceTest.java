package com.ferrecorp.service;

import com.ferrecorp.model.Empleado;
import com.ferrecorp.model.Rol;
import com.ferrecorp.repository.EmpleadoRepository;
import com.ferrecorp.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/** Reglas de CU01 (iniciar sesión). */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock EmpleadoRepository empleados;
    @Mock ConfiguracionService configuracion;

    PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    AuthService servicio;

    @BeforeEach
    void preparar() {
        servicio = new AuthService(empleados, encoder, new JwtService("", configuracion));
    }

    private Empleado empleado(boolean activo) {
        Empleado e = new Empleado();
        e.setId(7L);
        e.setNombres("Rosa");
        e.setUsuario("rosa");
        e.setPasswordHash(encoder.encode("clave1234"));
        e.setRol(Rol.CAJERO);
        e.setActivo(activo);
        return e;
    }

    @Test
    void usuarioInexistente() {
        when(empleados.findByUsuario("nadie")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> servicio.iniciarSesion("nadie", "x"))
                .hasMessage("Usuario o contraseña incorrectos");
    }

    @Test
    void contrasenaIncorrecta() {
        when(empleados.findByUsuario("rosa")).thenReturn(Optional.of(empleado(true)));
        assertThatThrownBy(() -> servicio.iniciarSesion("rosa", "otra"))
                .isInstanceOfSatisfying(NegocioException.class, e -> {
                    assertThat(e.getMessage()).isEqualTo("Usuario o contraseña incorrectos");
                    assertThat(e.getEstado()).isEqualTo(HttpStatus.UNAUTHORIZED);
                });
    }

    @Test
    void cuentaDadaDeBaja() {
        when(empleados.findByUsuario("rosa")).thenReturn(Optional.of(empleado(false)));
        assertThatThrownBy(() -> servicio.iniciarSesion("rosa", "clave1234"))
                .hasMessage("Cuenta desactivada");
    }

    @Test
    void credencialesCorrectasDevuelvenTokenYRol() {
        when(empleados.findByUsuario("rosa")).thenReturn(Optional.of(empleado(true)));
        when(configuracion.entero(ConfiguracionService.SESION_INACTIVIDAD_MINUTOS, 5)).thenReturn(5);

        var r = servicio.iniciarSesion("rosa", "clave1234");

        assertThat(r.token()).isNotBlank();
        assertThat(r.empleado().rol()).isEqualTo(Rol.CAJERO);
        assertThat(r.minutosInactividad()).isEqualTo(5);
    }
}
