package com.ferrecorp.service;

import com.ferrecorp.dto.VentaDtos.ClienteResponse;
import com.ferrecorp.dto.VentaDtos.ConsultaDocumentoResponse;
import com.ferrecorp.integracion.ConsultaDocumentoCliente;
import com.ferrecorp.integracion.ConsultaDocumentoCliente.Resultado;
import com.ferrecorp.model.Cliente;
import com.ferrecorp.model.Cliente.TipoDocumento;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/** Identificación del cliente por DNI o RUC (CU05, CU06, PS5-1, PS5-2, PS5-3). */
@Service
public class ConsultaDocumentoService {

    public static final String CODIGO_NO_DISPONIBLE = "SERVICIO_NO_DISPONIBLE";
    public static final String CODIGO_NO_ENCONTRADO = "DOCUMENTO_NO_ENCONTRADO";

    private final ClienteService clienteService;
    private final ConsultaDocumentoCliente proveedor;

    public ConsultaDocumentoService(ClienteService clienteService, ConsultaDocumentoCliente proveedor) {
        this.clienteService = clienteService;
        this.proveedor = proveedor;
    }

    /**
     * PS5-2: primero el registro local; si no está, el proveedor. Lo encontrado queda registrado.
     * Sin servicio → «Servicio de consulta no disponible» (CU05 2.1); sin datos → «DNI/RUC no encontrado» (3.1).
     */
    @Transactional
    public ConsultaDocumentoResponse consultar(TipoDocumento tipo, String numero, EmpleadoAutenticado actor) {
        String n = numero == null ? "" : numero.trim();
        int largo = tipo == TipoDocumento.DNI ? 8 : 11;
        if (!n.matches("\\d{" + largo + "}")) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "El " + tipo + " debe tener " + largo + " dígitos");
        }

        Optional<Cliente> local = clienteService.buscarPorDocumento(tipo, n);
        if (local.isPresent()) {
            return new ConsultaDocumentoResponse(ClienteResponse.de(local.get()), "REGISTRO", null);
        }

        Resultado r = tipo == TipoDocumento.DNI ? proveedor.consultarDni(n) : proveedor.consultarRuc(n);
        switch (r.resultado()) {
            case NO_DISPONIBLE -> throw new NegocioException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Servicio de consulta no disponible", CODIGO_NO_DISPONIBLE);
            case NO_ENCONTRADO -> throw new NegocioException(HttpStatus.NOT_FOUND,
                    tipo + " no encontrado", CODIGO_NO_ENCONTRADO);
            default -> { }
        }

        // C27: el proveedor dice el origen (SIMULADO para el padrón de prueba); si no, RENIEC o SUNAT.
        Cliente.OrigenDatos origen = r.origen() != null ? r.origen()
                : tipo == TipoDocumento.DNI ? Cliente.OrigenDatos.RENIEC : Cliente.OrigenDatos.SUNAT;
        Cliente c = clienteService.registrarDesdeFuente(tipo, n, r.nombre(), r.direccion(), origen, actor.id());
        String fuente = origen == Cliente.OrigenDatos.SIMULADO ? "PADRÓN DE PRUEBA" : origen.name();
        return new ConsultaDocumentoResponse(ClienteResponse.de(c), fuente, advertenciaRuc(r));
    }

    /** PS5-3: avisa si el RUC no está ACTIVO y HABIDO, sin bloquear. */
    static String advertenciaRuc(Resultado r) {
        if (r.estado() == null || r.estado().isBlank()) {
            return null;
        }
        boolean activo = "ACTIVO".equalsIgnoreCase(r.estado());
        boolean habido = r.condicion() == null || r.condicion().isBlank() || "HABIDO".equalsIgnoreCase(r.condicion());
        return activo && habido ? null
                : "Atención: el RUC figura como " + r.estado() + (r.condicion() == null ? "" : " / " + r.condicion())
                  + " en SUNAT";
    }
}
