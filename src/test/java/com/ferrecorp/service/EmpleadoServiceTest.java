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

    @Mock com.ferrecorp.security.SesionesActivas sesiones;
    com.ferrecorp.security.ProteccionLogin proteccion;

    @BeforeEach
    void preparar() {
        proteccion = new com.ferrecorp.security.ProteccionLogin(5, 20, 15);
        servicio = new EmpleadoService(empleados, sedes, encoder, proteccion, sesiones);
    }

    // ---------- C35: cambiar contraseña ----------

    private Empleado conClave(long id, String clave, boolean activo) {
        Empleado e = new Empleado();
        e.setId(id);
        e.setNombres("Empleado " + id);
        e.setUsuario("u" + id);
        e.setRol(Rol.CAJERO);
        e.setActivo(activo);
        e.setPasswordHash(encoder.encode(clave));
        return e;
    }

    @Test
    void elGeneralCambiaLaContrasenaConfirmandoLaSuyaYElEmpleadoSaleDeSuSesion() {
        Empleado yo = conClave(1L, "claveDelDueno", true);
        Empleado cajero = conClave(7L, "vieja1234", true);
        when(empleados.findById(1L)).thenReturn(Optional.of(yo));
        when(empleados.findById(7L)).thenReturn(Optional.of(cajero));
        when(empleados.save(any())).thenAnswer(inv -> inv.getArgument(0));

        servicio.cambiarPassword(7L, "claveDelDueno", "nueva12345", general, "1.1.1.1");

        assertThat(encoder.matches("nueva12345", cajero.getPasswordHash())).isTrue();   // bcrypt (RNF03)
        assertThat(cajero.getPasswordHash()).doesNotContain("nueva12345");
        verify(sesiones).cerrarDe(7L);                                                // C31: vuelve a entrar
    }

    @Test
    void conLaConfirmacionErradaNoCambiaNadaYCuentaComoIntentoFallido() {
        Empleado yo = conClave(1L, "claveDelDueno", true);
        when(empleados.findById(1L)).thenReturn(Optional.of(yo));

        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> servicio.cambiarPassword(7L, "mala", "nueva12345", general, "1.1.1.1"))
                    .hasMessage("Su contraseña no es correcta");
        }
        // Al 6.º intento ya está bloqueado, aunque acierte (C29).
        assertThatThrownBy(() -> servicio.cambiarPassword(7L, "claveDelDueno", "nueva12345", general, "1.1.1.1"))
                .isInstanceOfSatisfying(NegocioException.class,
                        e -> assertThat(e.getEstado()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
        verify(empleados, never()).save(any());
        verify(sesiones, never()).cerrarDe(any());
    }

    @Test
    void soloElEncargadoGeneralCambiaContrasenas() {
        assertThatThrownBy(() -> servicio.cambiarPassword(7L, "x", "nueva12345", deSede1, "1.1.1.1"))
                .isInstanceOfSatisfying(NegocioException.class, e -> {
                    assertThat(e.getEstado()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getMessage()).isEqualTo("Solo el Encargado general puede cambiar contraseñas");
                });
    }

    @Test
    void noSeCambiaLaDeUnEmpleadoDeBajaYLaPropiaNoCierraLaSesion() {
        Empleado yo = conClave(1L, "claveDelDueno", true);
        when(empleados.findById(1L)).thenReturn(Optional.of(yo));
        when(empleados.findById(8L)).thenReturn(Optional.of(conClave(8L, "x2345678", false)));
        assertThatThrownBy(() -> servicio.cambiarPassword(8L, "claveDelDueno", "nueva12345", general, "1.1.1.1"))
                .hasMessage("El empleado está dado de baja");

        when(empleados.save(any())).thenAnswer(inv -> inv.getArgument(0));
        servicio.cambiarPassword(1L, "claveDelDueno", "otraClave99", general, "1.1.1.1");
        assertThat(encoder.matches("otraClave99", yo.getPasswordHash())).isTrue();
        verify(sesiones, never()).cerrarDe(any());                                      // sigue trabajando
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
    void noSeRegistraOtroEncargadoGeneral() { // C37: un Encargado sin sede sería otro general
        when(empleados.existsByUsuario("otro")).thenReturn(false);
        var datos = new RegistroEmpleadoRequest("Otro Jefe", "otro", "clave1234", Rol.ENCARGADO, null);

        assertThatThrownBy(() -> servicio.registrar(datos, general))
                .hasMessage("Seleccione la sede del empleado");
        verify(empleados, never()).save(any());
    }

    @Test
    void elGeneralSiRegistraEncargadosDeSede() { // C37
        when(empleados.existsByUsuario("jefe1")).thenReturn(false);
        when(sedes.findById(10L)).thenReturn(Optional.of(sede(10)));
        when(empleados.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var r = servicio.registrar(new RegistroEmpleadoRequest("Jefe Sede", "jefe1", "clave1234", Rol.ENCARGADO, 10L), general);
        assertThat(r.rol()).isEqualTo(Rol.ENCARGADO);
        assertThat(r.sedeId()).isEqualTo(10L);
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
