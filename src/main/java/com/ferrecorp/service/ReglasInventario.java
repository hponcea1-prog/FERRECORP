package com.ferrecorp.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.util.Locale;

/** Cálculos puros del inventario: sin base de datos, fáciles de probar. */
public final class ReglasInventario {

    private ReglasInventario() {
    }

    /**
     * Costo promedio ponderado (D4):
     * {@code (stock × promedio + cantidad × costo) / (stock + cantidad)}, con 4 decimales.
     */
    public static BigDecimal nuevoCostoPromedio(int stockActual, BigDecimal promedioActual,
                                                int cantidadIngresada, BigDecimal costoUnitario) {
        BigDecimal valorActual = promedioActual.multiply(BigDecimal.valueOf(stockActual));
        BigDecimal valorIngreso = costoUnitario.multiply(BigDecimal.valueOf(cantidadIngresada));
        return valorActual.add(valorIngreso)
                .divide(BigDecimal.valueOf((long) stockActual + cantidadIngresada), 4, RoundingMode.HALF_UP);
    }

    /** PVP sugerido con IGV (C11): {@code costo × (1 + utilidad/100) × (1 + igv)}, a 2 decimales. */
    public static BigDecimal pvpSugerido(BigDecimal costo, BigDecimal margenUtilidad, BigDecimal igv) {
        BigDecimal factorUtilidad = BigDecimal.ONE.add(margenUtilidad.divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP));
        return costo.multiply(factorUtilidad)
                .multiply(BigDecimal.ONE.add(igv))
                .setScale(2, RoundingMode.HALF_UP);
    }

    /** Precio sin IGV, a 2 decimales: {@code precio ÷ (1 + igv)}. */
    public static BigDecimal sinIgv(BigDecimal precioConIgv, BigDecimal igv) {
        return precioConIgv.divide(BigDecimal.ONE.add(igv), 2, RoundingMode.HALF_UP);
    }

    /**
     * PS4-12: el precio (con IGV) deja pérdida si, sin IGV, queda por debajo del costo promedio.
     * Con costo 0 (sin ingresos todavía) nunca hay aviso.
     */
    public static boolean bajoCosto(BigDecimal precioConIgv, BigDecimal costo, BigDecimal igv) {
        return precioConIgv != null && costo != null && costo.signum() > 0
                && precioConIgv.divide(BigDecimal.ONE.add(igv), 6, RoundingMode.HALF_UP).compareTo(costo) < 0;
    }

    /** PS4-12: textos de aviso para el precio de venta y el mayorista que quedan por debajo del costo de una sede. */
    public static java.util.List<String> avisosBajoCosto(BigDecimal precioVenta, BigDecimal precioMayorista,
                                                         BigDecimal costo, BigDecimal igv, String sede) {
        java.util.List<String> avisos = new java.util.ArrayList<>();
        String costoTxt = "S/ " + costo.setScale(2, RoundingMode.HALF_UP);
        if (bajoCosto(precioVenta, costo, igv)) {
            avisos.add("El precio de venta S/ " + precioVenta.setScale(2, RoundingMode.HALF_UP) + " (S/ " + sinIgv(precioVenta, igv)
                    + " sin IGV) está por debajo del costo promedio " + costoTxt + " en " + sede);
        }
        if (bajoCosto(precioMayorista, costo, igv)) {
            avisos.add("El precio mayorista S/ " + precioMayorista.setScale(2, RoundingMode.HALF_UP) + " (S/ " + sinIgv(precioMayorista, igv)
                    + " sin IGV) está por debajo del costo promedio " + costoTxt + " en " + sede);
        }
        return avisos;
    }

    /** Minúsculas, sin tildes y con un solo espacio entre palabras (PS2-3). */
    public static String normalizar(String nombre) {
        String sinTildes = Normalizer.normalize(nombre, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return sinTildes.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
    }

    /**
     * Nombre idéntico o similar (RF07, PS2-3): iguales tras normalizar, uno contiene al otro
     * o se diferencian en 2 letras o menos. Los nombres de menos de 4 letras solo cuentan si son iguales.
     */
    public static boolean nombresSimilares(String a, String b) {
        String x = normalizar(a);
        String y = normalizar(b);
        if (x.equals(y)) {
            return true;
        }
        if (Math.min(x.length(), y.length()) < 4) {
            return false;
        }
        return x.contains(y) || y.contains(x) || distancia(x, y) <= 2;
    }

    /** Distancia de Levenshtein: cuántas letras hay que cambiar, agregar o quitar. */
    static int distancia(String a, String b) {
        int[] previa = new int[b.length() + 1];
        int[] actual = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            previa[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            actual[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int costo = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                actual[j] = Math.min(Math.min(actual[j - 1] + 1, previa[j] + 1), previa[j - 1] + costo);
            }
            int[] t = previa;
            previa = actual;
            actual = t;
        }
        return previa[b.length()];
    }
}
