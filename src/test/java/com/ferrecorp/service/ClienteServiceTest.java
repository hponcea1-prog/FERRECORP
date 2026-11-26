package com.ferrecorp.service;

import com.ferrecorp.dto.VentaDtos.ClienteRequest;
import com.ferrecorp.model.Cliente;
import com.ferrecorp.model.Cliente.TipoDocumento;
import com.ferrecorp.model.Rol;
import com.ferrecorp.repository.ClienteRepository;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** CU27: registrar cliente sin duplicar y con documento de largo correcto. */
@ExtendWith(MockitoExtension.class)
class ClienteServiceTest {

    @Mock ClienteRepository clientes;
    @InjectMocks ClienteService servicio;

    final EmpleadoAutenticado vendedor = new EmpleadoAutenticado(7L, "vende", Rol.VENDEDOR, 10L);

    @Test
    void siYaExisteLoDevuelveSinDuplicarlo() {
        Cliente c = new Cliente();
        c.setId(3L);
        c.setTipoDocumento(TipoDocumento.DNI);
        c.setNumeroDocumento("12345678");
        c.setNombreRazonSocial("Ana Pérez");
        when(clientes.findByTipoDocumentoAndNumeroDocumento(TipoDocumento.DNI, "12345678")).thenReturn(Optional.of(c));

        var r = servicio.registrar(new ClienteRequest(TipoDocumento.DNI, "12345678", "Otro nombre", null), vendedor);

        assertThat(r.yaExistia()).isTrue();
        assertThat(r.cliente().nombreRazonSocial()).isEqualTo("Ana Pérez");
        verify(clientes, never()).save(any());
    }

    @Test
    void registraClienteNuevoComoManual() {
        when(clientes.save(any())).thenAnswer(inv -> inv.getArgument(0));
        var r = servicio.registrar(new ClienteRequest(TipoDocumento.RUC, "20123456789", "  Ferre   SAC ", null), vendedor);
        assertThat(r.yaExistia()).isFalse();
        assertThat(r.cliente().nombreRazonSocial()).isEqualTo("Ferre SAC");
        assertThat(r.cliente().origenDatos()).isEqualTo(Cliente.OrigenDatos.MANUAL);
        assertThat(r.cliente().tipoCliente()).isEqualTo("Empresa");
    }

    @Test
    void rechazaNombresGenericos() { // PS3-10
        for (String nombre : new String[]{"cliente varios", "CLIENTES  VARIOS", "Varios", "Público General"}) {
            assertThatThrownBy(() -> servicio.registrar(new ClienteRequest(TipoDocumento.DNI, "70645627", nombre, null), vendedor))
                    .hasMessageContaining("nombre real");
        }
        verify(clientes, never()).save(any());
        assertThat(ClienteService.esNombreGenerico("Variedades Ferreteras SAC")).isFalse();
    }

    @Test
    void dniConOnceDigitosSeRechaza() {
        assertThatThrownBy(() -> servicio.registrar(new ClienteRequest(TipoDocumento.DNI, "12345678901", "X", null), vendedor))
                .hasMessage("El DNI debe tener 8 dígitos");
    }
}
