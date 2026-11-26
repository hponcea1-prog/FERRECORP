package com.ferrecorp.service;

import com.ferrecorp.dto.FinanzasDtos.GastoRequest;
import com.ferrecorp.dto.FinanzasDtos.GastoResponse;
import com.ferrecorp.model.Empleado;
import com.ferrecorp.model.Gasto;
import com.ferrecorp.model.Sede;
import com.ferrecorp.repository.EmpleadoRepository;
import com.ferrecorp.repository.GastoRepository;
import com.ferrecorp.security.EmpleadoAutenticado;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;

/** Gastos operativos del módulo de Finanzas (D4, C15, PS6-7). */
@Service
public class GastoService {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    private final GastoRepository gastos;
    private final EmpleadoRepository empleados;
    private final SedeService sedeService;

    public GastoService(GastoRepository gastos, EmpleadoRepository empleados, SedeService sedeService) {
        this.gastos = gastos;
        this.empleados = empleados;
        this.sedeService = sedeService;
    }

    @Transactional
    public GastoResponse registrar(GastoRequest d, EmpleadoAutenticado encargado) {
        Sede sede = sedeService.resolverSede(encargado, d.sedeId()); // el Encargado de sede, solo en la suya
        if (d.fecha().isAfter(LocalDate.now(LIMA))) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "La fecha del gasto no puede ser futura");
        }
        Empleado pagado = null;
        if (d.categoria() == Gasto.Categoria.SUELDOS) {
            if (d.empleadoPagadoId() == null) {
                throw new NegocioException(HttpStatus.BAD_REQUEST, "Seleccione el empleado al que se pagó el sueldo");
            }
            pagado = empleados.findById(d.empleadoPagadoId())
                    .filter(e -> e.getSede() == null || Objects.equals(e.getSede().getId(), sede.getId()))
                    .orElseThrow(() -> new NegocioException(HttpStatus.BAD_REQUEST, "El empleado no existe o es de otra sede"));
        }
        Gasto g = new Gasto();
        g.setSede(sede);
        g.setFecha(d.fecha());
        g.setCategoria(d.categoria());
        g.setMonto(d.monto());
        g.setDescripcion(d.descripcion().trim());
        g.setEmpleadoId(encargado.id());
        g.setEmpleadoPagado(pagado);
        return GastoResponse.de(gastos.save(g));
    }

    /** Lista del periodo (por defecto, el mes actual). El Encargado de sede ve solo su sede. */
    @Transactional(readOnly = true)
    public List<GastoResponse> listar(LocalDate desde, LocalDate hasta, Long sedeId, Gasto.Categoria categoria,
                                      EmpleadoAutenticado actor) {
        LocalDate hoy = LocalDate.now(LIMA);
        LocalDate d = desde == null ? hoy.withDayOfMonth(1) : desde;
        LocalDate h = hasta == null ? hoy : hasta;
        Long sede = actor.esGeneral() ? sedeId : actor.sedeId();
        return gastos.buscar(d, h, sede, categoria).stream().map(GastoResponse::de).toList();
    }

    /** PS6-7: los gastos no se borran; se anulan con motivo y dejan de sumar. */
    @Transactional
    public GastoResponse anular(Long id, String motivo, EmpleadoAutenticado actor) {
        Gasto g = gastos.findById(id)
                .filter(x -> actor.esGeneral() || Objects.equals(x.getSede().getId(), actor.sedeId()))
                .orElseThrow(() -> new NegocioException(HttpStatus.NOT_FOUND, "Gasto no encontrado"));
        if (g.isAnulado()) {
            throw new NegocioException(HttpStatus.CONFLICT, "El gasto ya está anulado");
        }
        g.anular(motivo.trim(), actor.id());
        return GastoResponse.de(gastos.save(g));
    }
}
