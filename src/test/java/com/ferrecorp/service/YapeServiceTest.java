package com.ferrecorp.service;

import com.ferrecorp.model.Rol;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/** RF24 / C16: QR de Yape del negocio (imagen en una carpeta del servidor). */
class YapeServiceTest {

    @TempDir Path carpeta;
    final ConfiguracionService configuracion = mock(ConfiguracionService.class);
    final EmpleadoAutenticado general = new EmpleadoAutenticado(1L, "admin", Rol.ENCARGADO, null);
    YapeService servicio;

    /** Cabecera mínima de un PNG (los «números mágicos» que se revisan). */
    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
    static final byte[] JPG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0};

    @BeforeEach
    void preparar() {
        servicio = new YapeService(configuracion, carpeta.toString());
    }

    @Test
    void guardaLaImagenReemplazaLaAnteriorYLaDevuelve() throws Exception {
        servicio.guardar(PNG, general);
        verify(configuracion).guardarTexto(YapeService.CLAVE, "yape-qr.png", 1L);
        assertThat(Files.exists(carpeta.resolve("yape-qr.png"))).isTrue();

        servicio.guardar(JPG, general); // otro formato: el PNG anterior se borra
        assertThat(Files.exists(carpeta.resolve("yape-qr.png"))).isFalse();
        assertThat(Files.exists(carpeta.resolve("yape-qr.jpg"))).isTrue();

        when(configuracion.texto(YapeService.CLAVE, "")).thenReturn("yape-qr.jpg");
        var qr = servicio.obtener().orElseThrow();
        assertThat(qr.tipoContenido()).isEqualTo("image/jpeg");
        assertThat(qr.bytes()).isEqualTo(JPG);
    }

    @Test
    void rechazaLoQueNoEsImagenOPesaDemasiado() {
        assertThatThrownBy(() -> servicio.guardar("<html>no soy imagen</html>".getBytes(), general))
                .hasMessage("La imagen debe ser PNG, JPG o WEBP");
        assertThatThrownBy(() -> servicio.guardar(new byte[YapeService.MAXIMO_BYTES + 1], general))
                .hasMessage("La imagen no puede pesar más de 2 MB");
        verify(configuracion, never()).guardarTexto(any(), any(), any());
    }

    @Test
    void soloElEncargadoGeneralLaCambia() {
        var deSede = new EmpleadoAutenticado(2L, "enc", Rol.ENCARGADO, 10L);
        assertThatThrownBy(() -> servicio.guardar(PNG, deSede)).hasMessageContaining("Encargado general");
        assertThatThrownBy(() -> servicio.eliminar(deSede)).hasMessageContaining("Encargado general");
    }

    @Test
    void sinQrConfiguradoONombreRaroNoDevuelveNada() {
        when(configuracion.texto(YapeService.CLAVE, "")).thenReturn("");
        assertThat(servicio.obtener()).isEmpty();
        when(configuracion.texto(YapeService.CLAVE, "")).thenReturn("../../secreto.png"); // nunca sale de la carpeta
        assertThat(servicio.obtener()).isEmpty();
    }
}
