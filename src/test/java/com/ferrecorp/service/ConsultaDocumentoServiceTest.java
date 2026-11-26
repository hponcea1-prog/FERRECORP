package com.ferrecorp.service;

import com.ferrecorp.integracion.ConsultaDocumentoCliente;
import com.ferrecorp.integracion.ConsultaDocumentoCliente.Resultado;
import com.ferrecorp.model.Cliente;
import com.ferrecorp.model.Cliente.TipoDocumento;
import com.ferrecorp.model.Rol;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** CU05, CU06, PS5-2 (primero el registro), PS5-3 (aviso de RUC no habido). */
@ExtendWith(MockitoExtension.class)
class ConsultaDocumentoServiceTest {

    @Mock ClienteService clienteService;
    @Mock ConsultaDocumentoCliente proveedor;
    ConsultaDocumentoService servicio;
    final EmpleadoAutenticado vendedor = new EmpleadoAutenticado(7L, "v", Rol.VENDEDOR, 10L);

    @BeforeEach
    void preparar() {
        servicio = new ConsultaDocumentoService(clienteService, proveedor);
        lenient().when(clienteService.buscarPorDocumento(any(), any())).thenReturn(Optional.empty());
        lenient().when(clienteService.registrarDesdeFuente(any(), any(), any(), any(), any(), any())).thenAnswer(inv -> {
            Cliente c = new Cliente();
            c.setTipoDocumento(inv.getArgument(0));
            c.setNumeroDocumento(inv.getArgument(1));
            c.setNombreRazonSocial(inv.getArgument(2));
            c.setDireccion(inv.getArgument(3));
            c.setOrigenDatos(inv.getArgument(4));
            return c;
        });
    }

    @Test
    void siYaEstaRegistradoNoGastaConsultas() {
        Cliente c = new Cliente();
        c.setTipoDocumento(TipoDocumento.DNI);
        c.setNumeroDocumento("12345678");
        c.setNombreRazonSocial("Ana");
        when(clienteService.buscarPorDocumento(TipoDocumento.DNI, "12345678")).thenReturn(Optional.of(c));
        var r = servicio.consultar(TipoDocumento.DNI, "12345678", vendedor);
        assertThat(r.fuente()).isEqualTo("REGISTRO");
        verifyNoInteractions(proveedor);
    }

    @Test
    void dniEncontradoEnReniecSeRegistraConSuOrigen() {
        when(proveedor.consultarDni("46027897")).thenReturn(
                new Resultado(ConsultaDocumentoCliente.Estado.ENCONTRADO, "ROXANA KARINA DELGADO HUAMANI", null, null, null));
        var r = servicio.consultar(TipoDocumento.DNI, "46027897", vendedor);
        assertThat(r.fuente()).isEqualTo("RENIEC");
        assertThat(r.cliente().nombreRazonSocial()).isEqualTo("ROXANA KARINA DELGADO HUAMANI");
        assertThat(r.cliente().origenDatos()).isEqualTo(Cliente.OrigenDatos.RENIEC);
    }

    @Test
    void dniDelPadronDePruebaQuedaSimulado() { // C27
        when(proveedor.consultarDni("99000001")).thenReturn(new Resultado(ConsultaDocumentoCliente.Estado.ENCONTRADO,
                "LUCIA QUISPE", null, null, null, Cliente.OrigenDatos.SIMULADO));
        var r = servicio.consultar(TipoDocumento.DNI, "99000001", vendedor);
        assertThat(r.fuente()).isEqualTo("PADRÓN DE PRUEBA");
        assertThat(r.cliente().origenDatos()).isEqualTo(Cliente.OrigenDatos.SIMULADO);
    }

    @Test
    void servicioCaidoONoEncontradoPermitenRegistroManual() {
        when(proveedor.consultarDni("11111111")).thenReturn(Resultado.noDisponible());
        assertThatThrownBy(() -> servicio.consultar(TipoDocumento.DNI, "11111111", vendedor))
                .isInstanceOfSatisfying(NegocioException.class, e -> {
                    assertThat(e.getMessage()).isEqualTo("Servicio de consulta no disponible"); // CU05 2.1
                    assertThat(e.getEstado()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                });
        when(proveedor.consultarRuc("20000000001")).thenReturn(Resultado.noEncontrado());
        assertThatThrownBy(() -> servicio.consultar(TipoDocumento.RUC, "20000000001", vendedor))
                .hasMessage("RUC no encontrado"); // CU06 3.1
        verify(clienteService, never()).registrarDesdeFuente(any(), any(), any(), any(), any(), any());
    }

    @Test
    void rucNoHabidoSeAvisaSinBloquear() {
        when(proveedor.consultarRuc("20601030013")).thenReturn(new Resultado(ConsultaDocumentoCliente.Estado.ENCONTRADO,
                "REXTIE S.A.C.", "AV. X 123 - LIMA", "ACTIVO", "NO HABIDO"));
        var r = servicio.consultar(TipoDocumento.RUC, "20601030013", vendedor);
        assertThat(r.cliente().direccion()).isEqualTo("AV. X 123 - LIMA");
        assertThat(r.advertencia()).contains("NO HABIDO");
    }

    @Test
    void largoIncorrectoSeRechazaSinConsultar() {
        assertThatThrownBy(() -> servicio.consultar(TipoDocumento.RUC, "2060103", vendedor)).hasMessage("El RUC debe tener 11 dígitos");
        verifyNoInteractions(proveedor);
    }
}
