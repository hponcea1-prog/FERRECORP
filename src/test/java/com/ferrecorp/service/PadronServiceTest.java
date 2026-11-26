package com.ferrecorp.service;

import com.ferrecorp.integracion.ConsultaDocumentoSelector;
import com.ferrecorp.model.Rol;
import com.ferrecorp.repository.PadronRepository;
import com.ferrecorp.repository.PadronRepository.FilaDni;
import com.ferrecorp.repository.PadronRepository.FilaRuc;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** C27: carga del padrón local de DNI y RUC desde CSV. */
@ExtendWith(MockitoExtension.class)
class PadronServiceTest {

    @Mock PadronRepository padron;
    @Mock ConsultaDocumentoSelector selector;

    final EmpleadoAutenticado general = new EmpleadoAutenticado(1L, "admin", Rol.ENCARGADO, null);

    @Test
    @SuppressWarnings("unchecked")
    void dniConCabeceraApellidosYFilasInvalidas() {
        PadronService servicio = new PadronService(padron, selector);
        String csv = """
                dni;nombres;apellido_paterno;apellido_materno
                99000001;LUCIA FERNANDA;QUISPE;RAMOS
                9900002;CORTO;X;Y
                99000003;;;
                99000004;cliente varios
                99000005;ANA
                """;
        var r = servicio.importar(PadronService.Tipo.DNI, csv.getBytes(StandardCharsets.UTF_8), false, general);

        ArgumentCaptor<List<FilaDni>> filas = ArgumentCaptor.forClass(List.class);
        verify(padron).guardarDni(filas.capture());
        assertThat(filas.getValue()).extracting(FilaDni::nombres).containsExactly("LUCIA FERNANDA QUISPE RAMOS", "ANA");
        assertThat(r.leidas()).isEqualTo(5);
        assertThat(r.cargadas()).isEqualTo(2);
        assertThat(r.rechazadas()).isEqualTo(3);
        assertThat(r.errores()).hasSize(3).anyMatch(e -> e.contains("8 dígitos")).anyMatch(e -> e.contains("genérico"));
    }

    @Test
    void rucDelPadronOficialDeSunatEnIso88591() {
        // Formato del «Padrón reducido del RUC»: 15 columnas separadas por |, con «-» como vacío.
        String linea = "20999000011|FERRETERÍA EL SOL S.A.C.|ACTIVO|HABIDO|130101|AV.|AMERICA SUR|URB.|LA RINCONADA|1250|-|-|-|-|-|";
        String[] c = PadronService.partir(PadronService.decodificar(linea.getBytes(StandardCharsets.ISO_8859_1)), '|');
        FilaRuc f = PadronService.filaRuc(c, true);
        assertThat(f.razonSocial()).isEqualTo("FERRETERÍA EL SOL S.A.C.");                       // tildes bien leídas
        assertThat(f.direccion()).isEqualTo("AV. AMERICA SUR NRO. 1250 URB. LA RINCONADA");
        assertThat(f.estado()).isEqualTo("ACTIVO");
        assertThat(f.origen()).isEqualTo("SUNAT");
    }

    @Test
    void rucSimpleConComillasYSeparadorDetectado() {
        String[] lineas = {"ruc,razon_social,estado", "20999000022,\"INVERSIONES EL MOCHE, E.I.R.L.\",ACTIVO"};
        char sep = PadronService.detectarSeparador(lineas);
        assertThat(sep).isEqualTo(',');
        FilaRuc f = PadronService.filaRuc(PadronService.partir(lineas[1], sep), false);
        assertThat(f.razonSocial()).isEqualTo("INVERSIONES EL MOCHE, E.I.R.L.");
        assertThat(f.condicion()).isNull();
        assertThat(f.origen()).isEqualTo("SIMULADO");
    }

    @Test
    void soloElEncargadoGeneralCargaOVacia() {
        PadronService servicio = new PadronService(padron, selector);
        var deSede = new EmpleadoAutenticado(2L, "enc", Rol.ENCARGADO, 10L);
        assertThatThrownBy(() -> servicio.importar(PadronService.Tipo.RUC, "x".getBytes(), false, deSede))
                .hasMessageContaining("Encargado general");
        assertThatThrownBy(() -> servicio.vaciar(PadronService.Tipo.DNI, deSede)).hasMessageContaining("Encargado general");
        verify(padron, never()).guardarRuc(any());
        verify(padron, never()).vaciarDni();
    }
}
