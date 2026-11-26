// FERRECORP · clientes y ticket de pedido (Sprint 3): CU02, CU03, CU04, CU27, CU28.
"use strict";

(function () {
    if (!window.Panel) return;
    const { yo, avisar } = window.Panel;
    const $ = (id) => document.getElementById(id);
    const soles = (v) => "S/ " + Number(v || 0).toFixed(2);
    const hora = (iso) => new Date(iso).toLocaleTimeString("es-PE", { hour: "2-digit", minute: "2-digit" });
    const fechaHora = (iso) => new Date(iso).toLocaleString("es-PE", { dateStyle: "short", timeStyle: "short" });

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
    const docCliente = (c) => `${c.tipoDocumento} ${c.numeroDocumento} · ${c.nombreRazonSocial}`;

    // ================= Registrar cliente (CU27), compartido =================
    let alRegistrarCliente = null;

    function abrirRegistroCliente(sugerido, callback, motivo) {
        const f = $("form-cliente");
        f.reset();
        alerta("cli-alerta", "");
        alRegistrarCliente = callback;
        // CU05 2.1 / 3.1: se explica por qué se registra a mano.
        $("cli-origen").textContent = motivo || "Registro manual del cliente.";
        // Si el Vendedor ya escribió un número, se propone el tipo según su largo.
        if (sugerido && /^\d+$/.test(sugerido)) {
            f.numeroDocumento.value = sugerido;
            f.tipoDocumento.value = sugerido.length === 11 ? "RUC" : "DNI";
        } else if (sugerido) {
            f.nombreRazonSocial.value = sugerido;
        }
        $("dlg-cliente").showModal();
        (f.numeroDocumento.value ? f.nombreRazonSocial : f.numeroDocumento).focus();
    }

    $("form-cliente").addEventListener("submit", async (e) => {
        e.preventDefault();
        const f = e.target;
        const datos = {
            tipoDocumento: f.tipoDocumento.value,
            numeroDocumento: f.numeroDocumento.value.trim(),
            nombreRazonSocial: f.nombreRazonSocial.value.trim(),
            direccion: f.direccion.value.trim() || null
        };
        const largo = datos.tipoDocumento === "DNI" ? 8 : 11;
        if (!datos.numeroDocumento || !datos.nombreRazonSocial) {
            alerta("cli-alerta", "Complete el número de documento y el nombre"); // CU27 3.1
            return;
        }
        if (!new RegExp(`^\\d{${largo}}$`).test(datos.numeroDocumento)) {
            alerta("cli-alerta", `El ${datos.tipoDocumento} debe tener ${largo} dígitos`);
            return;
        }
        try {
            const r = await api("/api/clientes", { method: "POST", body: datos });
            $("dlg-cliente").close();
            // CU27 4.1: si ya existía, se muestran sus datos y se usa sin duplicarlo.
            avisar(r.yaExistia ? `El cliente ya estaba registrado: ${r.cliente.nombreRazonSocial}` : "Cliente registrado");
            if (alRegistrarCliente) alRegistrarCliente(r.cliente);
        } catch (err) {
            alerta("cli-alerta", err.message);
        }
    });

    // ================= Clientes del Encargado (CU28) =================
    async function cargarClientes() {
        const texto = $("buscar-cliente").value.trim();
        try {
            const lista = await api("/api/clientes" + (texto ? "?texto=" + encodeURIComponent(texto) : ""));
            const cuerpo = $("tabla-clientes");
            cuerpo.replaceChildren();
            const ORIGEN = { RENIEC: "RENIEC", SUNAT: "SUNAT", MANUAL: "Manual" };
            lista.forEach(c => {
                const tr = document.createElement("tr");
                tr.append(td(c.tipoCliente), td(`${c.tipoDocumento} ${c.numeroDocumento}`, "mono"), td(c.nombreRazonSocial), td(ORIGEN[c.origenDatos]));
                cuerpo.appendChild(tr);
            });
            $("clientes-vacio").textContent = texto ? "No se encontraron clientes" : "No hay clientes registrados";
            $("clientes-vacio").hidden = lista.length > 0;
        } catch (err) {
            avisar(err.message, "error");
        }
    }
    $("form-buscar-cliente").addEventListener("submit", (e) => { e.preventDefault(); cargarClientes(); });
    $("btn-nuevo-cliente").addEventListener("click", () => abrirRegistroCliente($("buscar-cliente").value.trim(), cargarClientes));

    // ================= Nuevo ticket (CU02) =================
    let lineas = [];        // [{ productoId, cantidad }] en el orden en que se agregaron
    let cotizacion = null;  // respuesta del servidor con precios, mayorista y totales
    let cliente = null;

    const comprobante = () => document.querySelector("input[name='tk-comprobante']:checked").value;

    // CU03: buscar productos de la sede (sin costo).
    async function buscarProductos() {
        const texto = $("buscar-venta").value.trim();
        try {
            const lista = await api("/api/tickets/productos" + (texto ? "?texto=" + encodeURIComponent(texto) : ""));
            const cuerpo = $("tabla-venta-productos");
            cuerpo.replaceChildren();
            lista.forEach(p => {
                const tr = document.createElement("tr");
                const nombre = td(p.nombre);
                if (p.precioMayorista !== null) {
                    const s = document.createElement("div");
                    s.className = "ayuda";
                    s.textContent = `Desde ${p.cantidadMinMayorista} u: ${soles(p.precioMayorista)}`;
                    nombre.appendChild(s);
                }
                const acc = document.createElement("td");
                if (p.sinPrecio) {
                    acc.innerHTML = '<span class="etiqueta-gris">Sin precio</span>';
                } else if (p.sinStock) {
                    acc.innerHTML = '<span class="etiqueta-gris">Sin stock</span>'; // CU03 3.1
                } else {
                    const cant = document.createElement("input");
                    cant.type = "number"; cant.min = "1"; cant.max = String(p.stock); cant.value = "1";
                    cant.className = "cant-agregar";
                    cant.setAttribute("aria-label", "Cantidad de " + p.nombre);
                    const b = document.createElement("button");
                    b.type = "button"; b.className = "btn-mini"; b.textContent = "Agregar";
                    b.addEventListener("click", () => agregar(p, Number(cant.value)));
                    cant.addEventListener("keydown", (ev) => { if (ev.key === "Enter") { ev.preventDefault(); b.click(); } });
                    acc.append(cant, " ", b);
                }
                tr.append(td(p.codigo, "mono"), nombre, td(p.precioVenta === null ? "—" : soles(p.precioVenta), "num"), td(String(p.stock), "num"), acc);
                cuerpo.appendChild(tr);
            });
            $("venta-productos-vacio").textContent = "Producto no encontrado"; // CU03 2.1
            $("venta-productos-vacio").hidden = lista.length > 0;
        } catch (err) {
            avisar(err.message, "error");
        }
    }
    $("form-buscar-venta").addEventListener("submit", (e) => { e.preventDefault(); buscarProductos(); });

    function agregar(p, cantidad) {
        if (!Number.isInteger(cantidad) || cantidad < 1) {
            alerta("tk-alerta", "La cantidad debe ser un número entero mayor que cero");
            return;
        }
        // PS3-4: si ya está en el ticket, se suma a la misma línea.
        const nuevas = lineas.map(l => ({ ...l }));
        const existente = nuevas.find(l => l.productoId === p.id);
        if (existente) existente.cantidad += cantidad; else nuevas.push({ productoId: p.id, cantidad });
        aplicar(nuevas);
    }

    /** Pide al servidor el cálculo; si falla (ej. «Stock insuficiente») no se aplica el cambio (CU02 7.1). */
    async function aplicar(nuevas) {
        if (nuevas.length === 0) {
            lineas = [];
            cotizacion = null;
            alerta("tk-alerta", "");
            pintarTicket();
            return;
        }
        try {
            cotizacion = await api("/api/tickets/cotizar", { method: "POST", body: { lineas: nuevas } });
            lineas = nuevas;
            alerta("tk-alerta", "");
        } catch (err) {
            alerta("tk-alerta", err.message);
        }
        pintarTicket();
    }

    function pintarTicket() {
        const cuerpo = $("tabla-ticket");
        cuerpo.replaceChildren();
        const filas = cotizacion ? cotizacion.lineas : [];
        filas.forEach(l => {
            const tr = document.createElement("tr");
            const prod = td(l.nombre);
            const cod = document.createElement("div");
            cod.className = "ayuda mono";
            cod.textContent = l.codigo;
            prod.appendChild(cod);

            const cCant = document.createElement("td");
            cCant.className = "num";
            const inp = document.createElement("input");
            inp.type = "number"; inp.min = "0"; inp.max = String(l.stockDisponible); inp.value = String(l.cantidad);
            inp.setAttribute("aria-label", "Cantidad de " + l.nombre);
            inp.addEventListener("change", () => {
                // CU02 2.1: cambiar la cantidad recalcula; 0 quita el producto.
                const n = Number(inp.value);
                const nuevas = lineas.map(x => x.productoId === l.productoId ? { ...x, cantidad: n } : { ...x })
                    .filter(x => x.cantidad > 0);
                aplicar(nuevas);
            });
            cCant.appendChild(inp);

            const cPrecio = td(soles(l.precioUnitario), "num");
            if (l.esMayorista) {
                const e = document.createElement("span");
                e.className = "etiqueta-may";
                e.textContent = "MAYORISTA";
                cPrecio.appendChild(e);
            }
            const cQuitar = document.createElement("td");
            const bq = document.createElement("button");
            bq.type = "button"; bq.className = "btn-mini peligro"; bq.textContent = "✕";
            bq.setAttribute("aria-label", "Quitar " + l.nombre);
            bq.addEventListener("click", () => aplicar(lineas.filter(x => x.productoId !== l.productoId)));
            cQuitar.appendChild(bq);

            tr.append(prod, cCant, cPrecio, td(soles(l.subtotal), "num"), cQuitar);
            cuerpo.appendChild(tr);
        });
        $("tk-vacio").hidden = filas.length > 0;
        $("tk-subtotal").textContent = soles(cotizacion && cotizacion.subtotal);
        $("tk-igv").textContent = soles(cotizacion && cotizacion.igv);
        $("tk-total").textContent = soles(cotizacion && cotizacion.total);
        actualizarRegla();
    }

    /** C07, RF17, RF18: muestra la regla que aplica y habilita «Confirmar» solo si se cumple. */
    function actualizarRegla() {
        const tipo = comprobante();
        const total = cotizacion ? Number(cotizacion.total) : 0;
        const limite = cotizacion ? Number(cotizacion.montoMaxBoletaSinDni) : 700;
        let texto, ok;
        if (tipo === "FACTURA") {
            ok = cliente && cliente.tipoDocumento === "RUC" && !!cliente.direccion;
            texto = !cliente || cliente.tipoDocumento !== "RUC" ? "Factura: identifique al cliente con su RUC."
                : !cliente.direccion ? "Falta la dirección fiscal del cliente: complétela para facturar." // PS5-4
                : "Factura a nombre de la empresa seleccionada.";
        } else if (cliente && cliente.tipoDocumento === "RUC") {
            ok = false;
            texto = "Un cliente con RUC lleva factura. Cambie a Factura o identifique al cliente con DNI.";
        } else if (total > limite) {
            ok = !!cliente;
            texto = `El total supera ${soles(limite)}: el DNI es obligatorio.`;
        } else {
            ok = true;
            texto = cliente ? "Boleta con DNI." : `Boleta de hasta ${soles(limite)}: puede continuar sin documento («CLIENTES VARIOS») o con DNI.`;
        }
        $("tk-regla").textContent = texto;
        $("tk-regla").className = "ayuda" + (ok ? "" : " negativo");
        botonDireccion.hidden = !(tipo === "FACTURA" && cliente && cliente.tipoDocumento === "RUC" && !cliente.direccion);
        $("tk-confirmar").disabled = !(cotizacion && lineas.length > 0 && ok);
    }
    document.querySelectorAll("input[name='tk-comprobante']").forEach(r => r.addEventListener("change", actualizarRegla));

    // CU04: identificar al cliente
    function elegirCliente(c) {
        cliente = c;
        $("tk-cliente-texto").textContent = docCliente(c);
        $("tk-cliente-elegido").hidden = !c;
        $("tk-cliente-buscar").hidden = !!c;
        $("tk-cliente-resultados").replaceChildren();
        // Un RUC sugiere factura y un DNI, boleta.
        if (c) document.querySelector(`input[name='tk-comprobante'][value='${c.tipoDocumento === "RUC" ? "FACTURA" : "BOLETA"}']`).checked = true;
        actualizarRegla();
    }
    $("tk-cliente-quitar").addEventListener("click", () => {
        cliente = null;
        $("tk-cliente-elegido").hidden = true;
        $("tk-cliente-buscar").hidden = false;
        $("tk-cliente-q").value = "";
        actualizarRegla();
    });

    // PS5-4: botón para completar la dirección fiscal del cliente elegido.
    const botonDireccion = document.createElement("button");
    botonDireccion.type = "button";
    botonDireccion.className = "btn-mini";
    botonDireccion.textContent = "Completar dirección";
    botonDireccion.hidden = true;
    $("tk-regla").after(botonDireccion);
    botonDireccion.addEventListener("click", () => {
        $("form-direccion").reset();
        alerta("dir-alerta", "");
        $("dir-cliente").textContent = docCliente(cliente);
        $("dlg-direccion").showModal();
        $("dir-texto").focus();
    });
    $("form-direccion").addEventListener("submit", async (e) => {
        e.preventDefault();
        const direccion = $("dir-texto").value.trim();
        if (!direccion) { alerta("dir-alerta", "Ingrese la dirección fiscal"); return; }
        try {
            const c = await api(`/api/clientes/${cliente.id}/direccion`, { method: "PATCH", body: { direccion } });
            $("dlg-direccion").close();
            elegirCliente(c);
            document.querySelector("input[name='tk-comprobante'][value='FACTURA']").checked = true;
            actualizarRegla();
        } catch (err) {
            alerta("dir-alerta", err.message);
        }
    });

    /** CU05 / CU06: con un DNI (8 dígitos) o RUC (11) se consulta el registro y luego RENIEC o SUNAT. */
    async function consultarDocumento(q) {
        const tipo = q.length === 8 ? "DNI" : "RUC";
        const ul = $("tk-cliente-resultados");
        try {
            const r = await api(`/api/clientes/consulta?tipo=${tipo}&numero=${q}`);
            elegirCliente(r.cliente);
            if (r.fuente !== "REGISTRO") avisar(`Datos obtenidos de ${r.fuente}`);
            if (r.advertencia) avisar(r.advertencia, "error"); // PS5-3
        } catch (err) {
            if (err.codigo !== "SERVICIO_NO_DISPONIBLE" && err.codigo !== "DOCUMENTO_NO_ENCONTRADO") {
                avisar(err.message, "error");
                return;
            }
            // CU05 2.1 / 3.1: se informa y se habilita el registro manual.
            const li = document.createElement("li");
            li.className = "nada";
            li.textContent = err.message + ". Regístrelo a mano.";
            ul.replaceChildren(li);
            abrirRegistroCliente(q, elegirCliente, err.message + ": complete los datos a mano.");
        }
    }

    async function buscarCliente() {
        const q = $("tk-cliente-q").value.trim();
        const ul = $("tk-cliente-resultados");
        ul.replaceChildren();
        if (!q) return;
        if (/^\d{8}$|^\d{11}$/.test(q)) { await consultarDocumento(q); return; }
        try {
            const lista = await api("/api/clientes?texto=" + encodeURIComponent(q));
            lista.slice(0, 8).forEach(c => {
                const li = document.createElement("li");
                const b = document.createElement("button");
                b.type = "button";
                b.textContent = docCliente(c);
                b.addEventListener("click", () => elegirCliente(c));
                li.appendChild(b);
                ul.appendChild(li);
            });
            if (lista.length === 0) {
                const li = document.createElement("li");
                li.className = "nada";
                li.textContent = "No está registrado. Use «Registrar cliente nuevo».";
                ul.appendChild(li);
            }
        } catch (err) {
            avisar(err.message, "error");
        }
    }
    $("tk-cliente-btn").addEventListener("click", buscarCliente);
    $("tk-cliente-q").addEventListener("keydown", (e) => { if (e.key === "Enter") { e.preventDefault(); buscarCliente(); } });
    $("tk-cliente-nuevo").addEventListener("click", () => abrirRegistroCliente($("tk-cliente-q").value.trim(), elegirCliente));

    function reiniciarTicket() {
        lineas = [];
        cotizacion = null;
        cliente = null;
        $("tk-cliente-elegido").hidden = true;
        $("tk-cliente-buscar").hidden = false;
        $("tk-cliente-q").value = "";
        $("tk-cliente-resultados").replaceChildren();
        document.querySelector("input[name='tk-comprobante'][value='BOLETA']").checked = true;
        alerta("tk-alerta", "");
        pintarTicket();
    }

    // CU02 7.4: cancelar antes de confirmar descarta el ticket sin dejar rastro.
    $("tk-cancelar").addEventListener("click", () => {
        if (lineas.length) avisar("Ticket descartado");
        reiniciarTicket();
    });

    $("tk-confirmar").addEventListener("click", async () => {
        $("tk-confirmar").disabled = true;
        try {
            const t = await api("/api/tickets", {
                method: "POST",
                body: { lineas, tipoComprobante: comprobante(), clienteId: cliente ? cliente.id : null }
            });
            reiniciarTicket();
            buscarProductos();
            mostrarTicket(t);
        } catch (err) {
            alerta("tk-alerta", err.message);
            actualizarRegla();
        }
    });

    // ================= Ticket impreso (PS3-7) =================
    function mostrarTicket(t) {
        const caja = $("ticket-impreso");
        caja.replaceChildren();
        const linea = (texto, clase) => {
            const d = document.createElement("div");
            d.textContent = texto;
            if (clase) d.className = clase;
            caja.appendChild(d);
        };
        const hr = () => caja.appendChild(document.createElement("hr"));

        linea("FERRECORP", "centro grande");
        linea(t.sede, "centro");
        linea("TICKET DE PEDIDO", "centro");
        linea(t.numero, "centro numero");
        linea(fechaHora(t.fechaCreacion), "centro");
        linea("Vendedor: " + t.vendedor);
        hr();
        linea("Comprobante: " + (t.tipoComprobante === "FACTURA" ? "FACTURA" : "BOLETA"));
        linea("Cliente: " + (t.cliente ? `${t.cliente.tipoDocumento} ${t.cliente.numeroDocumento}` : "CLIENTES VARIOS"));
        if (t.cliente) linea(t.cliente.nombreRazonSocial);
        hr();
        const tabla = document.createElement("table");
        t.lineas.forEach(l => {
            const tr1 = document.createElement("tr");
            const c1 = document.createElement("td");
            c1.colSpan = 2;
            c1.textContent = `${l.codigo} ${l.nombre}`;
            tr1.appendChild(c1);
            const tr2 = document.createElement("tr");
            const c2 = document.createElement("td");
            c2.textContent = `  ${l.cantidad} x ${Number(l.precioUnitario).toFixed(2)}${l.esMayorista ? " (may.)" : ""}`;
            const c3 = document.createElement("td");
            c3.className = "der";
            c3.textContent = Number(l.subtotal).toFixed(2);
            tr2.append(c2, c3);
            tabla.append(tr1, tr2);
        });
        caja.appendChild(tabla);
        hr();
        const tot = document.createElement("table");
        [["Subtotal", t.subtotal, ""], ["IGV 18%", t.igv, ""], ["TOTAL S/", t.total, "grande"]].forEach(([k, v, c]) => {
            const tr = document.createElement("tr");
            const a = document.createElement("td"); a.textContent = k; a.className = c;
            const b = document.createElement("td"); b.textContent = Number(v).toFixed(2); b.className = "der " + c;
            tr.append(a, b);
            tot.appendChild(tr);
        });
        caja.appendChild(tot);
        linea(t.estado === "PENDIENTE" ? "PENDIENTE DE PAGO — presente este ticket en caja" : "Estado: " + t.estado, "leyenda");
        $("dlg-ticket").showModal();
    }
    $("btn-imprimir").addEventListener("click", () => window.print());

    // ================= Mis tickets de hoy (PS3-8) =================
    async function cargarMisTickets() {
        try {
            const lista = await api("/api/tickets/hoy");
            const cuerpo = $("tabla-mis-tickets");
            cuerpo.replaceChildren();
            const ESTADO = { PENDIENTE: ["Pendiente de pago", "estado-pendiente"], PAGADO: ["Pagado", "estado-activo"], ANULADO: ["Anulado", "estado-anulado"] };
            lista.forEach(t => {
                const tr = document.createElement("tr");
                const est = document.createElement("td");
                const s = document.createElement("span");
                s.className = "estado " + ESTADO[t.estado][1];
                s.textContent = ESTADO[t.estado][0];
                est.appendChild(s);
                const acc = document.createElement("td");
                const b = document.createElement("button");
                b.type = "button"; b.className = "btn-mini"; b.textContent = "Reimprimir";
                b.addEventListener("click", async () => {
                    try { mostrarTicket(await api("/api/tickets/" + t.id)); } catch (err) { avisar(err.message, "error"); }
                });
                acc.appendChild(b);
                tr.append(td(t.numero, "mono"), td(hora(t.fechaCreacion)), td(t.tipoComprobante === "FACTURA" ? "Factura" : "Boleta"),
                    td(t.cliente ? t.cliente.nombreRazonSocial : "CLIENTES VARIOS"), td(soles(t.total), "num"), est, acc);
                cuerpo.appendChild(tr);
            });
            $("mis-tickets-vacio").hidden = lista.length > 0;
        } catch (err) {
            avisar(err.message, "error");
        }
    }

    // Registro de módulos en el panel.
    window.Modulos.clientes = cargarClientes;
    window.Modulos["nuevo-ticket"] = () => { pintarTicket(); buscarProductos(); $("buscar-venta").focus(); };
    window.Modulos["mis-tickets"] = cargarMisTickets;
})();
