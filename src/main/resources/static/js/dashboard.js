// FERRECORP · Dashboard del dueño (Sprint 7, C30): resumen, ingresos, tendencia, productos, horas y alertas.
"use strict";

(function () {
    if (!window.Panel || window.Panel.yo.rol !== "ENCARGADO") return;
    const { esGeneral, avisar } = window.Panel;
    const $ = (id) => document.getElementById(id);
    const vista = $("vista-dashboard");

    // ---------- Formatos ----------
    const nf2 = new Intl.NumberFormat("es-PE", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
    const nf0 = new Intl.NumberFormat("es-PE", { maximumFractionDigits: 0 });
    const nf1 = new Intl.NumberFormat("es-PE", { minimumFractionDigits: 1, maximumFractionDigits: 1 });
    const soles = (v) => { const n = Number(v || 0); return (n < 0 ? "-S/ " : "S/ ") + nf2.format(Math.abs(n)); };
    const entero = (v) => nf0.format(Number(v || 0));
    const pct = (v) => v === null || v === undefined ? "—" : nf1.format(Number(v)) + " %";
    const MESES = ["ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic"];
    const DIAS = ["Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom"];
    const NOMBRES = { EFECTIVO: "Efectivo", YAPE: "Yape", TARJETA: "Tarjeta", BOLETA: "Boleta", FACTURA: "Factura" };
    const fecha = (iso) => { const [a, m, d] = iso.split("-"); return `${d}/${m}/${a}`; };
    const fechaCorta = (iso) => { const [, m, d] = iso.split("-"); return `${d}/${m}`; };
    const hoy = () => new Date(Date.now() - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 10);
    const menosDias = (iso, n) => { const f = new Date(iso + "T12:00:00"); f.setDate(f.getDate() - n); return f.toISOString().slice(0, 10); };

    // ---------- Estado ----------
    let listo = false;
    let modo = "mes";
    let agrupar = "SEDE";
    let pestanaProductos = "top";
    let medida = "ventas";
    let datosHoras = [];
    let csvIngresos = null;
    let csvProductos = null;

    function parametros() {
        const q = new URLSearchParams({ desde: $("db-desde").value, hasta: $("db-hasta").value });
        if (esGeneral && $("db-sede").value) q.set("sedeId", $("db-sede").value);
        return q;
    }

    function fijarPeriodo(nuevo) {
        modo = nuevo;
        vista.querySelectorAll("[data-periodo]").forEach(b => b.classList.toggle("activo", b.dataset.periodo === modo));
        const h = hoy();
        if (modo === "hoy") { $("db-desde").value = h; $("db-hasta").value = h; }
        if (modo === "semana") { $("db-desde").value = menosDias(h, 6); $("db-hasta").value = h; }
        if (modo === "mes") { $("db-desde").value = h.slice(0, 8) + "01"; $("db-hasta").value = h; }
    }

    async function preparar() {
        if (!listo) {
            fijarPeriodo("mes"); // PS7-5
            const sel = $("db-sede");
            if (esGeneral) {
                const sedes = (await api("/api/sedes")).filter(s => s.activo);
                sel.replaceChildren(new Option("Todas las sedes", ""), ...sedes.map(s => new Option(s.nombre, s.id)));
            }
            sel.hidden = !esGeneral; // PS7-1: el Encargado de sede ve solo la suya
            listo = true;
        }
        cargarTodo();
    }

    function cargarTodo() {
        if (!$("db-desde").value || !$("db-hasta").value) return;
        cargarResumen();
        cargarTendencia();
        cargarAlertas();
        cargarIngresos();
        cargarProductos();
        cargarHoras();
    }

    async function seguro(fn) {
        try { await fn(); } catch (err) { avisar(err.message, "error"); }
    }

    // ---------- HU7.1 · Tarjetas ----------
    // sube = true si subir es bueno (verde); false si subir es malo (gastos, pérdidas).
    const TARJETAS = [
        { k: "ventasConIgv", t: "Ventas (con IGV)", f: soles, sube: true, sub: c => `${entero(c.ventas)} venta(s)` },
        { k: "ingresos", t: "Ingresos sin IGV", f: soles, sube: true, sub: () => "Lo vendido menos devoluciones" },
        { k: "ventas", t: "N.º de ventas", f: entero, sube: true, sub: () => "Ventas completadas" },
        { k: "ticketPromedio", t: "Ticket promedio", f: soles, sube: true, sub: () => "Por venta, con IGV" },
        { k: "margen", t: "Margen bruto", f: soles, sube: true, sub: c => `${pct(c.margenPct)} de los ingresos`, pp: "margenPct" },
        { k: "gastos", t: "Gastos", f: soles, sube: false, sub: () => "Sueldos, servicios, alquiler y otros" },
        { k: "ganancia", t: "Ganancia neta", f: soles, sube: true, sub: () => "Margen bruto − gastos", grande: true },
        {
            k: "perdidas", t: "Devoluciones y anulaciones", f: soles, sube: false,
            valor: c => Number(c.devolucionesConIgv) + Number(c.montoAnulado),
            sub: c => `${pct(c.perdidaPct)} de lo vendido · ${c.anuladas} anulada(s)`, pp: "perdidaPct", soloPp: true
        }
    ];

    function textoVariacion(v, actual, anterior, enPuntos) {
        if (v === null || v === undefined) {
            if (Number(anterior) === 0 && Number(actual) !== 0) return { texto: "nuevo", clase: "" };
            return { texto: "— sin datos antes", clase: "" };
        }
        const n = Number(v);
        const flecha = n > 0 ? "▲" : n < 0 ? "▼" : "=";
        return { texto: `${flecha} ${nf1.format(Math.abs(n))} ${enPuntos ? "pp" : "%"}`, n };
    }

    async function cargarResumen() {
        await seguro(async () => {
            const r = await api("/api/dashboard/resumen?" + parametros());
            const c = r.cifras, a = r.cifrasAnterior;
            $("db-periodo").textContent = `${r.sede} · del ${fecha(r.actual.desde)} al ${fecha(r.actual.hasta)}, `
                + `comparado con el ${fecha(r.anterior.desde)} al ${fecha(r.anterior.hasta)}`;
            $("db-tarjetas").replaceChildren(...TARJETAS.map(t => {
                const actual = t.valor ? t.valor(c) : c[t.k];
                const anterior = t.valor ? t.valor(a) : a[t.k];
                const div = document.createElement("div");
                div.className = "db-tarjeta" + (t.grande ? " destacada" : "");
                const titulo = document.createElement("span");
                titulo.className = "db-titulo";
                titulo.textContent = t.t;
                const valor = document.createElement("strong");
                valor.className = "db-valor" + (Number(actual) < 0 ? " negativo" : "");
                valor.textContent = t.f(actual);
                const sub = document.createElement("span");
                sub.className = "db-sub";
                sub.textContent = t.sub(c);
                // Variación: en % del valor, o en puntos (pp) para los porcentajes.
                const v = t.soloPp ? textoVariacion(r.variacion[t.pp], c[t.pp], a[t.pp], true)
                    : textoVariacion(t.k === "perdidas" ? null : r.variacion[t.k], actual, anterior, false);
                const variacion = document.createElement("span");
                variacion.className = "db-var";
                if (v.n !== undefined && v.n !== 0) variacion.classList.add((v.n > 0) === t.sube ? "positivo" : "negativo");
                variacion.textContent = v.texto + (v.n !== undefined ? " vs. antes" : "");
                variacion.title = "Periodo anterior: " + t.f(anterior);
                div.append(titulo, valor, sub, variacion);
                return div;
            }));
            $("db-plazo").hidden = r.ventasEnPlazo === 0;
            $("db-plazo").textContent = `${r.ventasEnPlazo} venta(s) siguen dentro del plazo de devolución: las cifras pueden cambiar.`;
        });
    }

    // ---------- HU7.3 · Tendencia ----------
    async function cargarTendencia() {
        await seguro(async () => {
            const r = await api("/api/dashboard/tendencia?" + parametros());
            const etiqueta = (p) => r.agrupacion === "MES" ? `${MESES[Number(p.inicio.slice(5, 7)) - 1]} ${p.inicio.slice(2, 4)}`
                : fechaCorta(p.inicio);
            const detalle = (p) => (r.agrupacion === "DIA" ? fecha(p.inicio)
                : r.agrupacion === "SEMANA" ? "Semana del " + fecha(p.inicio)
                    : etiqueta(p)) + ` · ${p.ventas} venta(s)`;
            const puntos = r.puntos.map(p => ({
                etiqueta: etiqueta(p), detalle: detalle(p), valores: [Number(p.ingresos), Number(p.margen)]
            }));
            Graficos.lineas($("db-tendencia"), puntos,
                [{ nombre: "Ingresos", clase: "s-ingresos" }, { nombre: "Margen bruto", clase: "s-margen" }], soles);
            $("db-tendencia-nota").textContent = { DIA: "Por día.", SEMANA: "Por semana (de lunes a domingo).", MES: "Por mes." }[r.agrupacion]
                + " Pase el mouse sobre un punto para ver sus valores.";
        });
    }

    // ---------- HU7.8 · Alertas ----------
    async function cargarAlertas() {
        await seguro(async () => {
            const lista = await api("/api/dashboard/alertas?" + parametros());
            const ul = $("db-alertas");
            if (!lista.length) {
                const li = document.createElement("li");
                li.className = "alerta-todo-bien";
                li.textContent = "Todo en orden: nada urgente por revisar.";
                ul.replaceChildren(li);
                return;
            }
            ul.replaceChildren(...lista.map(a => {
                const li = document.createElement("li");
                li.className = "nivel-" + a.nivel;
                const b = document.createElement("button");
                b.type = "button";
                b.textContent = a.texto;
                b.title = "Abrir " + a.vista;
                b.addEventListener("click", () => window.Panel.ir(a.vista));
                li.appendChild(b);
                return li;
            }));
        });
    }

    // ---------- Tablas y CSV ----------
    // columnas: [{ t: título, k: clave o función, tipo: "texto"|"soles"|"num"|"pct"|"fecha" }]
    function valorDe(fila, c) {
        return typeof c.k === "function" ? c.k(fila) : fila[c.k];
    }
    function formatear(v, tipo) {
        if (v === null || v === undefined) return tipo === "fecha" ? "Nunca" : "—";
        if (tipo === "soles") return soles(v);
        if (tipo === "num") return entero(v);
        if (tipo === "pct") return pct(v);
        if (tipo === "fecha") return fecha(String(v).slice(0, 10));
        return String(v);
    }

    function tabla(columnas, filas, vacio) {
        const caja = document.createElement("div");
        caja.className = "tabla-caja";
        if (!filas.length) {
            const d = document.createElement("div");
            d.className = "vacio";
            d.textContent = vacio;
            caja.appendChild(d);
            return caja;
        }
        const t = document.createElement("table");
        const tr = document.createElement("tr");
        columnas.forEach(c => {
            const th = document.createElement("th");
            th.textContent = c.t;
            if (c.tipo && c.tipo !== "texto" && c.tipo !== "fecha") th.className = "num";
            tr.appendChild(th);
        });
        const thead = document.createElement("thead");
        thead.appendChild(tr);
        const tbody = document.createElement("tbody");
        filas.forEach(f => {
            const fila = document.createElement("tr");
            columnas.forEach(c => {
                const td = document.createElement("td");
                const v = valorDe(f, c);
                td.textContent = formatear(v, c.tipo);
                if (c.tipo && c.tipo !== "texto" && c.tipo !== "fecha") td.classList.add("num");
                if ((c.tipo === "soles" || c.tipo === "pct") && Number(v) < 0) td.classList.add("negativo");
                if (c.mono) td.classList.add("mono");
                fila.appendChild(td);
            });
            tbody.appendChild(fila);
        });
        t.append(thead, tbody);
        caja.appendChild(t);
        return caja;
    }

    /** CSV como el reporte mensual (PS6-9): «;», coma decimal y UTF-8 con BOM. */
    function csv(columnas, filas) {
        const celda = (v, tipo) => {
            if (v === null || v === undefined) return "";
            if (tipo === "soles" || tipo === "pct") return Number(v).toFixed(tipo === "pct" ? 1 : 2).replace(".", ",");
            const s = String(v);
            return /[;"\n]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s;
        };
        const lineas = [columnas.map(c => c.t).join(";")]
            .concat(filas.map(f => columnas.map(c => celda(valorDe(f, c), c.tipo)).join(";")));
        return "﻿" + lineas.join("\r\n");
    }

    function descargar(contenido, nombre) {
        if (!contenido) { avisar("No hay datos para descargar", "error"); return; }
        const a = document.createElement("a");
        a.href = URL.createObjectURL(new Blob([contenido], { type: "text/csv;charset=utf-8" }));
        a.download = nombre;
        document.body.appendChild(a);
        a.click();
        a.remove();
        setTimeout(() => URL.revokeObjectURL(a.href), 1000);
    }
    const sufijo = () => `${$("db-desde").value}_${$("db-hasta").value}`;

    // ---------- HU7.2 · Ingresos por grupo ----------
    const COLS_INGRESOS = [
        { t: "Nombre", k: f => NOMBRES[f.nombre] || f.nombre },
        { t: "Ventas", k: "ventas", tipo: "num" },
        { t: "Ventas con IGV", k: "ventasConIgv", tipo: "soles" },
        { t: "Ingresos sin IGV", k: "ingresos", tipo: "soles" },
        { t: "Margen bruto", k: "margen", tipo: "soles" },
        { t: "Ticket promedio", k: "ticketPromedio", tipo: "soles" },
        { t: "% de ingresos", k: "porcentaje", tipo: "pct" }
    ];

    async function cargarIngresos() {
        await seguro(async () => {
            const q = parametros();
            q.set("agrupar", agrupar);
            const filas = await api("/api/dashboard/ingresos?" + q);
            Graficos.barras($("db-barras"), filas.map(f => ({
                nombre: NOMBRES[f.nombre] || f.nombre, valor: Number(f.ingresos),
                detalle: `${NOMBRES[f.nombre] || f.nombre}: ${soles(f.ingresos)} sin IGV · ${f.ventas} venta(s) · ${pct(f.porcentaje)}`
            })), soles);
            $("db-tabla-ingresos").replaceChildren(tabla(COLS_INGRESOS, filas, "No hay ventas en este periodo."));
            csvIngresos = filas.length ? csv(COLS_INGRESOS, filas) : null;
        });
    }

    // ---------- HU7.5 a HU7.7 · Productos ----------
    const COLS_PRODUCTO = [
        { t: "Código", k: "codigo", mono: true },
        { t: "Producto", k: f => f.nombre + (f.activo ? "" : " (de baja)") },
        { t: "Unidades", k: "unidades", tipo: "num" },
        { t: "Ingresos sin IGV", k: "ingresos", tipo: "soles" },
        { t: "Costo", k: "costo", tipo: "soles" },
        { t: "Ganancia", k: "ganancia", tipo: "soles" },
        { t: "Margen", k: "margenPct", tipo: "pct" },
        { t: "% de ingresos", k: "porcentaje", tipo: "pct" }
    ];
    const COLS_SIN_VENTAS = [
        { t: "Código", k: "codigo", mono: true },
        { t: "Producto", k: "nombre" },
        { t: "Stock", k: "stock", tipo: "num" },
        { t: "Capital inmovilizado", k: "capital", tipo: "soles" },
        { t: "Última venta", k: "ultimaVenta", tipo: "fecha" }
    ];
    const COLS_VENDIDOS = [
        { t: "Código", k: "codigo", mono: true },
        { t: "Producto", k: "nombre" },
        { t: "Unidades", k: "unidades", tipo: "num" },
        { t: "Precio prom. sin IGV", k: "precioPromedio", tipo: "soles" },
        { t: "Costo prom.", k: "costoPromedio", tipo: "soles" },
        { t: "Pérdida por unidad", k: "perdidaUnidad", tipo: "soles" },
        { t: "Pérdida total", k: "perdidaTotal", tipo: "soles" }
    ];
    const COLS_PRECIOS = [
        { t: "Código", k: "codigo", mono: true },
        { t: "Producto", k: "nombre" },
        { t: "Sede", k: "sede" },
        { t: "Precio venta sin IGV", k: "precioVenta", tipo: "soles" },
        { t: "Mayorista sin IGV", k: "precioMayorista", tipo: "soles" },
        { t: "Costo promedio", k: "costo", tipo: "soles" },
        { t: "Pérdida por unidad", k: "perdidaUnidad", tipo: "soles" }
    ];

    async function cargarProductos() {
        $("db-orden").hidden = pestanaProductos !== "top";
        $("db-dias").hidden = pestanaProductos !== "sin-ventas";
        const destino = $("db-productos");
        const nota = $("db-productos-nota");
        await seguro(async () => {
            if (pestanaProductos === "top" || pestanaProductos === "menos") {
                const q = parametros();
                if (pestanaProductos === "top") q.set("orden", $("db-orden").value);
                const filas = await api(`/api/dashboard/productos/${pestanaProductos}?` + q);
                nota.textContent = pestanaProductos === "top"
                    ? "Los 10 productos que más se vendieron en el periodo, sin contar lo devuelto."
                    : "Los 10 productos activos que menos se vendieron, incluidos los que no se vendieron nada.";
                destino.replaceChildren(tabla(COLS_PRODUCTO, filas, "No hay ventas en este periodo."));
                csvProductos = filas.length ? csv(COLS_PRODUCTO, filas) : null;
            } else if (pestanaProductos === "sin-ventas") {
                const q = new URLSearchParams({ dias: $("db-dias").value });
                if (esGeneral && $("db-sede").value) q.set("sedeId", $("db-sede").value);
                const filas = await api("/api/dashboard/productos/sin-ventas?" + q);
                const capital = filas.reduce((s, f) => s + Number(f.capital), 0);
                nota.textContent = `Productos con stock y sin ventas en los últimos ${$("db-dias").value} días. `
                    + `Dinero inmovilizado: ${soles(capital)} (stock × costo promedio). No depende del periodo elegido arriba.`;
                destino.replaceChildren(tabla(COLS_SIN_VENTAS, filas, "Todos los productos con stock se vendieron en este plazo."));
                csvProductos = filas.length ? csv(COLS_SIN_VENTAS, filas) : null;
            } else {
                const r = await api("/api/dashboard/productos/margen-negativo?" + parametros());
                nota.textContent = "Arriba, lo que se vendió por debajo del costo en el periodo. Abajo, los precios de hoy "
                    + "que ya están por debajo del costo promedio de alguna sede (se corrigen en Productos).";
                const t1 = document.createElement("h4");
                t1.className = "db-subtitulo";
                t1.textContent = "Vendidos por debajo del costo";
                const t2 = document.createElement("h4");
                t2.className = "db-subtitulo";
                t2.textContent = "Precios actuales por debajo del costo";
                destino.replaceChildren(t1, tabla(COLS_VENDIDOS, r.vendidos, "Nada se vendió por debajo del costo en este periodo."),
                    t2, tabla(COLS_PRECIOS, r.precios, "Ningún precio está por debajo del costo."));
                const partes = [];
                if (r.vendidos.length) partes.push(csv(COLS_VENDIDOS, r.vendidos));
                if (r.precios.length) partes.push(csv(COLS_PRECIOS, r.precios).replace("﻿", ""));
                csvProductos = partes.length ? (partes[0].startsWith("﻿") ? "" : "﻿") + partes.join("\r\n\r\n") : null;
            }
        });
    }

    // ---------- HU7.4 · Horas punta ----------
    async function cargarHoras() {
        await seguro(async () => {
            datosHoras = await api("/api/dashboard/horas?" + parametros());
            pintarHoras();
        });
    }

    function pintarHoras() {
        const caja = $("db-horas");
        if (!datosHoras.length) {
            const d = document.createElement("div");
            d.className = "vacio";
            d.textContent = "No hay ventas en este periodo.";
            caja.replaceChildren(d);
            return;
        }
        const valor = (c) => medida === "ventas" ? c.ventas : Number(c.ventasConIgv);
        const horas = datosHoras.map(c => c.hora);
        const desde = Math.min(8, ...horas), hasta = Math.max(20, ...horas);
        const max = Math.max(...datosHoras.map(valor));
        const mapa = new Map(datosHoras.map(c => [c.dia + "-" + c.hora, c]));

        const t = document.createElement("table");
        t.className = "calor";
        const cab = document.createElement("tr");
        cab.appendChild(document.createElement("th"));
        for (let h = desde; h <= hasta; h++) {
            const th = document.createElement("th");
            th.textContent = String(h).padStart(2, "0");
            cab.appendChild(th);
        }
        const thead = document.createElement("thead");
        thead.appendChild(cab);
        const tbody = document.createElement("tbody");
        DIAS.forEach((nombre, d) => {
            const tr = document.createElement("tr");
            const th = document.createElement("th");
            th.textContent = nombre;
            tr.appendChild(th);
            for (let h = desde; h <= hasta; h++) {
                const c = mapa.get(d + "-" + h);
                const td = document.createElement("td");
                const v = c ? valor(c) : 0;
                td.className = "calor-" + (v === 0 ? 0 : Math.min(4, Math.ceil(v / max * 4)));
                td.title = `${nombre} ${String(h).padStart(2, "0")}:00 – ${String(h + 1).padStart(2, "0")}:00 · `
                    + (c ? `${c.ventas} venta(s), ${soles(c.ventasConIgv)}` : "sin ventas");
                if (c) td.textContent = medida === "ventas" ? c.ventas : nf0.format(Number(c.ventasConIgv));
                tr.appendChild(td);
            }
            tbody.appendChild(tr);
        });
        t.append(thead, tbody);
        caja.replaceChildren(t);
    }

    // ---------- Eventos ----------
    vista.querySelectorAll("[data-periodo]").forEach(b => b.addEventListener("click", () => {
        fijarPeriodo(b.dataset.periodo);
        if (modo !== "rango") cargarTodo(); else $("db-desde").focus();
    }));
    ["db-desde", "db-hasta"].forEach(id => $(id).addEventListener("change", () => fijarPeriodo("rango")));
    $("db-filtros").addEventListener("submit", (e) => { e.preventDefault(); cargarTodo(); });
    $("db-sede").addEventListener("change", cargarTodo);

    vista.querySelectorAll("[data-agrupar]").forEach(b => b.addEventListener("click", () => {
        agrupar = b.dataset.agrupar;
        vista.querySelectorAll("[data-agrupar]").forEach(x => x.classList.toggle("activa", x === b));
        cargarIngresos();
    }));
    vista.querySelectorAll("[data-producto]").forEach(b => b.addEventListener("click", () => {
        pestanaProductos = b.dataset.producto;
        vista.querySelectorAll("[data-producto]").forEach(x => x.classList.toggle("activa", x === b));
        cargarProductos();
    }));
    $("db-orden").addEventListener("change", cargarProductos);
    $("db-dias").addEventListener("change", cargarProductos);
    vista.querySelectorAll("[data-medida]").forEach(b => b.addEventListener("click", () => {
        medida = b.dataset.medida;
        vista.querySelectorAll("[data-medida]").forEach(x => x.classList.toggle("activo", x === b));
        pintarHoras();
    }));
    $("db-csv-ingresos").addEventListener("click", () =>
        descargar(csvIngresos, `ferrecorp-ingresos-${agrupar.toLowerCase()}-${sufijo()}.csv`));
    $("db-csv-productos").addEventListener("click", () =>
        descargar(csvProductos, `ferrecorp-productos-${pestanaProductos}-${sufijo()}.csv`));

    // El Encargado de sede solo ve su sede (PS7-1): la pestaña «Sede» tendría una sola fila, así que se oculta.
    if (!esGeneral) {
        const pSede = vista.querySelector("[data-agrupar='SEDE']");
        pSede.hidden = true;
        agrupar = "VENDEDOR";
        vista.querySelector("[data-agrupar='VENDEDOR']").classList.add("activa");
        pSede.classList.remove("activa");
    }

    window.Modulos = window.Modulos || {};
    window.Modulos.dashboard = preparar;
})();
