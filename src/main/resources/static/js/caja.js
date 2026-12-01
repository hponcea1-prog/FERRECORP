// FERRECORP · caja, cobro, comprobante y ventas (Sprint 4): CU07, CU08, CU10, CU15, CU16, CU20–CU23, C08, C10, C14.
"use strict";

(function () {
    if (!window.Panel) return;
    const { esGeneral, avisar } = window.Panel;
    const $ = (id) => document.getElementById(id);
    const soles = (v) => v === null || v === undefined ? "—" : "S/ " + Number(v).toFixed(2);
    const fechaHora = (iso) => iso ? new Date(iso).toLocaleString("es-PE", { dateStyle: "short", timeStyle: "short" }) : "—";
    const hoyIso = () => new Date(Date.now() - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 10);
    const METODOS = { EFECTIVO: "Efectivo", YAPE: "Yape", TARJETA: "Tarjeta" };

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
    function duracion(minutos) {
        const h = Math.floor(minutos / 60), m = minutos % 60;
        return h > 0 ? `${h} h ${m} min` : `${m} min`;
    }
    function etiquetaPlazo(estado, minutos) {
        const s = document.createElement("span");
        s.className = "plazo plazo-" + estado;
        // C14 / PS6-5
        s.textContent = {
            EN_PLAZO: `EN PLAZO · quedan ${duracion(minutos)}`,
            DEVUELTA_PARCIAL: minutos > 0 ? `DEVUELTA PARCIAL · quedan ${duracion(minutos)}` : "DEVUELTA PARCIAL",
            DEVUELTA: "DEVUELTA",
            PLAZO_VENCIDO: "PLAZO VENCIDO",
            ANULADA: "ANULADA"
        }[estado] || estado;
        return s;
    }

    // ================= Comprobante impreso (CU10, C14) =================
    function mostrarComprobante(v) {
        const caja = $("comprobante-impreso");
        caja.replaceChildren();
        const linea = (texto, clase) => {
            const d = document.createElement("div");
            d.textContent = texto;
            if (clase) d.className = clase;
            caja.appendChild(d);
        };
        const hr = () => caja.appendChild(document.createElement("hr"));
        const fila = (tabla, a, b, clase = "") => {
            const tr = document.createElement("tr");
            const x = document.createElement("td"); x.textContent = a; x.className = clase;
            const y = document.createElement("td"); y.textContent = b; y.className = "der " + clase;
            tr.append(x, y);
            tabla.appendChild(tr);
        };

        linea(v.emisor.nombreComercial, "centro grande");
        linea(v.emisor.razonSocial, "centro");
        linea("RUC: " + v.emisor.ruc, "centro");
        linea(v.emisor.direccionFiscal, "centro pequeno");
        linea(`${v.sede} · ${v.sedeDireccion}`, "centro pequeno");
        hr();
        linea(v.tipoComprobante === "FACTURA" ? "FACTURA ELECTRÓNICA" : "BOLETA DE VENTA ELECTRÓNICA", "centro");
        linea(v.comprobante, "centro numero");
        linea("Fecha: " + fechaHora(v.fechaEmision));
        linea("Cliente: " + (v.clienteDocumento ? v.clienteDocumento : "—"));
        linea(v.clienteNombre);
        hr();
        const t = document.createElement("table");
        v.lineas.forEach(l => {
            const tr1 = document.createElement("tr");
            const c1 = document.createElement("td");
            c1.colSpan = 2;
            c1.textContent = `${l.codigo} ${l.descripcion}`; // C14: código de cada producto
            tr1.appendChild(c1);
            t.appendChild(tr1);
            fila(t, `  ${l.cantidad} x ${Number(l.precioUnitario).toFixed(2)}`, Number(l.importe).toFixed(2));
        });
        caja.appendChild(t);
        hr();
        const tot = document.createElement("table");
        fila(tot, "Op. gravada", Number(v.subtotal).toFixed(2));
        fila(tot, "IGV 18%", Number(v.igv).toFixed(2));
        fila(tot, "TOTAL S/", Number(v.total).toFixed(2), "grande");
        fila(tot, "Pago: " + METODOS[v.metodoPago] + (v.tipoTarjeta ? " " + v.tipoTarjeta.toLowerCase() : ""),
            v.metodoPago === "EFECTIVO" ? Number(v.montoRecibido).toFixed(2) : "");
        if (v.metodoPago === "EFECTIVO") fila(tot, "Vuelto", Number(v.vuelto).toFixed(2));
        if (v.numeroOperacion) fila(tot, "N.° operación", v.numeroOperacion);
        caja.appendChild(tot);
        hr();
        linea(`Ticket ${v.ticket} · Vendedor: ${v.vendedor}`, "pequeno");
        linea(`Cajero: ${v.cajero} · ${v.caja}`, "pequeno");
        if (v.estado === "ANULADA") {
            linea(`ANULADA: ${v.motivoAnulacion || ""}` + (v.notaCredito ? ` · Nota de crédito ${v.notaCredito}` : ""), "leyenda");
        } else {
            linea("Puede devolver hasta: " + fechaHora(v.fechaLimiteDevolucion), "leyenda"); // C14
        }
        if (v.estadoSunat === "PENDIENTE_ENVIO") linea("Comprobante pendiente de envío a SUNAT", "centro pequeno");

        // RNF17: estado ante SUNAT, fuera del impreso.
        const aviso = $("comprobante-sunat");
        aviso.hidden = false;
        aviso.className = "alerta " + (v.estadoSunat === "ACEPTADO" ? "alerta-ok" : v.estadoSunat === "RECHAZADO" ? "alerta-error" : "alerta-info");
        aviso.textContent = (v.estadoSunat === "ACEPTADO" ? "Aceptado por SUNAT"
            : v.estadoSunat === "RECHAZADO" ? "Rechazado por SUNAT" : "Pendiente de envío: se reintentará automáticamente")
            + (v.sunatDescripcion ? ` · ${v.sunatDescripcion}` : "")
            + (v.notaCredito ? ` · Nota de crédito ${v.notaCredito}: ${SUNAT[v.notaCreditoEstadoSunat] || ""}` : "");
        $("btn-pdf-comprobante").hidden = !v.enlacePdf;
        if (v.enlacePdf) $("btn-pdf-comprobante").href = v.enlacePdf;
        // CU24: solo el Encargado anula, y solo ventas completadas (CU16 2.1).
        ventaEnPantalla = v;
        const esEncargado = window.Panel.yo.rol === "ENCARGADO";
        const conDevoluciones = v.lineas.some(l => l.cantidadDevuelta > 0);
        // PS6-4: una venta con devoluciones ya no se anula.
        $("btn-anular-venta").hidden = !(esEncargado && v.estado === "COMPLETADA" && !conDevoluciones);
        // CU25 / D3: devolución solo dentro de las 48 h y con algo por devolver.
        $("btn-devolucion").hidden = !(esEncargado && v.estado === "COMPLETADA"
            && (v.estadoPlazo === "EN_PLAZO" || (v.estadoPlazo === "DEVUELTA_PARCIAL" && v.minutosRestantes > 0)));
        $("dlg-comprobante").showModal();
    }
    const SUNAT = { ACEPTADO: "Aceptado", PENDIENTE_ENVIO: "Pendiente de envío", RECHAZADO: "Rechazado" };
    let ventaEnPantalla = null;

    // ================= Anular venta (CU24, RF33, C17) =================
    $("btn-anular-venta").addEventListener("click", () => {
        if (!ventaEnPantalla) return;
        $("form-anular-venta").reset();
        alerta("anular-venta-alerta", "");
        $("anular-venta-num").textContent = `${ventaEnPantalla.comprobante} · ${soles(ventaEnPantalla.total)} · ${ventaEnPantalla.clienteNombre}`;
        $("dlg-anular-venta").showModal();
        $("anular-venta-motivo").focus();
    });
    $("form-anular-venta").addEventListener("submit", async (e) => {
        e.preventDefault();
        const motivo = $("anular-venta-motivo").value.trim();
        if (!motivo) { alerta("anular-venta-alerta", "Ingrese el motivo de la anulación"); return; } // CU24 2.1
        try {
            const v = await api(`/api/ventas/${ventaEnPantalla.id}/anular`, { method: "POST", body: { motivo } });
            $("dlg-anular-venta").close();
            $("dlg-comprobante").close();
            avisar(`Venta anulada · Nota de crédito ${v.notaCredito} (${SUNAT[v.notaCreditoEstadoSunat]})`);
            if (!$("vista-ventas").hidden) cargarVentas();
        } catch (err) {
            alerta("anular-venta-alerta", err.message);
        }
    });

    // ================= Devolución (CU25, RF34, RF38) =================
    $("btn-devolucion").addEventListener("click", () => {
        const v = ventaEnPantalla;
        if (!v) return;
        alerta("dev-alerta", "");
        $("dev-motivo").value = "";
        $("dev-venta").textContent = `${v.comprobante} · ${v.clienteNombre} · quedan ${duracion(v.minutosRestantes)} del plazo`;
        const cuerpo = $("dev-lineas");
        cuerpo.replaceChildren();
        v.lineas.forEach(l => {
            const tr = document.createElement("tr");
            const disponible = l.cantidad - l.cantidadDevuelta;
            const c = document.createElement("td");
            c.className = "num";
            const inp = document.createElement("input");
            inp.type = "number"; inp.min = "0"; inp.max = String(disponible); inp.value = "0"; inp.className = "cant-dev";
            inp.dataset.id = l.ventaDetalleId; inp.dataset.precio = l.precioUnitario; inp.dataset.max = disponible;
            inp.disabled = disponible === 0;
            inp.setAttribute("aria-label", "Cantidad a devolver de " + l.descripcion);
            inp.addEventListener("input", calcularDevolucion);
            c.appendChild(inp);
            tr.append(td(`${l.codigo} ${l.descripcion}`), td(String(l.cantidad), "num"), td(String(l.cantidadDevuelta), "num"),
                td(soles(l.precioUnitario), "num"), c);
            cuerpo.appendChild(tr);
        });
        calcularDevolucion();
        $("dlg-devolucion").showModal();
    });

    function lineasDevolucion() {
        return [...document.querySelectorAll("#dev-lineas input")]
            .map(i => ({ ventaDetalleId: Number(i.dataset.id), cantidad: Number(i.value), max: Number(i.dataset.max), precio: Number(i.dataset.precio) }))
            .filter(l => l.cantidad > 0);
    }
    function calcularDevolucion() {
        const total = lineasDevolucion().reduce((s, l) => s + Math.round(l.cantidad * l.precio * 100) / 100, 0);
        $("dev-monto").textContent = soles(total);
    }
    $("form-devolucion").addEventListener("submit", async (e) => {
        e.preventDefault();
        const lineas = lineasDevolucion();
        const motivo = $("dev-motivo").value.trim();
        if (lineas.length === 0) { alerta("dev-alerta", "Indique la cantidad de al menos un producto"); return; }
        const exceso = lineas.find(l => l.cantidad > l.max);
        if (exceso) { alerta("dev-alerta", "La cantidad a devolver supera lo vendido"); return; } // CU25 3.1
        if (!motivo) { alerta("dev-alerta", "Ingrese el motivo de la devolución"); return; } // CU25 3.2
        try {
            const v = await api(`/api/ventas/${ventaEnPantalla.id}/devoluciones`, {
                method: "POST", body: { motivo, lineas: lineas.map(l => ({ ventaDetalleId: l.ventaDetalleId, cantidad: l.cantidad })) }
            });
            $("dlg-devolucion").close();
            $("dlg-comprobante").close();
            avisar(`Devolución registrada · Nota de crédito ${v.notaCredito} (${SUNAT[v.notaCreditoEstadoSunat]})`);
            if (!$("vista-ventas").hidden) cargarVentas();
        } catch (err) {
            alerta("dev-alerta", err.message); // «Plazo de devolución expirado (máx. 48 horas)»
        }
    });

    // ================= Comprobantes ante SUNAT (HU5.7) =================
    const TIPOS_DOC = { BOLETA: "Boleta", FACTURA: "Factura", NOTA_CREDITO: "Nota de crédito" };
    async function cargarComprobantes() {
        try {
            const [estado, lista] = await Promise.all([
                api("/api/comprobantes/facturador"),
                api("/api/comprobantes" + ($("cp-estado").value ? "?estado=" + $("cp-estado").value : ""))]);
            $("cp-facturador").hidden = estado.configurado;
            pintarComprobantes(lista);
        } catch (err) {
            avisar(err.message, "error");
        }
    }
    function pintarComprobantes(lista) {
        const cuerpo = $("tabla-comprobantes");
        cuerpo.replaceChildren();
        lista.forEach(d => {
            const tr = document.createElement("tr");
            const s = document.createElement("td");
            const et = document.createElement("span");
            et.className = "sunat sunat-" + d.estadoSunat;
            et.textContent = SUNAT[d.estadoSunat];
            s.appendChild(et);
            const numero = td(d.numero + (d.modifica ? ` → ${d.modifica}` : ""), "mono");
            const tipo = td(TIPOS_DOC[d.tipo] + (d.estado === "ANULADO" ? " (anulado)" : ""));
            const acc = document.createElement("td");
            if (d.estadoSunat !== "ACEPTADO") {
                const b = document.createElement("button");
                b.type = "button"; b.className = "btn-mini"; b.textContent = "Reenviar";
                b.addEventListener("click", async () => {
                    b.disabled = true;
                    try {
                        pintarComprobantes(await api(`/api/comprobantes/${d.tipo === "NOTA_CREDITO" ? "NOTA_CREDITO" : "COMPROBANTE"}/${d.id}/reenviar`, { method: "POST" }));
                        avisar(`${d.numero}: envío intentado`);
                    } catch (err) { avisar(err.message, "error"); b.disabled = false; }
                });
                acc.appendChild(b);
            }
            if (d.enlacePdf) {
                const a = document.createElement("a");
                a.className = "btn-mini"; a.textContent = "PDF"; a.href = d.enlacePdf; a.target = "_blank"; a.rel = "noopener";
                acc.append(" ", a);
            }
            tr.append(tipo, numero, td(fechaHora(d.fecha)), td(d.cliente), td(soles(d.total), "num"), s,
                td(d.sunatDescripcion || "—", "detalle-sunat"), td(String(d.intentos), "num"), acc);
            cuerpo.appendChild(tr);
        });
        $("comprobantes-vacio").hidden = lista.length > 0;
    }
    $("form-comprobantes").addEventListener("submit", (e) => { e.preventDefault(); cargarComprobantes(); });
    $("btn-imprimir-comprobante").addEventListener("click", () => window.print());

    // ================= Mi caja (CU21, CU22, C08, C10) =================
    let sesion = null;

    async function cargarMiCaja() {
        $("mc-cierre").hidden = true;
        try {
            sesion = await api("/api/mi-caja"); // 204 → null
            if (sesion) pintarSesion(); else await prepararApertura();
        } catch (err) {
            avisar(err.message, "error");
        }
    }

    async function prepararApertura() {
        $("mc-sesion").hidden = true;
        $("form-apertura").hidden = false;
        alerta("ap-alerta", "");
        const cajas = await api("/api/mi-caja/disponibles");
        const sel = $("ap-caja");
        sel.replaceChildren(...cajas.map(c => {
            const o = new Option(c.nombre, c.id);
            o.dataset.minimo = c.montoMinimo;
            o.dataset.primera = c.primeraDelDia;
            return o;
        }));
        if (cajas.length === 0) {
            sel.append(new Option("No hay cajas libres en su sede", ""));
        }
        actualizarAyudaApertura();
    }

    function actualizarAyudaApertura() {
        const o = $("ap-caja").selectedOptions[0];
        if (!o || !o.value) { $("ap-ayuda").textContent = "Pida al Encargado que registre una caja."; return; }
        const minimo = Number(o.dataset.minimo);
        $("ap-ayuda").textContent = o.dataset.primera === "true"
            ? `Primera apertura del día: mínimo ${soles(minimo)} para tener vuelto.` // C08
            : "Reapertura del día: puede empezar desde S/ 0.00.";
        $("ap-monto").min = String(minimo);
        if (!$("ap-monto").value) $("ap-monto").value = minimo.toFixed(2);
    }
    $("ap-caja").addEventListener("change", actualizarAyudaApertura);

    $("form-apertura").addEventListener("submit", async (e) => {
        e.preventDefault();
        const cajaId = Number($("ap-caja").value);
        const monto = $("ap-monto").value;
        if (!cajaId || monto === "") { alerta("ap-alerta", "Seleccione la caja e ingrese el monto inicial"); return; }
        if (Number(monto) < 0) { alerta("ap-alerta", "El monto inicial no puede ser negativo"); return; } // CU21 4.1
        try {
            sesion = await api("/api/mi-caja/abrir", { method: "POST", body: { cajaId, montoInicial: Number(monto) } });
            avisar(`${sesion.caja} abierta`);
            $("ap-monto").value = "";
            pintarSesion();
        } catch (err) {
            alerta("ap-alerta", err.message);
        }
    });

    function pintarSesion() {
        $("form-apertura").hidden = true;
        $("mc-sesion").hidden = false;
        const pausada = sesion.estado === "PAUSADA";
        $("mc-caja").textContent = `${sesion.caja} · ${sesion.sede}`;
        $("mc-estado").textContent = pausada ? "En pausa" : "Abierta";
        $("mc-estado").className = "estado " + (pausada ? "estado-pendiente" : "estado-activo");
        $("mc-pausa").hidden = !pausada;
        $("mc-pausa").textContent = pausada ? `Caja en pausa: ${sesion.motivoPausa || ""}. No se puede cobrar hasta reanudar.` : "";
        $("mc-pausar").hidden = pausada;
        $("mc-reanudar").hidden = !pausada;
        $("mc-apertura").textContent = fechaHora(sesion.fechaApertura);
        $("mc-inicial").textContent = soles(sesion.montoInicial);
        $("mc-ventas").textContent = String(sesion.ventas);
        $("mc-efectivo").textContent = soles(sesion.totalEfectivo);
        $("mc-yape").textContent = soles(sesion.totalYape);
        $("mc-tarjeta").textContent = soles(sesion.totalTarjeta);
        $("mc-esperado").textContent = soles(sesion.efectivoEsperado);
    }

    $("mc-pausar").addEventListener("click", () => {
        $("form-pausa").reset();
        alerta("pausa-alerta", "");
        $("dlg-pausa").showModal();
        $("pausa-motivo").focus();
    });
    $("form-pausa").addEventListener("submit", async (e) => {
        e.preventDefault();
        const motivo = $("pausa-motivo").value.trim();
        if (!motivo) { alerta("pausa-alerta", "Ingrese el motivo de la pausa"); return; }
        try {
            sesion = await api("/api/mi-caja/pausar", { method: "POST", body: { motivo } });
            $("dlg-pausa").close();
            avisar("Caja en pausa");
            pintarSesion();
        } catch (err) {
            alerta("pausa-alerta", err.message);
        }
    });
    $("mc-reanudar").addEventListener("click", async () => {
        try {
            sesion = await api("/api/mi-caja/reanudar", { method: "POST" });
            avisar("Caja reanudada");
            pintarSesion();
        } catch (err) {
            avisar(err.message, "error");
        }
    });

    // CU22: arqueo con diferencia en vivo
    $("mc-cerrar").addEventListener("click", async () => {
        try { sesion = await api("/api/mi-caja"); } catch (err) { avisar(err.message, "error"); return; }
        if (!sesion) { cargarMiCaja(); return; }
        $("form-cierre").reset();
        alerta("cierre-alerta", "");
        $("cierre-esperado").textContent = soles(sesion.efectivoEsperado);
        $("cierre-diferencia").textContent = "";
        $("dlg-cierre").showModal();
        $("cierre-contado").focus();
    });
    $("cierre-contado").addEventListener("input", () => {
        const v = $("cierre-contado").value;
        if (v === "") { $("cierre-diferencia").textContent = ""; return; }
        const dif = Math.round((Number(v) - Number(sesion.efectivoEsperado)) * 100) / 100;
        const p = $("cierre-diferencia");
        p.textContent = dif === 0 ? "Cuadra: sin diferencia." : dif < 0 ? `Faltante: ${soles(-dif)}` : `Sobrante: ${soles(dif)}`;
        p.className = "ayuda arqueo-" + (dif === 0 ? "CUADRA" : dif < 0 ? "FALTANTE" : "SOBRANTE");
    });
    $("form-cierre").addEventListener("submit", async (e) => {
        e.preventDefault();
        const v = $("cierre-contado").value;
        if (v === "" || Number(v) < 0) { alerta("cierre-alerta", "Ingrese un efectivo contado válido"); return; } // CU22 3.1
        try {
            const r = await api("/api/mi-caja/cerrar", { method: "POST", body: { efectivoContado: Number(v) } });
            $("dlg-cierre").close();
            sesion = null;
            pintarCierre(r);
        } catch (err) {
            alerta("cierre-alerta", err.message);
        }
    });

    function pintarCierre(r) {
        $("mc-sesion").hidden = true;
        const caja = $("mc-cierre");
        caja.hidden = false;
        caja.replaceChildren();
        const h = document.createElement("h3");
        h.textContent = `Cierre de ${r.caja} · ${fechaHora(r.fechaCierre)}`;
        const dl = document.createElement("dl");
        dl.className = "totales cuatro";
        const par = (k, v, clase) => {
            const dt = document.createElement("dt"); dt.textContent = k;
            const dd = document.createElement("dd"); dd.textContent = v; if (clase) dd.className = clase;
            dl.append(dt, dd);
        };
        par("Ventas", String(r.ventas));
        par("Monto inicial", soles(r.montoInicial));
        par("Efectivo", soles(r.totalEfectivo));
        par("Yape", soles(r.totalYape));
        par("Tarjeta", soles(r.totalTarjeta));
        par("Efectivo esperado", soles(r.efectivoEsperado));
        par("Efectivo contado", soles(r.efectivoContado));
        const dif = Number(r.diferencia);
        par(r.resultadoArqueo === "CUADRA" ? "Diferencia" : r.resultadoArqueo === "FALTANTE" ? "Faltante" : "Sobrante",
            soles(Math.abs(dif)), "arqueo-" + r.resultadoArqueo);
        const p = document.createElement("p");
        p.className = "alerta alerta-info";
        // D2 / CU22 5.1
        p.textContent = r.ticketsAnulados === null
            ? "Aún hay otras cajas abiertas en la sede: los tickets pendientes siguen vigentes."
            : `Era la última caja abierta de la sede: se anularon ${r.ticketsAnulados} ticket(s) pendiente(s).`;
        const b = document.createElement("button");
        b.type = "button"; b.className = "btn btn-primario"; b.textContent = "Abrir otra vez";
        b.addEventListener("click", cargarMiCaja);
        caja.append(h, dl, p, b);
    }

    // ================= Cobrar (CU20, CU07, CU08, CU23) =================
    let ticketActual = null;
    let ultimaVenta = null;
    const metodo = () => document.querySelector("input[name='cb-metodo']:checked").value;

    // ---------- C32: tickets por cobrar de la sede ----------
    const hora = (iso) => new Date(iso).toLocaleTimeString("es-PE", { hour: "2-digit", minute: "2-digit" });
    const fechaCorta = (iso) => new Date(iso).toLocaleDateString("es-PE", { day: "2-digit", month: "2-digit" });
    const esDeHoy = (iso) => new Date(iso).toDateString() === new Date().toDateString();

    async function cargarPendientes() {
        const cuerpo = $("cb-pend-tabla");
        try {
            // C39: llegan los más antiguos (hasta 50) y el total de la sede
            const { total, tickets: lista } = await api("/api/cobro/tickets/pendientes");
            cuerpo.replaceChildren(...lista.map(t => {
                const tr = document.createElement("tr");
                if (ticketActual && ticketActual.id === t.id) tr.className = "fila-elegida";
                const b = document.createElement("button");
                b.type = "button";
                b.className = "btn-mini";
                b.textContent = "Atender";
                b.addEventListener("click", () => {
                    $("cb-numero").value = t.numero;
                    $("form-buscar-ticket").requestSubmit();
                });
                const acc = td("");
                acc.appendChild(b);
                tr.append(td(t.numero, "mono"), td(esDeHoy(t.fechaCreacion) ? hora(t.fechaCreacion) : `${fechaCorta(t.fechaCreacion)} ${hora(t.fechaCreacion)}`),
                    td(t.cliente), td(t.vendedor), td(t.tipoComprobante === "FACTURA" ? "Factura" : "Boleta"),
                    td(soles(t.total), "num"), acc);
                return tr;
            }));
            $("cb-pend-vacio").hidden = lista.length > 0;
            $("cb-pend-cuenta").textContent = !total ? ""
                : total > lista.length ? `(${total} · se muestran los ${lista.length} más antiguos)` : `(${total})`;
        } catch (err) {
            cuerpo.replaceChildren();
            $("cb-pend-vacio").hidden = false;
            $("cb-pend-vacio").textContent = err.message; // «Abra su caja primero»
            $("cb-pend-cuenta").textContent = "";
        }
    }
    $("cb-pend-actualizar").addEventListener("click", cargarPendientes);
    // Mientras la pantalla «Cobrar» está a la vista, la lista se actualiza sola cada 30 s.
    setInterval(() => {
        if (!$("vista-cobrar").hidden && document.visibilityState === "visible") cargarPendientes();
    }, 30_000);

    $("form-buscar-ticket").addEventListener("submit", async (e) => {
        e.preventDefault();
        const numero = $("cb-numero").value.trim();
        alerta("cb-alerta", "");
        $("cb-ticket").hidden = true;
        $("cb-completada").hidden = true;
        if (!numero) return;
        try {
            const r = await api("/api/cobro/tickets?numero=" + encodeURIComponent(numero));
            ticketActual = r.ticket;
            pintarTicket(r);
            cargarPendientes(); // C32: marca en la lista el ticket que se está atendiendo
        } catch (err) {
            alerta("cb-alerta", err.message); // «Ticket no encontrado», «Abra su caja primero»
        }
    });

    function pintarTicket(r) {
        const t = r.ticket;
        $("cb-ticket").hidden = false;
        $("cb-titulo").textContent = t.numero;
        $("cb-info").textContent = `${t.tipoComprobante === "FACTURA" ? "Factura" : "Boleta"} · `
            + (t.cliente ? `${t.cliente.tipoDocumento} ${t.cliente.numeroDocumento} ${t.cliente.nombreRazonSocial}` : "CLIENTES VARIOS")
            + ` · Vendedor: ${t.vendedor}`;
        const cuerpo = $("cb-lineas");
        cuerpo.replaceChildren();
        t.lineas.forEach(l => {
            const tr = document.createElement("tr");
            tr.append(td(l.codigo, "mono"), td(l.nombre), td(String(l.cantidad), "num"),
                td(soles(l.precioUnitario) + (l.esMayorista ? " (may.)" : ""), "num"), td(soles(l.subtotal), "num"));
            cuerpo.appendChild(tr);
        });
        $("cb-subtotal").textContent = soles(t.subtotal);
        $("cb-igv").textContent = soles(t.igv);
        $("cb-total").textContent = soles(t.total);
        $("cb-pago").hidden = !r.cobrable;
        if (!r.cobrable) alerta("cb-alerta", r.mensaje); // CU20 2.2
        document.querySelector("input[name='cb-metodo'][value='EFECTIVO']").checked = true;
        $("cb-recibido").value = "";
        $("cb-num-op").value = "";
        actualizarMetodo();
        $("cb-cobrar").textContent = "Cobrar " + soles(t.total);
    }

    // RF24 / C16: QR del negocio. Se carga una vez y se reutiliza en cada cobro con Yape.
    let qrYape = undefined; // undefined = sin cargar, null = no hay QR, texto = URL de la imagen
    async function mostrarYape() {
        $("cb-yape-monto").textContent = ticketActual ? soles(ticketActual.total) : "";
        if (qrYape === undefined) {
            try { qrYape = await imagenProtegida("/api/yape/qr"); } catch { qrYape = null; }
        }
        $("cb-yape-img").hidden = !qrYape;
        $("cb-yape-ampliar").hidden = !qrYape;
        if (qrYape) $("cb-yape-img").src = qrYape;
        $("cb-yape-vacio").hidden = !!qrYape;
        $("cb-yape-vacio").textContent = "El Encargado todavía no cargó el QR de Yape. Pida al cliente yapear al número del negocio.";
    }

    // El QR se puede ampliar para que el cliente lo escanee cómodo (clic en la imagen o en el botón).
    function ampliarYape() {
        if (!qrYape) return;
        $("yape-grande-img").src = qrYape;
        $("yape-grande-monto").textContent = ticketActual ? soles(ticketActual.total) : "";
        $("dlg-yape").showModal();
    }
    $("cb-yape-ampliar").addEventListener("click", ampliarYape);
    $("cb-yape-img").addEventListener("click", ampliarYape);

    function actualizarMetodo() {
        const m = metodo();
        $("cb-yape").hidden = m !== "YAPE";
        if (m === "YAPE") mostrarYape();
        $("cb-efectivo").hidden = m !== "EFECTIVO";
        $("cb-tarjeta").hidden = m !== "TARJETA";
        $("cb-operacion").hidden = m === "EFECTIVO";
        $("cb-op-ayuda").textContent = m === "YAPE"
            ? "Confirme en su celular que el pago llegó y copie el número de operación." // C16
            : "Número de operación del voucher del POS."; // C19
        actualizarVuelto();
    }
    document.querySelectorAll("input[name='cb-metodo']").forEach(r => r.addEventListener("change", actualizarMetodo));

    // CU08: vuelto en vivo
    function actualizarVuelto() {
        if (!ticketActual) return;
        const v = $("cb-recibido").value;
        const total = Number(ticketActual.total);
        const out = $("cb-vuelto");
        if (v === "") { out.textContent = "S/ 0.00"; out.className = ""; return; }
        const vuelto = Math.round((Number(v) - total) * 100) / 100;
        out.textContent = vuelto < 0 ? "Monto insuficiente" : soles(vuelto);
        out.className = vuelto < 0 ? "negativo" : "positivo";
    }
    $("cb-recibido").addEventListener("input", actualizarVuelto);

    $("cb-cobrar").addEventListener("click", async () => {
        if (!ticketActual) return;
        const m = metodo();
        const pago = { metodoPago: m, montoRecibido: null, tipoTarjeta: null, numeroOperacion: null };
        if (m === "EFECTIVO") {
            const v = $("cb-recibido").value;
            if (v === "" || Number(v) < Number(ticketActual.total)) { alerta("cb-alerta", "Monto insuficiente"); return; } // CU08 2.1
            pago.montoRecibido = Number(v);
        } else {
            pago.numeroOperacion = $("cb-num-op").value.trim();
            if (!pago.numeroOperacion) { alerta("cb-alerta", "Ingrese el número de operación"); return; }
            if (m === "TARJETA") pago.tipoTarjeta = document.querySelector("input[name='cb-tipo-tarjeta']:checked").value;
        }
        alerta("cb-alerta", "");
        $("cb-cobrar").disabled = true;
        try {
            ultimaVenta = await api(`/api/cobro/tickets/${ticketActual.id}/cobrar`, { method: "POST", body: pago });
            $("cb-ticket").hidden = true;
            $("cb-completada").hidden = false;
            $("cb-completada-texto").textContent = `${ultimaVenta.comprobante} · ${soles(ultimaVenta.total)}`
                + (ultimaVenta.metodoPago === "EFECTIVO" ? ` · Vuelto ${soles(ultimaVenta.vuelto)}` : "")
                + ` · SUNAT: ${ultimaVenta.estadoSunat === "PENDIENTE_ENVIO" ? "pendiente de envío, se reintentará" : SUNAT[ultimaVenta.estadoSunat]}`
                + " · Entregue los productos y el comprobante."; // D1, CU10 5.1
            ticketActual = null;
            $("cb-numero").value = "";
            cargarPendientes(); // C32: el ticket cobrado sale de la lista
            mostrarComprobante(ultimaVenta);
        } catch (err) {
            alerta("cb-alerta", err.message); // «Stock insuficiente», «La caja está en pausa…»
        } finally {
            $("cb-cobrar").disabled = false;
        }
    });
    $("cb-reimprimir").addEventListener("click", () => ultimaVenta && mostrarComprobante(ultimaVenta));

    $("cb-anular").addEventListener("click", () => {
        if (!ticketActual) return;
        $("form-anular-ticket").reset();
        alerta("anular-alerta", "");
        $("anular-ticket-num").textContent = `${ticketActual.numero} · ${soles(ticketActual.total)}`;
        $("dlg-anular-ticket").showModal();
        $("anular-motivo").focus();
    });
    $("form-anular-ticket").addEventListener("submit", async (e) => {
        e.preventDefault();
        const motivo = $("anular-motivo").value.trim();
        if (!motivo) { alerta("anular-alerta", "Ingrese el motivo de la anulación"); return; } // CU23 2.1
        try {
            const t = await api(`/api/cobro/tickets/${ticketActual.id}/anular`, { method: "POST", body: { motivo } });
            $("dlg-anular-ticket").close();
            avisar(`Ticket ${t.numero} anulado`);
            $("cb-ticket").hidden = true;
            ticketActual = null;
            cargarPendientes(); // C32
        } catch (err) {
            alerta("anular-alerta", err.message);
        }
    });

    // ================= Cajas del Encargado (HU4.1) =================
    let sedesCajas = null;
    async function cargarCajas() {
        try {
            if (esGeneral && !sedesCajas) {
                sedesCajas = (await api("/api/sedes")).filter(s => s.activo);
                $("caja-sede").replaceChildren(...sedesCajas.map(s => new Option(s.nombre, s.id)));
            }
            $("caja-sede").hidden = !esGeneral;
            const lista = await api("/api/cajas");
            const cuerpo = $("tabla-cajas");
            cuerpo.replaceChildren();
            lista.forEach(c => {
                const tr = document.createElement("tr");
                const est = document.createElement("td");
                const s = document.createElement("span");
                s.className = "estado " + (c.activo ? "estado-activo" : "estado-baja");
                s.textContent = c.activo ? "Activa" : "Inactiva";
                est.appendChild(s);
                const uso = c.enUsoPor ? `${c.enUsoPor} (${c.estadoSesion === "PAUSADA" ? "en pausa" : "abierta"})` : "Libre";
                const acc = document.createElement("td");
                const b = document.createElement("button");
                b.type = "button"; b.className = "btn-mini" + (c.activo ? " peligro" : "");
                b.textContent = c.activo ? "Desactivar" : "Activar";
                b.addEventListener("click", async () => {
                    try {
                        await api(`/api/cajas/${c.id}/activo?valor=${!c.activo}`, { method: "PATCH" });
                        cargarCajas();
                    } catch (err) { avisar(err.message, "error"); }
                });
                acc.appendChild(b);
                tr.append(td(c.sede), td(c.nombre), est, td(uso), acc);
                cuerpo.appendChild(tr);
            });
            $("cajas-vacio").hidden = lista.length > 0;
        } catch (err) {
            avisar(err.message, "error");
        }
    }
    $("form-caja").addEventListener("submit", async (e) => {
        e.preventDefault();
        const nombre = $("caja-nombre").value.trim();
        if (!nombre) { avisar("Ingrese el nombre de la caja", "error"); return; }
        try {
            const c = await api("/api/cajas", { method: "POST", body: { nombre, sedeId: esGeneral ? Number($("caja-sede").value) : null } });
            avisar(`${c.nombre} registrada en ${c.sede}`);
            $("caja-nombre").value = "";
            cargarCajas();
        } catch (err) {
            avisar(err.message, "error");
        }
    });

    // ================= Ventas del Encargado (CU15, CU16, C14) =================
    let filtrosListos = false;
    async function prepararVentas() {
        if (!filtrosListos) {
            $("v-desde").value = hoyIso();
            $("v-hasta").value = hoyIso();
            try {
                const [empleados, sedes] = await Promise.all([api("/api/empleados"), esGeneral ? api("/api/sedes") : Promise.resolve([])]);
                $("v-vendedor").replaceChildren(new Option("Todos los vendedores", ""),
                    ...empleados.filter(e => e.rol === "VENDEDOR").map(e => new Option(e.nombres, e.id)));
                $("v-sede").hidden = !esGeneral;
                $("v-sede").replaceChildren(new Option("Todas las sedes", ""), ...sedes.map(s => new Option(s.nombre, s.id)));
                const sedeProductos = esGeneral ? (sedes[0] && sedes[0].id) : null;
                const productos = sedeProductos || !esGeneral
                    ? await api("/api/productos" + (esGeneral ? "?sedeId=" + sedeProductos : "")) : [];
                $("v-producto").replaceChildren(new Option("Todos los productos", ""),
                    ...productos.map(p => new Option(`${p.codigo} ${p.nombre}`, p.id)));
            } catch (err) {
                avisar(err.message, "error");
            }
            filtrosListos = true;
        }
        cargarVentas();
    }

    async function cargarVentas() {
        const q = new URLSearchParams();
        if ($("v-desde").value) q.set("desde", $("v-desde").value);
        if ($("v-hasta").value) q.set("hasta", $("v-hasta").value);
        if ($("v-sede").value) q.set("sedeId", $("v-sede").value);
        if ($("v-vendedor").value) q.set("vendedorId", $("v-vendedor").value);
        if ($("v-producto").value) q.set("productoId", $("v-producto").value);
        if ($("v-cliente").value.trim()) q.set("cliente", $("v-cliente").value.trim());
        try {
            const r = await api("/api/ventas?" + q.toString());
            const cuerpo = $("tabla-ventas");
            cuerpo.replaceChildren();
            r.ventas.forEach(v => {
                const tr = document.createElement("tr");
                const plazo = document.createElement("td");
                plazo.appendChild(etiquetaPlazo(v.estadoPlazo, v.minutosRestantes));
                const acc = document.createElement("td");
                const b = document.createElement("button");
                b.type = "button"; b.className = "btn-mini"; b.textContent = "Ver";
                b.addEventListener("click", async () => {
                    try { mostrarComprobante(await api("/api/ventas/" + v.id)); } catch (err) { avisar(err.message, "error"); }
                });
                acc.appendChild(b);
                tr.append(td(v.comprobante || "—", "mono"), td(fechaHora(v.fecha)), td(v.cliente || "—"), td(v.vendedor),
                    td(v.cajero), td(METODOS[v.metodoPago]), td(soles(v.total), "num"), plazo, acc);
                cuerpo.appendChild(tr);
            });
            $("v-cantidad").textContent = `${r.cantidad} venta(s) · margen bruto sin IGV ${soles(r.margenBruto)} · total`; // PS6-10
            $("v-total").textContent = soles(r.total);
            const hayFiltros = $("v-vendedor").value || $("v-producto").value || $("v-cliente").value.trim() || $("v-sede").value;
            $("ventas-vacio").textContent = hayFiltros ? "No se encontraron ventas" : "No hay ventas registradas en estas fechas"; // CU15 2.1, 4.1
            $("ventas-vacio").hidden = r.ventas.length > 0;
        } catch (err) {
            avisar(err.message, "error");
        }
    }
    $("form-ventas").addEventListener("submit", (e) => { e.preventDefault(); cargarVentas(); });

    // Registro de módulos en el panel.
    window.Modulos["mi-caja"] = cargarMiCaja;
    window.Modulos.cobrar = () => { $("cb-numero").focus(); cargarPendientes(); };
    window.Modulos.cajas = cargarCajas;
    window.Modulos.ventas = prepararVentas;
    window.Modulos.comprobantes = cargarComprobantes;
})();
