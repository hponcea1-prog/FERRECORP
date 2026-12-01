package com.ferrecorp.integracion;

import com.ferrecorp.model.Cliente;
import com.ferrecorp.repository.PadronRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** C27: el proveedor de consulta se elige por configuración, sin tocar código. */
class ConsultaDocumentoSelectorTest {

    final PadronRepository repo = mock(PadronRepository.class);
    final PadronLocalCliente padron = new PadronLocalCliente(repo);
    final DecolectaCliente decolecta = mock(DecolectaCliente.class);
    final ApiPeruCliente apiperu = mock(ApiPeruCliente.class);

    @Test
    void padronPorDefectoYMarcaLosDniComoSimulados() {
        when(repo.buscarDni("99000001")).thenReturn(Optional.of(new PadronRepository.FilaDni("99000001", "LUCIA QUISPE")));
        var selector = new ConsultaDocumentoSelector("", padron, decolecta, apiperu);
        var r = selector.consultarDni("99000001");
        assertThat(selector.nombreActivo()).isEqualTo("padron");
        assertThat(r.nombre()).isEqualTo("LUCIA QUISPE");
        assertThat(r.origen()).isEqualTo(Cliente.OrigenDatos.SIMULADO);
        verifyNoInteractions(decolecta);
    }

    @Test
    void rucDelPadronOficialQuedaComoSunat() {
        when(repo.buscarRuc("20999000011")).thenReturn(Optional.of(
                new PadronRepository.FilaRuc("20999000011", "X S.A.C.", "ACTIVO", "HABIDO", "AV. 1", "SUNAT")));
        assertThat(new ConsultaDocumentoSelector("padron", padron, decolecta, apiperu).consultarRuc("20999000011").origen())
                .isEqualTo(Cliente.OrigenDatos.SUNAT);
    }

    @Test
    void decolectaYNingunoSeEligenPorNombre() {
        when(decolecta.consultarDni("12345678")).thenReturn(ConsultaDocumentoCliente.Resultado.noEncontrado());
        var conApi = new ConsultaDocumentoSelector("DECOLECTA", padron, decolecta, apiperu);
        conApi.consultarDni("12345678");
        verify(decolecta).consultarDni("12345678");
        assertThat(conApi.nombreActivo()).isEqualTo("decolecta");

        when(apiperu.consultarDni("12345678")).thenReturn(ConsultaDocumentoCliente.Resultado.noEncontrado());
        var conApiPeru = new ConsultaDocumentoSelector(" ApiPeru ", padron, decolecta, apiperu);
        conApiPeru.consultarDni("12345678");
        verify(apiperu).consultarDni("12345678");
        assertThat(conApiPeru.nombreActivo()).isEqualTo("apiperu");

        var manual = new ConsultaDocumentoSelector("ninguno", padron, decolecta, apiperu);
        assertThat(manual.consultarRuc("20999000011").resultado()).isEqualTo(ConsultaDocumentoCliente.Estado.NO_DISPONIBLE);
        verifyNoInteractions(repo);
    }
}
