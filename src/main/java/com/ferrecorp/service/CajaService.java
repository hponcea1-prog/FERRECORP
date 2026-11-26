package com.ferrecorp.service;

import com.ferrecorp.dto.CajaDtos.CajaRequest;
import com.ferrecorp.dto.CajaDtos.CajaResponse;
import com.ferrecorp.model.Caja;
import com.ferrecorp.model.Sede;
import com.ferrecorp.model.SesionCaja;
import com.ferrecorp.repository.CajaRepository;
import com.ferrecorp.repository.SesionCajaRepository;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Cajas físicas de cada sede, administradas por el Encargado (C09, HU4.1). */
@Service
public class CajaService {

    static final EnumSet<SesionCaja.Estado> EN_USO = EnumSet.of(SesionCaja.Estado.ABIERTA, SesionCaja.Estado.PAUSADA);

    private final CajaRepository cajas;
    private final SesionCajaRepository sesiones;
    private final SedeService sedeService;

    public CajaService(CajaRepository cajas, SesionCajaRepository sesiones, SedeService sedeService) {
        this.cajas = cajas;
        this.sesiones = sesiones;
        this.sedeService = sedeService;
    }

    /** Lista las cajas con quién las tiene abiertas. El Encargado de sede ve solo las suyas (PS4-11). */
    @Transactional(readOnly = true)
    public List<CajaResponse> listar(EmpleadoAutenticado actor) {
        List<Caja> lista = actor.esGeneral() ? cajas.findAllByOrderBySedeNombreAscNombreAsc()
                : cajas.findBySedeIdOrderByNombreAsc(actor.sedeId());
        if (lista.isEmpty()) {
            return List.of();
        }
        Map<Long, SesionCaja> enUso = sesiones.findByCajaIdInAndEstadoIn(lista.stream().map(Caja::getId).toList(), EN_USO)
                .stream().collect(Collectors.toMap(s -> s.getCaja().getId(), Function.identity()));
        return lista.stream().map(c -> {
            SesionCaja s = enUso.get(c.getId());
            return new CajaResponse(c.getId(), c.getSede().getId(), c.getSede().getNombre(), c.getNombre(), c.isActivo(),
                    s == null ? null : s.getCajero().getNombres(), s == null ? null : s.getEstado());
        }).toList();
    }

    @Transactional
    public CajaResponse registrar(CajaRequest datos, EmpleadoAutenticado actor) {
        Sede sede = sedeService.resolverSede(actor, datos.sedeId());
        String nombre = datos.nombre().trim();
        if (cajas.existsBySedeIdAndNombreIgnoreCase(sede.getId(), nombre)) {
            throw new NegocioException(HttpStatus.CONFLICT, "Ya existe una caja con ese nombre en la sede");
        }
        Caja c = new Caja();
        c.setSede(sede);
        c.setNombre(nombre);
        c.setActivo(true);
        c = cajas.save(c);
        return new CajaResponse(c.getId(), sede.getId(), sede.getNombre(), c.getNombre(), true, null, null);
    }

    /** Activa o desactiva una caja. No se puede desactivar mientras alguien la usa. */
    @Transactional
    public CajaResponse cambiarEstado(Long id, boolean activo, EmpleadoAutenticado actor) {
        Caja c = cajas.findById(id)
                .filter(x -> actor.esGeneral() || Objects.equals(x.getSede().getId(), actor.sedeId()))
                .orElseThrow(() -> new NegocioException(HttpStatus.NOT_FOUND, "Caja no encontrada"));
        if (!activo && !sesiones.findByCajaIdInAndEstadoIn(List.of(id), EN_USO).isEmpty()) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "No se puede desactivar: la caja está abierta");
        }
        c.setActivo(activo);
        cajas.save(c);
        return new CajaResponse(c.getId(), c.getSede().getId(), c.getSede().getNombre(), c.getNombre(), activo, null, null);
    }
}
