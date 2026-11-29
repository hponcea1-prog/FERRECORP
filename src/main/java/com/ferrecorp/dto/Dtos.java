package com.ferrecorp.dto;

import com.ferrecorp.model.Empleado;
import com.ferrecorp.model.Rol;
import com.ferrecorp.model.Sede;
import jakarta.validation.constraints.*;

import java.time.LocalDateTime;

/** Objetos de entrada y salida de la API REST del Sprint 1. */
public final class Dtos {

    private Dtos() {
    }

    // ---------- Inicio de sesión (CU01) ----------

    public record LoginRequest(
            @NotBlank(message = "Ingrese su usuario") @Size(max = 50, message = "Usuario o contraseña incorrectos") String usuario,
            @NotBlank(message = "Ingrese su contraseña") @Size(max = 72, message = "Usuario o contraseña incorrectos") String password) {
    }

    public record LoginResponse(String token, EmpleadoResponse empleado, int minutosInactividad) {
    }

    // ---------- Empleados (CU17, CU18, CU19) ----------

    /** C35: el Encargado general confirma su contraseña y escribe la nueva del empleado. */
    public record CambioPasswordRequest(
            @NotBlank(message = "Ingrese su contraseña para confirmar")
            @Size(max = 72, message = "La contraseña admite como máximo 72 caracteres")
            String passwordEncargado,

            @NotBlank(message = "Ingrese la nueva contraseña")
            @Size(min = 8, max = 72, message = "La contraseña debe tener entre 8 y 72 caracteres")
            String nuevaPassword) {
    }

    public record RegistroEmpleadoRequest(
            @NotBlank(message = "Ingrese los nombres")
            @Size(max = 120, message = "Los nombres admiten como máximo 120 caracteres")
            String nombres,

            @NotBlank(message = "Ingrese el usuario")
            @Size(min = 3, max = 50, message = "El usuario debe tener entre 3 y 50 caracteres")
            @Pattern(regexp = "[A-Za-z0-9._-]+", message = "El usuario solo admite letras, números, punto, guion y guion bajo")
            String usuario,

            @NotBlank(message = "Ingrese la contraseña")
            @Size(min = 8, max = 72, message = "La contraseña debe tener entre 8 y 72 caracteres")
            String password,

            @NotNull(message = "Seleccione el rol")
            Rol rol,

            Long sedeId) {
    }

    public record EmpleadoResponse(Long id, String nombres, String usuario, Rol rol,
                                   Long sedeId, String sedeNombre, boolean activo,
                                   LocalDateTime fechaCreacion, LocalDateTime fechaBaja) {

        public static EmpleadoResponse de(Empleado e) {
            Sede s = e.getSede();
            return new EmpleadoResponse(e.getId(), e.getNombres(), e.getUsuario(), e.getRol(),
                    s == null ? null : s.getId(),
                    s == null ? "Todas las sedes" : s.getNombre(),
                    e.isActivo(), e.getFechaCreacion(), e.getFechaBaja());
        }
    }

    // ---------- Sedes (C09) ----------

    public record RegistroSedeRequest(
            @NotBlank(message = "Ingrese el nombre de la sede")
            @Size(max = 100, message = "El nombre admite como máximo 100 caracteres")
            String nombre,

            @NotBlank(message = "Ingrese la dirección")
            @Size(max = 200, message = "La dirección admite como máximo 200 caracteres")
            String direccion,

            @NotBlank(message = "Ingrese el código de establecimiento")
            @Pattern(regexp = "\\d{4}", message = "El código de establecimiento debe tener 4 dígitos (ej. 0000)")
            String codigoEstablecimiento) {
    }

    public record SedeResponse(Long id, String nombre, String direccion,
                               String codigoEstablecimiento, boolean activo) {

        public static SedeResponse de(Sede s) {
            return new SedeResponse(s.getId(), s.getNombre(), s.getDireccion(),
                    s.getCodigoEstablecimiento(), s.isActivo());
        }
    }

    // ---------- Respuesta genérica ----------

    /** {@code codigo} es opcional; permite a la pantalla reaccionar a un caso concreto (ej. NOMBRE_SIMILAR). */
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    public record MensajeResponse(String mensaje, String codigo) {

        public MensajeResponse(String mensaje) {
            this(mensaje, null);
        }
    }
}
