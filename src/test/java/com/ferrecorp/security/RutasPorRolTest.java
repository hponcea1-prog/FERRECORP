package com.ferrecorp.security;

import com.ferrecorp.controller.AuthController;
import com.ferrecorp.controller.EmpleadoController;
import com.ferrecorp.controller.SedeController;
import com.ferrecorp.model.Empleado;
import com.ferrecorp.model.Rol;
import com.ferrecorp.repository.EmpleadoRepository;
import com.ferrecorp.service.AuthService;
import com.ferrecorp.service.ConfiguracionService;
import com.ferrecorp.service.EmpleadoService;
import com.ferrecorp.service.SedeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** RF02/RNF05 (acceso por rol) y RF03/RNF04 (token obligatorio y renovado). */
@WebMvcTest(controllers = {AuthController.class, EmpleadoController.class, SedeController.class,
        com.ferrecorp.controller.ProductoController.class, com.ferrecorp.controller.ProveedorController.class,
        com.ferrecorp.controller.InventarioController.class, com.ferrecorp.controller.ClienteController.class,
        com.ferrecorp.controller.TicketController.class, com.ferrecorp.controller.CajaController.class,
        com.ferrecorp.controller.MiCajaController.class, com.ferrecorp.controller.CobroController.class,
        com.ferrecorp.controller.VentaController.class, com.ferrecorp.controller.DocumentoElectronicoController.class,
        com.ferrecorp.controller.FinanzasController.class, com.ferrecorp.controller.PadronController.class,
        com.ferrecorp.controller.YapeController.class, com.ferrecorp.controller.DashboardController.class})
@Import({SecurityConfig.class, JwtService.class})
class RutasPorRolTest {

    @Autowired MockMvc mvc;
    @Autowired JwtService jwt;

    @MockitoBean EmpleadoRepository empleados;
    @MockitoBean ConfiguracionService configuracion;
    @MockitoBean AuthService authService;
    @MockitoBean EmpleadoService empleadoService;
    @MockitoBean SedeService sedeService;
    @MockitoBean com.ferrecorp.service.ProductoService productoService;
    @MockitoBean com.ferrecorp.service.ProveedorService proveedorService;
    @MockitoBean com.ferrecorp.service.InventarioService inventarioService;
    @MockitoBean com.ferrecorp.service.ClienteService clienteService;
    @MockitoBean com.ferrecorp.service.TicketService ticketService;
    @MockitoBean com.ferrecorp.service.CajaService cajaService;
    @MockitoBean com.ferrecorp.service.SesionCajaService sesionCajaService;
    @MockitoBean com.ferrecorp.service.CobroService cobroService;
    @MockitoBean com.ferrecorp.service.VentaConsultaService ventaConsultaService;
    @MockitoBean com.ferrecorp.service.ConsultaDocumentoService consultaDocumentoService;
    @MockitoBean com.ferrecorp.service.AnulacionVentaService anulacionVentaService;
    @MockitoBean com.ferrecorp.service.FacturacionElectronicaService facturacionService;
    @MockitoBean com.ferrecorp.service.ComprobanteService comprobanteService;
    @MockitoBean com.ferrecorp.service.DocumentoElectronicoService documentoService;
    @MockitoBean com.ferrecorp.service.DevolucionService devolucionService;
    @MockitoBean com.ferrecorp.service.FinanzasService finanzasService;
    @MockitoBean com.ferrecorp.service.GastoService gastoService;
    @MockitoBean com.ferrecorp.service.ReporteMensualService reporteService;
    @MockitoBean com.ferrecorp.service.PadronService padronService;
    @MockitoBean com.ferrecorp.service.YapeService yapeService;
    @MockitoBean com.ferrecorp.service.DashboardService dashboardService;
    @MockitoBean SesionesActivas sesiones;

    @Test
    void unTokenDeOtraSesionResponde401() throws Exception { // C31
        String token = tokenDe(1, Rol.ENCARGADO, true);
        when(sesiones.usar(eq(1L), eq("s1"), any())).thenReturn(false); // la sesión ya no es la abierta
        mvc.perform(get("/api/empleados").header("Authorization", token)).andExpect(status().isUnauthorized());
    }

    @Test
    void cambiarContrasenasEsDeEncargados() throws Exception { // C35 (el servicio exige además que sea el general)
        String cuerpo = "{\"passwordEncargado\":\"x\",\"nuevaPassword\":\"nueva12345\"}";
        for (String t : List.of(tokenDe(2, Rol.VENDEDOR, true), tokenDe(3, Rol.CAJERO, true))) {
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/empleados/7/password")
                    .header("Authorization", t).contentType("application/json").content(cuerpo))
                    .andExpect(status().isForbidden());
        }
        // Contraseña nueva demasiado corta: la rechaza la validación antes de llegar al servicio.
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/empleados/7/password")
                .header("Authorization", tokenDe(1, Rol.ENCARGADO, true)).contentType("application/json")
                .content("{\"passwordEncargado\":\"x\",\"nuevaPassword\":\"corta\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void cerrarSesionNoExigeTokenVigente() throws Exception { // C31
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/auth/logout"))
                .andExpect(status().isNoContent());
    }

    @Test
    void laListaDeTicketsPorCobrarEsDelCajero() throws Exception { // C32
        mvc.perform(get("/api/cobro/tickets/pendientes").header("Authorization", tokenDe(3, Rol.CAJERO, true)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/cobro/tickets/pendientes").header("Authorization", tokenDe(2, Rol.VENDEDOR, true)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/cobro/tickets/pendientes").header("Authorization", tokenDe(1, Rol.ENCARGADO, true)))
                .andExpect(status().isForbidden());
    }

    @Test
    void elDashboardEsSoloDelEncargado() throws Exception { // PS7-1
        for (String t : List.of(tokenDe(2, Rol.VENDEDOR, true), tokenDe(3, Rol.CAJERO, true))) {
            mvc.perform(get("/api/dashboard/resumen").header("Authorization", t)).andExpect(status().isForbidden());
            mvc.perform(get("/api/dashboard/alertas").header("Authorization", t)).andExpect(status().isForbidden());
        }
        String encargado = tokenDe(1, Rol.ENCARGADO, true);
        mvc.perform(get("/api/dashboard/resumen").header("Authorization", encargado)).andExpect(status().isOk());
        mvc.perform(get("/api/dashboard/ingresos?agrupar=METODO").header("Authorization", encargado)).andExpect(status().isOk());
        // Solo se aceptan las agrupaciones de la lista (el SQL nunca se arma con texto del usuario).
        mvc.perform(get("/api/dashboard/ingresos?agrupar=nombre;DROP").header("Authorization", encargado))
                .andExpect(status().isBadRequest());
    }

    @Test
    void elQrDeYapeLoVeElCajeroYSoloElEncargadoLoCambia() throws Exception { // C16
        String cajero = tokenDe(3, Rol.CAJERO, true);
        mvc.perform(get("/api/yape/qr").header("Authorization", cajero)).andExpect(status().isNoContent()); // sin QR
        mvc.perform(get("/api/yape/qr").header("Authorization", tokenDe(2, Rol.VENDEDOR, true))).andExpect(status().isForbidden());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/yape/qr")
                .header("Authorization", cajero)).andExpect(status().isForbidden());
    }

    @Test
    void elPadronEsSoloDelEncargado() throws Exception { // C27
        mvc.perform(get("/api/padron").header("Authorization", tokenDe(2, Rol.VENDEDOR, true))).andExpect(status().isForbidden());
        mvc.perform(get("/api/padron").header("Authorization", tokenDe(3, Rol.CAJERO, true))).andExpect(status().isForbidden());
        mvc.perform(get("/api/padron").header("Authorization", tokenDe(1, Rol.ENCARGADO, true))).andExpect(status().isOk());
    }

    @Test
    void finanzasYDevolucionesSonSoloDelEncargado() throws Exception { // RNF05, RNF15, C15
        String cajero = tokenDe(3, Rol.CAJERO, true);
        String vendedor = tokenDe(2, Rol.VENDEDOR, true);
        for (String t : List.of(cajero, vendedor)) {
            mvc.perform(get("/api/finanzas/resumen").header("Authorization", t)).andExpect(status().isForbidden());
            mvc.perform(get("/api/finanzas/gastos").header("Authorization", t)).andExpect(status().isForbidden());
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/ventas/1/devoluciones")
                    .header("Authorization", t).contentType("application/json")
                    .content("{\"motivo\":\"x\",\"lineas\":[{\"ventaDetalleId\":1,\"cantidad\":1}]}"))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/finanzas/gastos").header("Authorization", tokenDe(1, Rol.ENCARGADO, true))).andExpect(status().isOk());
    }

    @Test
    void anularVentaYComprobantesSonSoloDelEncargado() throws Exception { // RNF15
        String cajero = tokenDe(3, Rol.CAJERO, true);
        String vendedor = tokenDe(2, Rol.VENDEDOR, true);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/ventas/1/anular")
                .header("Authorization", cajero).contentType("application/json").content("{\"motivo\":\"x\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/comprobantes").header("Authorization", cajero)).andExpect(status().isForbidden());
        mvc.perform(get("/api/comprobantes").header("Authorization", tokenDe(1, Rol.ENCARGADO, true))).andExpect(status().isOk());
        // La consulta de DNI/RUC es del Vendedor y el Encargado, no del Cajero (PS5-10).
        mvc.perform(get("/api/clientes/consulta?tipo=DNI&numero=12345678").header("Authorization", cajero))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/clientes/consulta?tipo=DNI&numero=12345678").header("Authorization", vendedor))
                .andExpect(status().isOk());
    }

    @BeforeEach
    void preparar() {
        when(configuracion.entero(anyString(), anyInt())).thenReturn(5);
        // C31: aquí se prueban los permisos por rol; la sesión única tiene sus propias pruebas.
        when(sesiones.usar(anyLong(), any(), any())).thenReturn(true);
        when(empleadoService.listar(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(List.of());
    }

    private String tokenDe(long id, Rol rol, boolean activo) {
        Empleado e = new Empleado();
        e.setId(id);
        e.setUsuario("u" + id);
        e.setNombres("Empleado " + id);
        e.setRol(rol);
        e.setActivo(activo);
        when(empleados.findById(id)).thenReturn(Optional.of(e));
        return "Bearer " + jwt.generar(e, "s" + id);
    }

    @Test
    void sinTokenResponde401() throws Exception {
        mvc.perform(get("/api/empleados"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensaje").exists());
    }

    @Test
    void tokenFalsoResponde401() throws Exception {
        mvc.perform(get("/api/empleados").header("Authorization", "Bearer abc.def.ghi"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void vendedorNoEntraAEmpleadosNiSedes() throws Exception {
        String token = tokenDe(2, Rol.VENDEDOR, true);
        mvc.perform(get("/api/empleados").header("Authorization", token)).andExpect(status().isForbidden());
        mvc.perform(get("/api/sedes").header("Authorization", token)).andExpect(status().isForbidden());
    }

    @Test
    void vendedorYCajeroNoEntranAInventario() throws Exception {
        String vendedor = tokenDe(2, Rol.VENDEDOR, true);
        String cajero = tokenDe(3, Rol.CAJERO, true);
        for (String ruta : List.of("/api/productos", "/api/proveedores", "/api/inventario/ingresos")) {
            mvc.perform(get(ruta).header("Authorization", vendedor)).andExpect(status().isForbidden());
            mvc.perform(get(ruta).header("Authorization", cajero)).andExpect(status().isForbidden());
        }
    }

    @Test
    void soloElVendedorGeneraTicketsYElCajeroNoVeClientes() throws Exception {
        String vendedor = tokenDe(2, Rol.VENDEDOR, true);
        String cajero = tokenDe(3, Rol.CAJERO, true);
        String encargado = tokenDe(1, Rol.ENCARGADO, true);
        mvc.perform(get("/api/tickets/hoy").header("Authorization", vendedor)).andExpect(status().isOk());
        mvc.perform(get("/api/tickets/hoy").header("Authorization", encargado)).andExpect(status().isForbidden());
        mvc.perform(get("/api/tickets/hoy").header("Authorization", cajero)).andExpect(status().isForbidden());
        mvc.perform(get("/api/clientes").header("Authorization", vendedor)).andExpect(status().isOk());
        mvc.perform(get("/api/clientes").header("Authorization", encargado)).andExpect(status().isOk());
        mvc.perform(get("/api/clientes").header("Authorization", cajero)).andExpect(status().isForbidden());
    }

    @Test
    void cajaYCobroSonDelCajeroYCajasYVentasDelEncargado() throws Exception {
        String vendedor = tokenDe(2, Rol.VENDEDOR, true);
        String cajero = tokenDe(3, Rol.CAJERO, true);
        String encargado = tokenDe(1, Rol.ENCARGADO, true);
        mvc.perform(get("/api/mi-caja").header("Authorization", cajero)).andExpect(status().isNoContent());
        mvc.perform(get("/api/mi-caja").header("Authorization", vendedor)).andExpect(status().isForbidden());
        mvc.perform(get("/api/mi-caja").header("Authorization", encargado)).andExpect(status().isForbidden());
        mvc.perform(get("/api/cobro/tickets?numero=1").header("Authorization", vendedor)).andExpect(status().isForbidden());
        mvc.perform(get("/api/cajas").header("Authorization", encargado)).andExpect(status().isOk());
        mvc.perform(get("/api/cajas").header("Authorization", cajero)).andExpect(status().isForbidden());
        mvc.perform(get("/api/ventas").header("Authorization", cajero)).andExpect(status().isForbidden());
        mvc.perform(get("/api/ventas").header("Authorization", vendedor)).andExpect(status().isForbidden());
    }

    @Test
    void cajeroNoEntraAEmpleados() throws Exception {
        mvc.perform(get("/api/empleados").header("Authorization", tokenDe(3, Rol.CAJERO, true)))
                .andExpect(status().isForbidden());
    }

    @Test
    void encargadoEntraYRecibeTokenRenovado() throws Exception {
        mvc.perform(get("/api/empleados").header("Authorization", tokenDe(1, Rol.ENCARGADO, true)))
                .andExpect(status().isOk())
                .andExpect(header().exists(JwtFiltro.CABECERA_TOKEN_NUEVO));
    }

    @Test
    void empleadoDadoDeBajaConTokenVigenteResponde401() throws Exception {
        mvc.perform(get("/api/empleados").header("Authorization", tokenDe(4, Rol.ENCARGADO, false)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginEsPublico() throws Exception {
        // Sin cuerpo válido responde 400 (no 401): la ruta no exige token.
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/auth/login")
                        .contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
    }
}
