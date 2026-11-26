package com.ferrecorp.integracion;

/**
 * Consulta de DNI (RENIEC) y RUC (SUNAT) a través de un proveedor (CU05, CU06, PS5-1).
 * Cambiar de proveedor es escribir otra implementación de esta interfaz.
 */
public interface ConsultaDocumentoCliente {

    enum Estado { ENCONTRADO, NO_ENCONTRADO, NO_DISPONIBLE }

    /**
     * @param nombre    nombre completo (DNI) o razón social (RUC)
     * @param direccion dirección fiscal (solo RUC)
     * @param estado    estado del contribuyente, ej. ACTIVO (solo RUC)
     * @param condicion condición del contribuyente, ej. HABIDO (solo RUC)
     */
    record Resultado(Estado resultado, String nombre, String direccion, String estado, String condicion,
                     com.ferrecorp.model.Cliente.OrigenDatos origen) {

        /** Sin origen explícito: RENIEC para DNI y SUNAT para RUC (lo decide el servicio). */
        public Resultado(Estado resultado, String nombre, String direccion, String estado, String condicion) {
            this(resultado, nombre, direccion, estado, condicion, null);
        }

        public static Resultado noEncontrado() {
            return new Resultado(Estado.NO_ENCONTRADO, null, null, null, null);
        }

        public static Resultado noDisponible() {
            return new Resultado(Estado.NO_DISPONIBLE, null, null, null, null);
        }
    }

    Resultado consultarDni(String dni);

    Resultado consultarRuc(String ruc);
}
