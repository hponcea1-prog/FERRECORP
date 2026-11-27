package com.ferrecorp.service;

import com.ferrecorp.security.EmpleadoAutenticado;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/**
 * QR de Yape del negocio (RF24, CU09, C16 — opción 1). El Encargado general sube una vez la imagen
 * que la app de Yape permite descargar; el Cajero la muestra junto al monto y confirma el pago a mano
 * con el número de operación. La imagen vive en una carpeta del servidor, no en la base de datos.
 */
@Service
public class YapeService {

    public static final String CLAVE = "yape_qr_ruta";
    static final int MAXIMO_BYTES = 2 * 1024 * 1024;

    /** Imagen lista para enviar al navegador. */
    public record ImagenQr(byte[] bytes, String tipoContenido) {
    }

    enum Formato {
        PNG("png", "image/png"), JPG("jpg", "image/jpeg"), WEBP("webp", "image/webp");

        final String extension;
        final String tipoContenido;

        Formato(String extension, String tipoContenido) {
            this.extension = extension;
            this.tipoContenido = tipoContenido;
        }
    }

    private final ConfiguracionService configuracion;
    private final Path carpeta;

    public YapeService(ConfiguracionService configuracion,
                       @Value("${ferrecorp.archivos.dir:datos/archivos}") String carpeta) {
        this.configuracion = configuracion;
        this.carpeta = Path.of(carpeta).toAbsolutePath().normalize();
    }

    /** Guarda la imagen (PNG, JPG o WEBP de hasta 2 MB) y reemplaza la anterior. */
    public void guardar(byte[] bytes, EmpleadoAutenticado actor) {
        exigirGeneral(actor);
        if (bytes == null || bytes.length == 0) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "Seleccione la imagen del QR");
        }
        if (bytes.length > MAXIMO_BYTES) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "La imagen no puede pesar más de 2 MB");
        }
        // Se revisa el contenido real del archivo, no su nombre ni lo que dice el navegador.
        Formato formato = detectar(bytes)
                .orElseThrow(() -> new NegocioException(HttpStatus.BAD_REQUEST, "La imagen debe ser PNG, JPG o WEBP"));
        String nombre = "yape-qr." + formato.extension;
        try {
            Files.createDirectories(carpeta);
            for (Formato f : Formato.values()) {
                Files.deleteIfExists(carpeta.resolve("yape-qr." + f.extension));
            }
            Files.write(carpeta.resolve(nombre), bytes);
        } catch (IOException e) {
            throw new NegocioException(HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo guardar la imagen del QR");
        }
        configuracion.guardarTexto(CLAVE, nombre, actor.id());
    }

    /** La imagen configurada, si hay una y el archivo existe. */
    public Optional<ImagenQr> obtener() {
        String nombre = configuracion.texto(CLAVE, "");
        if (nombre.isBlank() || !nombre.matches("yape-qr\\.(png|jpg|webp)")) {
            return Optional.empty();
        }
        Path archivo = carpeta.resolve(nombre);
        try {
            byte[] bytes = Files.readAllBytes(archivo);
            return detectar(bytes).map(f -> new ImagenQr(bytes, f.tipoContenido));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    /** Quita el QR: el Cajero verá que no hay QR configurado. */
    public void eliminar(EmpleadoAutenticado actor) {
        exigirGeneral(actor);
        try {
            for (Formato f : Formato.values()) {
                Files.deleteIfExists(carpeta.resolve("yape-qr." + f.extension));
            }
        } catch (IOException e) {
            throw new NegocioException(HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo quitar la imagen del QR");
        }
        configuracion.guardarTexto(CLAVE, "", actor.id());
    }

    /** Reconoce el formato por sus primeros bytes («números mágicos»). */
    static Optional<Formato> detectar(byte[] b) {
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return Optional.of(Formato.PNG);
        }
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return Optional.of(Formato.JPG);
        }
        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return Optional.of(Formato.WEBP);
        }
        return Optional.empty();
    }

    private static void exigirGeneral(EmpleadoAutenticado actor) {
        if (!actor.esGeneral()) {
            throw new NegocioException(HttpStatus.FORBIDDEN, "Solo el Encargado general cambia el QR de Yape");
        }
    }
}
