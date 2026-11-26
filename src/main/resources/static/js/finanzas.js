// FERRECORP · Finanzas (Sprint 6): ganancia del periodo (RF32, D4), gastos (C15) y reporte mensual (C17).
"use strict";

(function () {
    if (!window.Panel || window.Panel.yo.rol !== "ENCARGADO") return;
    const { esGeneral, avisar } = window.Panel;
    const $ = (id) => document.getElementById(id);
    const soles = (v) => "S/ " + Number(v || 0).toFixed(2);
    const hoy = () => new Date(Date.now() - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 10);
    const CATEGORIAS = { SUELDOS: "Sueldos", SERVICIOS_BASICOS: "Servicios básicos", ALQUILER: "Alquiler", OTROS: "Otros" };
    const TIPOS = { BOLETA: "Boleta", FACTURA: "Factura", NOTA_CREDITO: "Nota de crédito" };
    const SUNAT = { ACEPTADO: "Aceptado", PENDIENTE_ENVIO: "Pendiente", RECHAZADO: "Rechazado" };

    function td(texto, clase) {
        const c = document.createElement("td");
        c.textContent = texto;
        if (clase) c.className = clase;
        return c;
    }
    function alerta(id, mensaje) {
        $(id).textContent = mensaje || "";
        $(id).hidden = !mensaje;
    }

    // ---------- Pestañas y sedes ----------
    document.querySelectorAll("#vista-finanzas .pestana").forEach(b => b.addEventListener("click", () => {
        document.querySelectorAll("#vista-finanzas .pestana").forEach(x => x.classList.toggle("activa", x === b));
        document.querySelectorAll("#vista-finanzas .pestana-cuerpo").forEach(c => c.hidden = c.id !== b.dataset.pestana);
        ({ "fin-resumen": cargarResumen, "fin-gastos": cargarGastos, "fin-reporte": cargarReporte })[b.dataset.pestana]();
    }));

    let listo = false;
    let sedes = [];
    async function preparar() {
        if (!listo) {
            const primeroDelMes = hoy().slice(0, 8) + "01";
            $("fr-desde").value = primeroDelMes; $("fr-hasta").value = hoy();
            $("fg-desde").value = primeroDelMes; $("fg-hasta").value = hoy();
            $("rp-mes").value = hoy().slice(0, 7);
            if (esGeneral) sedes = (await api("/api/sedes")).filter(s => s.activo);
            document.querySelectorAll(".fin-sede").forEach(sel => {
                const esDialogo = sel.id === "gasto-sede";
                sel.replaceChildren(...(esDialogo ? [] : [new Option("Todas las sedes", "")]), ...sedes.map(s => new Option(s.nombre, s.id)));
                (esDialogo ? sel.closest(".campo") : sel).hidden = !esGeneral; // el Encargado de sede ve solo la suya
            });
            listo = true;
        }
        cargarResumen();
    }
    const sedeDe = (form) => esGeneral ? form.querySelector(".fin-sede").value : "";

    // ---------- Resumen: ganancia del periodo (PS6-8) ----------
    async function cargarResumen() {
        const q = new URLSearchParams({ desde: $("fr-desde").value, hasta: $("fr-hasta").value });
        const sede = sedeDe($("form-resumen"));
        if (sede) q.set("sedeId", sede);
        try {
            const r = await api("/api/finanzas/resumen?" + q);
            $("fr-ventas").textContent = r.ventas;
            $("fr-ingresos").textContent = soles(r.ingresos);
            $("fr-devoluciones").textContent = soles(r.devoluciones);
            $("fr-costo").textContent = soles(r.costoVendido);
            $("fr-margen").textContent = soles(r.margenBruto);
            Object.keys(CATEGORIAS).forEach(c => $("fr-" + c).textContent = soles(r.gastosPorCategoria[c]));
            $("fr-ganancia").textContent = soles(r.ganancia);
            $("fr-ganancia").className = "total" + (Number(r.ganancia) < 0 ? " negativo" : "");
            $("fr-plazo").hidden = r.ventasEnPlazo === 0;
            $("fr-plazo").textContent = `${r.ventasEnPlazo} venta(s) siguen dentro del plazo de devolución: la ganancia puede cambiar.`;
        } catch (err) {
            avisar(err.message, "error");
        }
    }
    $("form-resumen").addEventListener("submit", (e) => { e.preventDefault(); cargarResumen(); });

    // ---------- Gastos (C15, PS6-7) ----------
    async function cargarGastos() {
        const q = new URLSearchParams({ desde: $("fg-desde").value, hasta: $("fg-hasta").value });
        const sede = sedeDe($("form-buscar-gastos"));
        if (sede) q.set("sedeId", sede);
        if ($("fg-categoria").value) q.set("categoria", $("fg-categoria").value);
        try {
            const lista = await api("/api/finanzas/gastos?" + q);
            const cuerpo = $("tabla-gastos");
            cuerpo.replaceChildren();
            lista.forEach(g => {
                const tr = document.createElement("tr");
                const estado = document.createElement("td");
                const s = document.createElement("span");
                s.className = "estado " + (g.anulado ? "estado-baja" : "estado-activo");
                s.textContent = g.anulado ? "Anulado" : "Vigente";
                if (g.anulado) s.title = g.motivoAnulacion;
                estado.appendChild(s);
                const acc = document.createElement("td");
                if (!g.anulado) {
                    const b = document.createElement("button");
                    b.type = "button"; b.className = "btn-mini peligro"; b.textContent = "Anular";
                    b.addEventListener("click", () => anularGasto(g));
                    acc.appendChild(b);
                }
                const desc = g.descripcion + (g.empleadoPagado ? ` · ${g.empleadoPagado}` : "");
                tr.append(td(new Date(g.fecha + "T12:00:00").toLocaleDateString("es-PE")), td(g.sede), td(CATEGORIAS[g.categoria]),
                    td(desc), td(soles(g.monto), "num"), estado, acc);
                cuerpo.appendChild(tr);
            });
            $("gastos-vacio").hidden = lista.length > 0;
        } catch (err) {
            avisar(err.message, "error");
        }
    }
    $("form-buscar-gastos").addEventListener("submit", (e) => { e.preventDefault(); cargarGastos(); });

    let gastoPorAnular = null;
    function anularGasto(g) {
        gastoPorAnular = g;
        $("form-anular-gasto").reset();
        alerta("anular-gasto-alerta", "");
        $("anular-gasto-texto").textContent = `${CATEGORIAS[g.categoria]} · ${g.descripcion} · ${soles(g.monto)}`;
        $("dlg-anular-gasto").showModal();
        $("anular-gasto-motivo").focus();
    }
    $("form-anular-gasto").addEventListener("submit", async (e) => {
        e.preventDefault();
        const motivo = $("anular-gasto-motivo").value.trim();
        if (!motivo) { alerta("anular-gasto-alerta", "Ingrese el motivo de la anulación"); return; }
        try {
            await api(`/api/finanzas/gastos/${gastoPorAnular.id}/anular`, { method: "PATCH", body: { motivo } });
            $("dlg-anular-gasto").close();
            avisar("Gasto anulado");
            cargarGastos();
        } catch (err) {
            alerta("anular-gasto-alerta", err.message);
        }
    });

    let empleados = [];
    async function llenarEmpleados() {
        if (empleados.length === 0) empleados = (await api("/api/empleados")).filter(e => e.activo);
        const sedeId = esGeneral ? Number($("gasto-sede").value) : window.Panel.yo.sedeId;
        $("gasto-empleado").replaceChildren(new Option("Seleccione…", ""),
            ...empleados.filter(e => e.sedeId === sedeId || e.sedeId === null).map(e => new Option(e.nombres, e.id)));
    }
    function actualizarCategoria() {
        $("gasto-empleado-campo").hidden = $("gasto-categoria").value !== "SUELDOS";
    }
    $("gasto-categoria").addEventListener("change", actualizarCategoria);
    $("gasto-sede").addEventListener("change", llenarEmpleados);

    $("btn-nuevo-gasto").addEventListener("click", async () => {
        $("form-gasto").reset();
        alerta("gasto-alerta", "");
        $("gasto-fecha").value = hoy();
        $("gasto-fecha").max = hoy();
        actualizarCategoria();
        try { await llenarEmpleados(); } catch (err) { avisar(err.message, "error"); return; }
        $("dlg-gasto").showModal();
    });

    $("form-gasto").addEventListener("submit", async (e) => {
        e.preventDefault();
        const datos = {
            sedeId: esGeneral ? Number($("gasto-sede").value) : null,
            fecha: $("gasto-fecha").value,
            categoria: $("gasto-categoria").value,
            monto: $("gasto-monto").value === "" ? null : Number($("gasto-monto").value),
            descripcion: $("gasto-desc").value.trim(),
            empleadoPagadoId: $("gasto-categoria").value === "SUELDOS" && $("gasto-empleado").value ? Number($("gasto-empleado").value) : null
        };
        if (!datos.fecha || !datos.monto || !datos.descripcion) { alerta("gasto-alerta", "Complete la fecha, el monto y la descripción"); return; }
        if (datos.categoria === "SUELDOS" && !datos.empleadoPagadoId) { alerta("gasto-alerta", "Seleccione el empleado al que se pagó el sueldo"); return; }
        try {
            await api("/api/finanzas/gastos", { method: "POST", body: datos });
            $("dlg-gasto").close();
            avisar(`Gasto registrado: ${CATEGORIAS[datos.categoria]} ${soles(datos.monto)}`);
            cargarGastos();
        } catch (err) {
            alerta("gasto-alerta", err.message);
        }
    });

    // ---------- Reporte mensual (C17, PS6-9) ----------
    function parametrosReporte() {
        const [anio, mes] = $("rp-mes").value.split("-");
        const q = new URLSearchParams({ anio, mes: String(Number(mes)) });
        const sede = sedeDe($("form-reporte"));
        if (sede) q.set("sedeId", sede);
        return q;
    }
    async function cargarReporte() {
        try {
            const r = await api("/api/finanzas/reporte-mensual?" + parametrosReporte());
            const cuerpo = $("tabla-reporte");
            cuerpo.replaceChildren();
            r.filas.forEach(f => {
                const tr = document.createElement("tr");
                tr.append(td(new Date(f.fecha).toLocaleString("es-PE", { dateStyle: "short", timeStyle: "short" })),
                    td(TIPOS[f.tipo]), td(f.numero + (f.modifica ? ` → ${f.modifica}` : ""), "mono"),
                    td(`${f.clienteDocumento ? f.clienteDocumento + " · " : ""}${f.clienteNombre}`),
                    td(Number(f.gravada).toFixed(2), "num"), td(Number(f.igv).toFixed(2), "num"), td(Number(f.total).toFixed(2), "num"),
                    td(f.estado === "ANULADO" ? "Anulado" : "Emitido"), td(SUNAT[f.estadoSunat]));
                cuerpo.appendChild(tr);
            });
            $("rp-gravada").textContent = soles(r.totalGravada);
            $("rp-igv").textContent = soles(r.totalIgv);
            $("rp-total").textContent = soles(r.total);
            $("reporte-vacio").hidden = r.filas.length > 0;
        } catch (err) {
            avisar(err.message, "error");
        }
    }
    $("form-reporte").addEventListener("submit", (e) => { e.preventDefault(); cargarReporte(); });

    // Descarga con el token (un enlace directo no lo enviaría).
    $("btn-csv").addEventListener("click", async () => {
        try {
            const resp = await fetch("/api/finanzas/reporte-mensual.csv?" + parametrosReporte(),
                { headers: { "Authorization": "Bearer " + Sesion.token() } });
            if (!resp.ok) throw new Error("No se pudo generar el CSV");
            const renovado = resp.headers.get("X-Token-Renovado");
            if (renovado) sessionStorage.setItem("fc_token", renovado);
            const archivo = await resp.blob();
            const a = document.createElement("a");
            a.href = URL.createObjectURL(archivo);
            a.download = `ferrecorp-reporte-${$("rp-mes").value}.csv`;
            document.body.appendChild(a);
            a.click();
            a.remove();
            setTimeout(() => URL.revokeObjectURL(a.href), 1000);
        } catch (err) {
            avisar(err.message, "error");
        }
    });

    window.Modulos.finanzas = preparar;
})();
