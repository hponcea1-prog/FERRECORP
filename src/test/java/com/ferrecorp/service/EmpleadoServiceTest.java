package com.ferrecorp.service;

import com.ferrecorp.dto.Dtos.EmpleadoResponse;
import com.ferrecorp.dto.Dtos.RegistroEmpleadoRequest;
import com.ferrecorp.model.Empleado;
import com.ferrecorp.model.Rol;
import com.ferrecorp.model.Sede;
import com.ferrecorp.repository.EmpleadoRepository;
import com.ferrecorp.repository.SedeRepository;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Reglas de CU17 (registrar) y CU19 (dar de baja). */
@ExtendWith(MockitoExtension.class)
class EmpleadoServiceTest {

    @Mock EmpleadoRepository empleados;
    @Mock SedeRepository sedes;

    PasswordEncoder encoder = new BCryptPasswordEncoder(4); // costo bajo solo para que la prueba sea rápida
    EmpleadoService servicio;

    final EmpleadoAutenticado general = new EmpleadoAutenticado(1L, "admin", Rol.ENCARGADO, null);
    final EmpleadoAutenticado deSede1 = new EmpleadoAutenticado(2L, "enc1", Rol.ENCARGADO, 10L);

    @BeforeEach
    void preparar() {
        servicio = new EmpleadoService(empleados, sedes, encoder);
    }

    private static Sede sede(long id) {
        Sede s = new Sede();
        s.setId(id);
        s.setNombre("Sede " + id);
        s.setActivo(true);
        return s;
    }

    @Test
    void noPermiteRepetirElUsuario() {
        when(empleados.existsByUsuario("jperez")).thenReturn(true);
        var datos = new RegistroEmpleadoRequest("Juan Pérez", "jperez", "clave1234", Rol.VENDEDOR, 10L);

        assertThatThrownBy(() -> servicio.registrar(datos, general))
                .isInstanceOf(NegocioException.class)
                .hasMessage("El usuario ya existe");
        verify(empleados, never()).save(any());
    }

    @Test
    void guardaLaContrasenaCifradaConBcryptYElEmpleadoQuedaActivo() {
        when(empleados.existsByUsuario("jperez")).thenReturn(false);
        when(sedes.findById(10L)).thenReturn(Optional.of(sede(10)));
        when(empleados.save(any())).thenAnswer(inv -> inv.getArgument(0));

        EmpleadoResponse r = servicio.registrar(
                new RegistroEmpleadoRequest(" Juan Pérez ", " jperez ", "clave1234", Rol.CAJERO, 10L), general);

        ArgumentCaptor<Empleado> captor = ArgumentCaptor.forClass(Empleado.class);
        verify(empleados).save(captor.capture());
        Empleado guardado = captor.getValue();
        assertThat(guardado.getPasswordHash()).isNotEqualTo("clave1234").startsWith("$2");
        assertThat(encoder.matches("clave1234", guardado.getPasswordHash())).isTrue();
        assertThat(guardado.isActivo()).isTrue();
        assertThat(guardado.getCreadoPor()).isEqualTo(1L);
        assertThat(r.usuario()).isEqualTo("jperez");
        assertThat(r.nombres()).isEqualTo("Juan Pérez");
    }

    @Test
    void vendedorYCajeroNecesitanSede() {
        when(empleados.existsByUsuario("ana")).thenReturn(false);
        var datos = new RegistroEmpleadoRequest("Ana", "ana", "clave1234", Rol.VENDEDOR, null);

        assertThatThrownBy(() -> servicio.registrar(datos, general))
                .hasMessage("Seleccione la sede del empleado");
    }

    @Test
    void encargadoDeSedeNoRegistraEnOtraSede() {
        when(empleados.existsByUsuario("ana")).thenReturn(false);
        when(sedes.findById(20L)).thenReturn(Optional.of(sede(20)));
        var datos = new RegistroEmpleadoRequest("Ana", "ana", "clave1234", Rol.CAJERO, 20L);

        assertThatThrownBy(() -> servicio.registrar(datos, deSede1))
                .isInstanceOfSatisfying(NegocioException.class,
                        e -> assertThat(e.getEstado()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void noPermiteDarseDeBajaASiMismo() {
        assertThatThrownBy(() -> servicio.darDeBaja(1L, general))
                .isInstanceOf(NegocioException.class)
                .hasMessage("No puede dar de baja su propia cuenta");
        verify(empleados, never()).save(any());
    }

    @Test
    void laBajaEsLogicaYRegistraQuienLaHizo() {
        Empleado e = new Empleado();
        e.setId(5L);
        e.setNombres("Luis");
        e.setUsuario("luis");
        e.setRol(Rol.VENDEDOR);
        e.setSede(sede(10));
        e.setActivo(true);
        when(empleados.findById(5L)).thenReturn(Optional.of(e));
        when(empleados.save(any())).thenAnswer(inv -> inv.getArgument(0));

        EmpleadoResponse r = servicio.darDeBaja(5L, general);

        assertThat(r.activo()).isFalse();
        assertThat(e.getBajaPor()).isEqualTo(1L);
        assertThat(e.getFechaBaja()).isNotNull();
        verify(empleados, never()).delete(any());
    }
}
