package com.ferrecorp.service;

import com.ferrecorp.dto.VentaDtos.ClienteRegistradoResponse;
import com.ferrecorp.dto.VentaDtos.ClienteRequest;
import com.ferrecorp.dto.VentaDtos.ClienteResponse;
import com.ferrecorp.model.Cliente;
import com.ferrecorp.model.Cliente.TipoDocumento;
import com.ferrecorp.repository.ClienteRepository;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Registro y búsqueda de clientes (RF10, RF11, CU04, CU27, CU28). */
@Service
public class ClienteService {

    private final ClienteRepository clientes;

    public ClienteService(ClienteRepository clientes) {
        this.clientes = clientes;
    }

    /** CU28 / CU04 paso 2: busca por número de documento o por nombre. */
    @Transactional(readOnly = true)
    public List<ClienteResponse> buscar(String texto) {
        String filtro = (texto == null || texto.isBlank()) ? null : texto.trim();
        return clientes.buscar(filtro).stream().map(ClienteResponse::de).toList();
    }

    /**
     * CU27: registra al cliente a mano (PS3-6). Si ya existe, lo devuelve sin duplicarlo (CU27 4.1).
     */
    @Transactional
    public ClienteRegistradoResponse registrar(ClienteRequest datos, EmpleadoAutenticado actor) {
        String numero = datos.numeroDocumento().trim();
        int largo = datos.tipoDocumento() == TipoDocumento.DNI ? 8 : 11;
        if (numero.length() != largo) { // CU27 3.1
            throw new NegocioException(HttpStatus.BAD_REQUEST,
                    datos.tipoDocumento() == TipoDocumento.DNI ? "El DNI debe tener 8 dígitos" : "El RUC debe tener 11 dígitos");
        }

        // PS3-10: un cliente identificado necesita su nombre real, no uno genérico.
        if (esNombreGenerico(datos.nombreRazonSocial())) {
            throw new NegocioException(HttpStatus.BAD_REQUEST,
                    "Ingrese el nombre real del cliente. No se aceptan nombres genéricos como «cliente varios»");
        }

        Optional<Cliente> existente = clientes.findByTipoDocumentoAndNumeroDocumento(datos.tipoDocumento(), numero);
        if (existente.isPresent()) {
            return new ClienteRegistradoResponse(ClienteResponse.de(existente.get()), true);
        }

        Cliente c = new Cliente();
        c.setTipoDocumento(datos.tipoDocumento());
        c.setNumeroDocumento(numero);
        c.setNombreRazonSocial(datos.nombreRazonSocial().trim().replaceAll("\\s+", " "));
        c.setDireccion(datos.direccion() == null || datos.direccion().isBlank() ? null : datos.direccion().trim());
        c.setOrigenDatos(Cliente.OrigenDatos.MANUAL);
        c.setRegistradoPor(actor.id());
        return new ClienteRegistradoResponse(ClienteResponse.de(clientes.save(c)), false);
    }

    /** PS5-4: completa la dirección fiscal de un cliente (necesaria para facturar). */
    @Transactional
    public ClienteResponse actualizarDireccion(Long id, String direccion) {
        Cliente c = obtener(id);
        c.setDireccion(direccion.trim());
        return ClienteResponse.de(clientes.save(c));
    }

    /** Registra un cliente con los datos que devolvió RENIEC o SUNAT (CU05 4, CU06 4). */
    Cliente registrarDesdeFuente(TipoDocumento tipo, String numero, String nombre, String direccion,
                                 Cliente.OrigenDatos origen, Long empleadoId) {
        Cliente c = new Cliente();
        c.setTipoDocumento(tipo);
        c.setNumeroDocumento(numero);
        c.setNombreRazonSocial(nombre.trim().replaceAll("\\s+", " "));
        c.setDireccion(direccion);
        c.setOrigenDatos(origen);
        c.setRegistradoPor(empleadoId);
        return clientes.save(c);
    }

    Optional<Cliente> buscarPorDocumento(TipoDocumento tipo, String numero) {
        return clientes.findByTipoDocumentoAndNumeroDocumento(tipo, numero);
    }

    /** Nombres genéricos que no identifican a nadie (PS3-10). Se comparan sin mayúsculas, tildes ni espacios dobles. */
    private static final Set<String> NOMBRES_GENERICOS = Set.of("cliente varios", "clientes varios", "varios", "publico general");

    static boolean esNombreGenerico(String nombre) {
        return NOMBRES_GENERICOS.contains(ReglasInventario.normalizar(nombre));
    }

    Cliente obtener(Long id) {
        return clientes.findById(id)
                .orElseThrow(() -> new NegocioException(HttpStatus.BAD_REQUEST, "El cliente seleccionado no existe"));
    }
}
