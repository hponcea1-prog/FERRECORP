package com.ferrecorp.service;

import com.ferrecorp.dto.Dtos.RegistroSedeRequest;
import com.ferrecorp.dto.Dtos.SedeResponse;
import com.ferrecorp.model.Sede;
import com.ferrecorp.repository.SedeRepository;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Registro y listado de sedes (C09). */
@Service
public class SedeService {

    private final SedeRepository sedes;
    private final com.ferrecorp.repository.SerieComprobanteRepository series;

    public SedeService(SedeRepository sedes, com.ferrecorp.repository.SerieComprobanteRepository series) {
        this.sedes = sedes;
        this.series = series;
    }

    @Transactional(readOnly = true)
    public List<SedeResponse> listar() {
        return sedes.findAllByOrderByNombreAsc().stream().map(SedeResponse::de).toList();
    }

    /**
     * Sede sobre la que trabaja el empleado (PS2-5, C21).
     * El Encargado de una sede siempre trabaja en la suya; el general debe elegir una sede activa.
     */
    @Transactional(readOnly = true)
    public Sede resolverSede(EmpleadoAutenticado actor, Long sedeId) {
        Long id;
        if (actor.esGeneral()) {
            if (sedeId == null) {
                throw new NegocioException(HttpStatus.BAD_REQUEST, "Seleccione la sede");
            }
            id = sedeId;
        } else {
            if (sedeId != null && !sedeId.equals(actor.sedeId())) {
                throw new NegocioException(HttpStatus.FORBIDDEN, "Solo puede trabajar con su sede");
            }
            id = actor.sedeId();
        }
        return sedes.findById(id)
                .filter(Sede::isActivo)
                .orElseThrow(() -> new NegocioException(HttpStatus.BAD_REQUEST, "La sede seleccionada no existe o está inactiva"));
    }

    /** Solo el Encargado de todas las sedes registra sedes nuevas (T3). */
    @Transactional
    public SedeResponse registrar(RegistroSedeRequest datos, EmpleadoAutenticado encargado) {
        if (!encargado.esGeneral()) {
            throw new NegocioException(HttpStatus.FORBIDDEN, "Solo el Encargado general puede registrar sedes");
        }
        String nombre = datos.nombre().trim();
        if (sedes.existsByNombreIgnoreCase(nombre)) {
            throw new NegocioException(HttpStatus.CONFLICT, "Ya existe una sede con ese nombre");
        }
        if (sedes.existsByCodigoEstablecimiento(datos.codigoEstablecimiento())) {
            throw new NegocioException(HttpStatus.CONFLICT, "Ya existe una sede con ese código de establecimiento");
        }

        Sede sede = new Sede();
        sede.setNombre(nombre);
        sede.setDireccion(datos.direccion().trim());
        sede.setCodigoEstablecimiento(datos.codigoEstablecimiento());
        sede.setActivo(true);
        Sede guardada = sedes.saveAndFlush(sede);
        series.crearSeriesDeSede(guardada.getId()); // PS4-1: B00N, F00N, BC0N, FC0N
        return SedeResponse.de(guardada);
    }
}
