package com.ferrecorp.service;

import com.ferrecorp.integracion.ConsultaDocumentoSelector;
import com.ferrecorp.repository.PadronRepository;
import com.ferrecorp.repository.PadronRepository.FilaDni;
import com.ferrecorp.repository.PadronRepository.FilaRuc;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Carga del padrón local de DNI y RUC desde archivos CSV (C27). Formatos aceptados:
 * <ul>
 *   <li>DNI: {@code dni;nombres} o {@code dni;nombres;apellido_paterno;apellido_materno}.</li>
 *   <li>RUC simple: {@code ruc;razon_social[;estado;condicion;direccion]}.</li>
 *   <li>RUC oficial: el «Padrón reducido del RUC» de SUNAT ({@code |}, 15 columnas, ISO-8859-1).</li>
 * </ul>
 * El separador ({@code ;}, {@code ,}, {@code |} o tabulación) y la cabecera se detectan solos.
 * Las filas inválidas se cuentan y se muestran las primeras, sin detener la carga.
 */
@Service
public class PadronService {

    public enum Tipo { DNI, RUC }

    public record ResultadoImportacion(Tipo tipo, int leidas, int cargadas, int rechazadas, List<String> errores,
                                       long totalEnPadron) {
    }

    public record EstadoPadron(String proveedorActivo, long dni, long ruc) {
    }

    private static final int MAX_ERRORES = 15;

    private final PadronRepository padron;
    private final ConsultaDocumentoSelector selector;

    public PadronService(PadronRepository padron, ConsultaDocumentoSelector selector) {
        this.padron = padron;
        this.selector = selector;
    }

    public EstadoPadron estado() {
        return new EstadoPadron(selector.nombreActivo(), padron.contarDni(), padron.contarRuc());
    }

    /** @param rucOficial true si el archivo de RUC viene del padrón oficial de SUNAT (origen SUNAT, no SIMULADO). */
    @Transactional
    public ResultadoImportacion importar(Tipo tipo, byte[] contenido, boolean rucOficial, EmpleadoAutenticado actor) {
        exigirGeneral(actor);
        if (contenido == null || contenido.length == 0) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "Seleccione un archivo con datos");
        }
        String texto = decodificar(contenido);
        List<String> errores = new ArrayList<>();
        int leidas = 0;
        List<FilaDni> dnis = new ArrayList<>();
        List<FilaRuc> rucs = new ArrayList<>();

        String[] lineas = texto.split("\\r?\\n");
        char sep = detectarSeparador(lineas);
        for (int i = 0; i < lineas.length; i++) {
            String linea = lineas[i].strip();
            if (linea.isEmpty()) {
                continue;
            }
            String[] c = partir(linea, sep);
            String primero = c[0].replaceAll("\\D", "");
            boolean esCabecera = i == 0 && !primero.matches("\\d{8}|\\d{11}");
            if (esCabecera) {
                continue;
            }
            leidas++;
            try {
                if (tipo == Tipo.DNI) {
                    dnis.add(filaDni(c));
                } else {
                    rucs.add(filaRuc(c, rucOficial));
                }
            } catch (IllegalArgumentException e) {
                if (errores.size() < MAX_ERRORES) {
                    errores.add("Línea " + (i + 1) + ": " + e.getMessage());
                }
            }
        }

        if (tipo == Tipo.DNI) {
            padron.guardarDni(dnis);
        } else {
            padron.guardarRuc(rucs);
        }
        int cargadas = tipo == Tipo.DNI ? dnis.size() : rucs.size();
        return new ResultadoImportacion(tipo, leidas, cargadas, leidas - cargadas, errores,
                tipo == Tipo.DNI ? padron.contarDni() : padron.contarRuc());
    }

    /** Vacía el padrón del tipo indicado. Los clientes ya registrados no se tocan. */
    @Transactional
    public int vaciar(Tipo tipo, EmpleadoAutenticado actor) {
        exigirGeneral(actor);
        return tipo == Tipo.DNI ? padron.vaciarDni() : padron.vaciarRuc();
    }

    // ---------------------------------------------------------------- formato

    static FilaDni filaDni(String[] c) {
        String dni = c[0].strip();
        if (!dni.matches("\\d{8}")) {
            throw new IllegalArgumentException("el DNI debe tener 8 dígitos («" + dni + "»)");
        }
        String nombres = Arrays.stream(c).skip(1).map(String::strip).filter(s -> !s.isEmpty() && !s.equals("-"))
                .collect(Collectors.joining(" ")).replaceAll("\\s+", " ");
        if (nombres.isEmpty()) {
            throw new IllegalArgumentException("falta el nombre del DNI " + dni);
        }
        if (ClienteService.esNombreGenerico(nombres)) { // PS3-10
            throw new IllegalArgumentException("nombre genérico no permitido («" + nombres + "»)");
        }
        return new FilaDni(dni, recortar(nombres, 200));
    }

    /**
     * RUC simple (2 a 5 columnas) o padrón oficial de SUNAT (15 o más columnas):
     * RUC|RAZÓN SOCIAL|ESTADO|CONDICIÓN|UBIGEO|TIPO VÍA|NOMBRE VÍA|CÓD. ZONA|TIPO ZONA|NÚMERO|INTERIOR|LOTE|DPTO|MANZANA|KM
     */
    static FilaRuc filaRuc(String[] c, boolean oficial) {
        String ruc = c[0].strip();
        if (!ruc.matches("\\d{11}")) {
            throw new IllegalArgumentException("el RUC debe tener 11 dígitos («" + ruc + "»)");
        }
        String razon = c.length > 1 ? c[1].strip().replaceAll("\\s+", " ") : "";
        if (razon.isEmpty() || razon.equals("-")) {
            throw new IllegalArgumentException("falta la razón social del RUC " + ruc);
        }
        String estado = valor(c, 2), condicion = valor(c, 3), direccion;
        if (c.length >= 15) {
            // Dirección armada como la muestra SUNAT: «JR. LOS PINOS NRO. 123 INT. 2 URB. EL SOL».
            direccion = String.join(" ", List.of(
                            unir(valor(c, 5), valor(c, 6)),
                            prefijo("NRO.", valor(c, 9)), prefijo("INT.", valor(c, 10)), prefijo("LOTE", valor(c, 11)),
                            prefijo("DPTO.", valor(c, 12)), prefijo("MZA.", valor(c, 13)), prefijo("KM.", valor(c, 14)),
                            // SUNAT llama «código de zona» al tipo (URB.) y «tipo de zona» al nombre (LA RINCONADA).
                            unir(valor(c, 7), valor(c, 8))))
                    .replaceAll("\\s+", " ").strip();
        } else {
            direccion = valor(c, 4);
        }
        return new FilaRuc(ruc, recortar(razon, 250), recortar(estado, 30), recortar(condicion, 30),
                direccion == null || direccion.isBlank() ? null : recortar(direccion, 250), oficial ? "SUNAT" : "SIMULADO");
    }

    /** UTF-8 si es válido; si no, ISO-8859-1 (el padrón de SUNAT viene así). Quita el BOM. */
    static String decodificar(byte[] bytes) {
        String texto;
        try {
            texto = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            texto = new String(bytes, StandardCharsets.ISO_8859_1);
        }
        return texto.startsWith("﻿") ? texto.substring(1) : texto;
    }

    /** El separador más frecuente en las primeras líneas. */
    static char detectarSeparador(String[] lineas) {
        String muestra = String.join("\n", Arrays.copyOf(lineas, Math.min(lineas.length, 5)));
        char mejor = ';';
        long max = -1;
        for (char s : new char[]{'|', ';', '\t', ','}) {
            long n = muestra.chars().filter(ch -> ch == s).count();
            if (n > max) {
                max = n;
                mejor = s;
            }
        }
        return mejor;
    }

    /** Parte la línea respetando comillas dobles ("Ferretería; El Sol"). */
    static String[] partir(String linea, char sep) {
        List<String> campos = new ArrayList<>();
        StringBuilder actual = new StringBuilder();
        boolean enComillas = false;
        for (int i = 0; i < linea.length(); i++) {
            char ch = linea.charAt(i);
            if (ch == '"') {
                if (enComillas && i + 1 < linea.length() && linea.charAt(i + 1) == '"') {
                    actual.append('"');
                    i++;
                } else {
                    enComillas = !enComillas;
                }
            } else if (ch == sep && !enComillas) {
                campos.add(actual.toString());
                actual.setLength(0);
            } else {
                actual.append(ch);
            }
        }
        campos.add(actual.toString());
        return campos.toArray(String[]::new);
    }

    private static void exigirGeneral(EmpleadoAutenticado actor) {
        if (!actor.esGeneral()) {
            throw new NegocioException(HttpStatus.FORBIDDEN, "Solo el Encargado general administra el padrón");
        }
    }

    private static String valor(String[] c, int i) {
        if (i >= c.length) {
            return null;
        }
        String v = c[i].strip();
        return v.isEmpty() || v.equals("-") ? null : v.toUpperCase(Locale.ROOT);
    }

    private static String unir(String a, String b) {
        return String.join(" ", Arrays.stream(new String[]{a, b}).filter(s -> s != null && !s.isBlank()).toList());
    }

    private static String prefijo(String p, String v) {
        return v == null ? "" : p + " " + v;
    }

    private static String recortar(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
