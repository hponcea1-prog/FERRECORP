package com.ferrecorp.integracion;

import com.ferrecorp.model.Cliente.OrigenDatos;
import com.ferrecorp.repository.PadronRepository;
import org.springframework.stereotype.Component;

/**
 * Consulta de DNI y RUC contra el padrón cargado en la base de datos (C27).
 * Sirve para la presentación del proyecto sin internet ni cuentas externas.
 * Los DNI siempre son de prueba (SIMULADO); los RUC pueden venir del padrón oficial de SUNAT.
 */
@Component
public class PadronLocalCliente implements ConsultaDocumentoCliente {

    private final PadronRepository padron;

    public PadronLocalCliente(PadronRepository padron) {
        this.padron = padron;
    }

    @Override
    public Resultado consultarDni(String dni) {
        return padron.buscarDni(dni)
                .map(f -> new Resultado(Estado.ENCONTRADO, f.nombres(), null, null, null, OrigenDatos.SIMULADO))
                .orElseGet(Resultado::noEncontrado);
    }

    @Override
    public Resultado consultarRuc(String ruc) {
        return padron.buscarRuc(ruc)
                .map(f -> new Resultado(Estado.ENCONTRADO, f.razonSocial(), f.direccion(), f.estado(), f.condicion(),
                        "SUNAT".equals(f.origen()) ? OrigenDatos.SUNAT : OrigenDatos.SIMULADO))
                .orElseGet(Resultado::noEncontrado);
    }
}
