// FERRECORP · inventario (Sprint 2): productos, ingreso de mercadería, ajustes, kardex y proveedores.
"use strict";

(function () {
    if (!window.Panel) return;
    const { esGeneral, avisar } = window.Panel;
    const $ = (id) => document.getElementById(id);

    const soles = (v) => v === null || v === undefined ? "—" : "S/ " + Number(v).toFixed(2);
    const fecha = (iso) => iso ? new Date(iso).toLocaleDateString("es-PE") : "—";
    const fechaHora = (iso) => iso ? new Date(iso).toLocaleString("es-PE", { dateStyle: "short", timeStyle: "short" }) : "—";
    const numOVacio = (v) => v === "" || v === null || v === undefined ? null : Number(v);
    const hoy = () => new Date(Date.now() - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 10);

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
    function botonMini(texto, accion, peligro) {
        const b = document.createElement("button");
        b.type = "button";
        b.className = "btn-mini" + (peligro ? " peligro" : "");
        b.textContent = texto;
        b.addEventListener("click", accion);
        return b;
    }

    /** Diálogo de confirmación; devuelve una promesa con true o false. */
    function confirmar(titulo, texto, textoBoton = "Confirmar") {
        return new Promise(resolver => {
            const dlg = $("dlg-confirmar");
            $("conf-titulo").textContent = titulo;
            $("conf-texto").textContent = texto;
            $("conf-si").textContent = textoBoton;
            const fin = (valor) => { dlg.close(); $("conf-si").onclick = null; $("conf-no").onclick = null; resolver(valor); };
            $("conf-si").onclick = () => fin(true);
            $("conf-no").onclick = () => fin(false);
            dlg.oncancel = () => fin(false);
            dlg.showModal();
        });
    }

    // ---------- Sede de trabajo (PS2-5) ----------
    // El Encargado de una sede siempre trabaja en la suya; el general la elige en un selector compartido.
    let sedeActual = window.Panel.yo.sedeId;
    let sedesCargadas = false;

    async function prepararSedes() {
        const selects = document.querySelectorAll(".sel-sede");
        if (!esGeneral) {
            selects.forEach(s => s.closest(".campo") ? s.closest(".campo").hidden = true : s.hidden = true);
            return true;
        }
        if (!sedesCargadas) {
            const sedes = (await api("/api/sedes")).filter(s => s.activo);
            if (sedes.length === 0) {
                avisar("Primero registre una sede", "error");
                return false;
            }
            selects.forEach(sel => {
                sel.replaceChildren(...sedes.map(s => new Option(s.nombre, s.id)));
                sel.addEventListener("change", () => {
                    sedeActual = Number(sel.value);
                    selects.forEach(o => o.value = sel.value);
                    refrescarVistaVisible();
                });
            });
            sedeActual = sedeActual || sedes[0].id;
            sedesCargadas = true;
        }
        selects.forEach(s => s.value = sedeActual);
        return true;
    }

    const sedeParam = () => esGeneral ? "sedeId=" + sedeActual : "";

    function refrescarVistaVisible() {
        if (!$("vista-productos").hidden) cargarProductos();
        if (!$("vista-ingresos").hidden) { cargarIngresos(); simular(); }
    }

    // ================= Productos (CU11–CU14) =================
    let productosCache = [];

    async function cargarProductos() {
        if (!(await prepararSedes())) return;
        const texto = $("buscar-producto").value.trim();
        const soloBajo = $("solo-bajo").checked;
        const params = [sedeParam(), texto ? "texto=" + encodeURIComponent(texto) : "", soloBajo ? "soloStockBajo=true" : ""]
            .filter(Boolean).join("&");
        try {
            const lista = await api("/api/productos" + (params ? "?" + params : ""));
            productosCache = lista;
            const cuerpo = $("tabla-productos");
            cuerpo.replaceChildren();
            lista.forEach(p => {
                const tr = document.createElement("tr");
                if (p.stockBajo) tr.className = "fila-baja"; // RF08: alerta visual
                const precio = td(p.precioVenta === null ? "Sin precio" : soles(p.precioVenta), "num" + (p.precioVenta === null ? " sin-precio" : ""));
                const may = td(p.precioMayorista === null ? "—" : `${soles(p.precioMayorista)} (≥${p.cantidadMinMayorista})`, "num");
                tr.append(td(p.codigo, "mono"), td(p.nombre), precio, may, td(String(p.stock), "num stock"), td(String(p.stockMinimo), "num"));
                const acc = document.createElement("td");
                const caja = document.createElement("div");
                caja.className = "acciones-fila";
                caja.append(
                    botonMini("Editar", () => abrirProducto(p)),
                    botonMini("Kardex", () => abrirKardex(p)),
                    botonMini("Ajustar", () => abrirAjuste(p)),
                    botonMini("Dar de baja", () => bajaProducto(p), true));
                acc.appendChild(caja);
                tr.appendChild(acc);
                cuerpo.appendChild(tr);
            });
            // CU12 flujos 2.1 y 4.1
            $("productos-vacio").textContent = (texto || soloBajo) ? "No se encontraron productos" : "No hay productos registrados";
            $("productos-vacio").hidden = lista.length > 0;
        } catch (err) {
            avisar(err.message, "error");
        }
    }

    $("form-buscar-producto").addEventListener("submit", (e) => { e.preventDefault(); cargarProductos(); });
    $("solo-bajo").addEventListener("change", cargarProductos);

    let productoEditando = null;

    function abrirProducto(p) {
        productoEditando = p || null;
        const f = $("form-producto");
        f.reset();
        alerta("prod-alerta", "");
        $("prod-titulo").textContent = p ? `Editar ${p.codigo}` : "Registrar producto";
        if (p) {
            f.nombre.value = p.nombre;
            f.descripcion.value = p.descripcion || "";
            f.margenUtilidad.value = p.margenUtilidad;
            f.precioVenta.value = p.precioVenta ?? "";
            f.precioMayorista.value = p.precioMayorista ?? "";
            f.cantidadMinMayorista.value = p.cantidadMinMayorista ?? "";
            f.stockMinimo.value = p.stockMinimo;
        } else {
            f.stockMinimo.value = 0;
        }
        $("dlg-producto").showModal();
        f.nombre.focus();
    }

    $("btn-nuevo-producto").addEventListener("click", () => abrirProducto(null));

    $("form-producto").addEventListener("submit", async (e) => {
        e.preventDefault();
        const f = e.target;
        const datos = {
            nombre: f.nombre.value.trim(),
            descripcion: f.descripcion.value.trim() || null,
            margenUtilidad: numOVacio(f.margenUtilidad.value),
            precioVenta: numOVacio(f.precioVenta.value),
            precioMayorista: numOVacio(f.precioMayorista.value),
            cantidadMinMayorista: numOVacio(f.cantidadMinMayorista.value),
            stockMinimo: numOVacio(f.stockMinimo.value)
        };
        if (!datos.nombre || datos.margenUtilidad === null || datos.stockMinimo === null) {
            alerta("prod-alerta", "Complete el nombre, el % de utilidad y el stock mínimo"); // CU11 3.1
            return;
        }
        // Avisos que el Encargado puede confirmar: nombre similar (CU11 4.1) y precio bajo el costo (PS4-12).
        const confirmados = { similar: false, precio: false };
        const guardar = () => productoEditando
            ? api(`/api/productos/${productoEditando.id}?confirmarSimilar=${confirmados.similar}&confirmarPrecioBajoCosto=${confirmados.precio}`,
                { method: "PUT", body: datos })
            : api(`/api/productos?confirmarSimilar=${confirmados.similar}`, { method: "POST", body: datos });
        try {
            let r = null;
            while (!r) {
                try {
                    r = await guardar();
                } catch (err) {
                    const avisos = {
                        NOMBRE_SIMILAR: ["similar", "Nombre parecido", "¿Desea guardarlo de todos modos?", "Sí, guardar"],
                        PRECIO_BAJO_COSTO: ["precio", "Precio por debajo del costo", "¿Desea guardar este precio de todos modos?", "Sí, guardar"]
                    }[err.codigo];
                    if (!avisos || confirmados[avisos[0]]) throw err;
                    $("dlg-producto").close();
                    const ok = await confirmar(avisos[1], err.message + ". " + avisos[2], avisos[3]);
                    if (!ok) { $("dlg-producto").showModal(); return; }
                    confirmados[avisos[0]] = true;
                }
            }
            $("dlg-producto").close();
            avisar(productoEditando ? `Producto ${r.codigo} actualizado` : `Producto ${r.codigo} registrado`);
            cargarProductos();
        } catch (err) {
            if (!$("dlg-producto").open) $("dlg-producto").showModal();
            alerta("prod-alerta", err.message);
        }
    });

    async function bajaProducto(p) {
        const ok = await confirmar("Dar de baja producto",
            `¿Dar de baja ${p.codigo} ${p.nombre}? Dejará de aparecer en el listado y en las búsquedas; su historial se conserva.`,
            "Sí, dar de baja");
        if (!ok) return; // CU14 3.1
        try {
            await api(`/api/productos/${p.id}/baja`, { method: "PATCH" });
            avisar(`${p.codigo} fue dado de baja`);
            cargarProductos();
        } catch (err) {
            avisar(err.message, "error");
        }
    }

    // ---------- Ajuste (C18) ----------
    let productoAjuste = null;
    function abrirAjuste(p) {
        productoAjuste = p;
        $("form-ajuste").reset();
        alerta("aj-alerta", "");
        $("aj-producto").textContent = `${p.codigo} ${p.nombre} · stock actual: ${p.stock}`;
        $("dlg-ajuste").showModal();
        $("aj-cantidad").focus();
    }

    $("form-ajuste").addEventListener("submit", async (e) => {
        e.preventDefault();
        const f = e.target;
        const cantidad = numOVacio(f.cantidad.value);
        if (!cantidad || !f.motivo.value) {
            alerta("aj-alerta", "Ingrese una cantidad distinta de cero y el motivo");
            return;
        }
        try {
            const m = await api("/api/inventario/ajustes", {
                method: "POST",
                body: { productoId: productoAjuste.id, sedeId: esGeneral ? sedeActual : null, cantidad,
                        motivo: f.motivo.value, observacion: f.observacion.value.trim() || null }
            });
            $("dlg-ajuste").close();
            avisar(`Ajuste registrado. Nuevo stock: ${m.stockResultante}`);
            cargarProductos();
        } catch (err) {
            alerta("aj-alerta", err.message);
        }
    });

    // ---------- Kardex (HU2.10) ----------
    const TIPOS = { INGRESO: "Ingreso", VENTA: "Venta", ANULACION_VENTA: "Anulación", DEVOLUCION: "Devolución", AJUSTE: "Ajuste" };
    const MOTIVOS = { CONTEO_FISICO: "Conteo físico", MERMA: "Merma", ROTURA: "Rotura", ROBO: "Robo", OTRO: "Otro" };

    async function abrirKardex(p) {
        $("kx-producto").textContent = `${p.codigo} ${p.nombre} · stock actual: ${p.stock} · costo promedio: ${soles(p.costoPromedio)}`;
        const cuerpo = $("tabla-kardex");
        cuerpo.replaceChildren();
        try {
            const lista = await api(`/api/inventario/kardex?productoId=${p.id}${esGeneral ? "&sedeId=" + sedeActual : ""}`);
            lista.forEach(m => {
                const tr = document.createElement("tr");
                const tipo = document.createElement("td");
                const s = document.createElement("span");
                s.className = "tipo";
                s.textContent = TIPOS[m.tipo];
                tipo.appendChild(s);
                const motivo = [MOTIVOS[m.motivo], m.observacion].filter(Boolean).join(" · ") || "—";
                tr.append(td(fechaHora(m.fecha)), tipo,
                    td((m.cantidad > 0 ? "+" : "") + m.cantidad, "num " + (m.cantidad > 0 ? "positivo" : "negativo")),
                    td(String(m.stockResultante), "num"), td(soles(m.costoUnitario), "num"), td(motivo), td(m.empleado));
                cuerpo.appendChild(tr);
            });
            $("kardex-vacio").hidden = lista.length > 0;
            $("dlg-kardex").showModal();
        } catch (err) {
            avisar(err.message, "error");
        }
    }

    // ================= Ingreso de mercadería (CU26, HU2.8) =================
    async function prepararIngreso() {
        if (!(await prepararSedes())) return;
        try {
            const [prods, provs] = await Promise.all([api("/api/productos?" + sedeParam()), api("/api/proveedores")]);
            const selProd = $("ing-producto");
            const elegido = selProd.value;
            selProd.replaceChildren(new Option("Seleccione…", ""),
                ...prods.map(p => new Option(`${p.codigo} · ${p.nombre}`, p.id)));
            selProd.value = elegido;
            const selProv = $("ing-proveedor");
            const provElegido = selProv.value;
            selProv.replaceChildren(new Option(provs.some(p => p.activo) ? "Seleccione…" : "Registre primero un proveedor", ""),
                ...provs.filter(p => p.activo).map(p => new Option(p.nombre, p.id)));
            selProv.value = provElegido;
            if (!$("ing-fecha").value) $("ing-fecha").value = hoy();
            $("ing-fecha").max = hoy();
        } catch (err) {
            avisar(err.message, "error");
        }
        cargarIngresos();
    }

    function datosIngreso() {
        const f = $("form-ingreso");
        return {
            productoId: numOVacio(f.productoId.value),
            sedeId: esGeneral ? sedeActual : null,
            proveedorId: numOVacio(f.proveedorId.value),
            cantidad: numOVacio(f.cantidad.value),
            costoUnitario: numOVacio(f.costoUnitario.value),
            fechaIngreso: f.fechaIngreso.value || null,
            fechaVencimiento: f.fechaVencimiento.value || null,
            actualizarPrecio: $("ing-actualizar").checked,
            nuevoPrecioVenta: numOVacio($("ing-nuevo-precio").value)
        };
    }

    // HU2.8: al cambiar producto, cantidad o costo, se recalcula el PVP sugerido (sin guardar).
    let temporizador = null;
    function simular() {
        clearTimeout(temporizador);
        temporizador = setTimeout(async () => {
            const d = datosIngreso();
            const caja = $("ing-simulacion");
            if (!d.productoId || !d.cantidad || d.cantidad < 1 || !d.costoUnitario || d.costoUnitario <= 0) {
                caja.hidden = true;
                return;
            }
            try {
                const s = await api("/api/inventario/ingresos/simular", {
                    method: "POST", body: { ...d, proveedorId: d.proveedorId || 0, fechaIngreso: d.fechaIngreso || hoy() }
                });
                $("sim-stock").textContent = `${s.stockActual} → ${s.stockNuevo}`;
                $("sim-costo").textContent = `${soles(s.costoPromedioActual)} → ${soles(s.costoPromedioNuevo)}`;
                $("sim-precio").textContent = s.precioVentaActual === null ? "Sin precio" : soles(s.precioVentaActual);
                $("sim-pvp").textContent = soles(s.pvpSugerido);
                $("ing-nuevo-precio").value = Number(s.pvpSugerido).toFixed(2);
                // Si el producto aún no tiene precio, se propone fijarlo (PS2-1).
                $("ing-actualizar").checked = s.precioVentaActual === null;
                // PS4-12: precios que quedarían por debajo del nuevo costo promedio.
                $("sim-avisos").textContent = s.advertencias.length ? "⚠ " + s.advertencias.join(". ") + ". Se vendería con pérdida." : "";
                $("sim-avisos").hidden = s.advertencias.length === 0;
                caja.hidden = false;
            } catch {
                caja.hidden = true;
            }
        }, 350);
    }
    ["ing-producto", "ing-cantidad", "ing-costo"].forEach(id => $(id).addEventListener("input", simular));

    $("form-ingreso").addEventListener("submit", async (e) => {
        e.preventDefault();
        const d = datosIngreso();
        if (!d.productoId || !d.proveedorId || !d.cantidad || !d.costoUnitario || !d.fechaIngreso) {
            alerta("ing-alerta", "Complete el producto, el proveedor, la cantidad, el costo y la fecha"); // CU26 4.1
            return;
        }
        if (d.cantidad <= 0) {
            alerta("ing-alerta", "La cantidad debe ser mayor que cero");
            return;
        }
        alerta("ing-alerta", "");
        try {
            const r = await api("/api/inventario/ingresos", { method: "POST", body: d });
            avisar(r.mensaje + (d.actualizarPrecio ? ` · Precio de venta: ${soles(r.precioVenta)}` : ""));
            if (r.advertencias.length) avisar("⚠ " + r.advertencias.join(". "), "error"); // PS4-12
            const f = $("form-ingreso");
            f.cantidad.value = "";
            f.costoUnitario.value = "";
            f.fechaVencimiento.value = "";
            $("ing-actualizar").checked = false;
            $("ing-simulacion").hidden = true;
            cargarIngresos();
        } catch (err) {
            alerta("ing-alerta", err.message);
        }
    });

    async function cargarIngresos() {
        try {
            const lista = await api("/api/inventario/ingresos" + (esGeneral ? "?sedeId=" + sedeActual : ""));
            const cuerpo = $("tabla-ingresos");
            cuerpo.replaceChildren();
            lista.forEach(i => {
                const tr = document.createElement("tr");
                tr.append(td(fecha(i.fechaIngreso + "T12:00:00")), td(`${i.productoCodigo} ${i.productoNombre}`), td(i.proveedorNombre),
                    td(String(i.cantidad), "num"), td(soles(i.costoUnitario), "num"),
                    td(i.fechaVencimiento ? fecha(i.fechaVencimiento + "T12:00:00") : "—"));
                cuerpo.appendChild(tr);
            });
            $("ingresos-vacio").hidden = lista.length > 0;
        } catch (err) {
            avisar(err.message, "error");
        }
    }

    // ================= Proveedores =================
    async function cargarProveedores() {
        try {
            const lista = await api("/api/proveedores");
            const cuerpo = $("tabla-proveedores");
            cuerpo.replaceChildren();
            lista.forEach(p => {
                const tr = document.createElement("tr");
                const estado = document.createElement("td");
                const s = document.createElement("span");
                s.className = "estado " + (p.activo ? "estado-activo" : "estado-baja");
                s.textContent = p.activo ? "Activo" : "De baja";
                estado.appendChild(s);
                const acc = document.createElement("td");
                if (p.activo) acc.appendChild(botonMini("Dar de baja", () => bajaProveedor(p), true));
                tr.append(td(p.nombre), td(p.ruc || "—", "mono"), td(p.telefono || "—"), estado, acc);
                cuerpo.appendChild(tr);
            });
            $("proveedores-vacio").hidden = lista.length > 0;
        } catch (err) {
            avisar(err.message, "error");
        }
    }

    $("btn-nuevo-proveedor").addEventListener("click", () => {
        $("form-proveedor").reset();
        alerta("prov-alerta", "");
        $("dlg-proveedor").showModal();
        $("prov-nombre").focus();
    });

    $("form-proveedor").addEventListener("submit", async (e) => {
        e.preventDefault();
        const f = e.target;
        const datos = { nombre: f.nombre.value.trim(), ruc: f.ruc.value.trim() || null, telefono: f.telefono.value.trim() || null };
        if (!datos.nombre) { alerta("prov-alerta", "Ingrese el nombre del proveedor"); return; }
        try {
            const p = await api("/api/proveedores", { method: "POST", body: datos });
            $("dlg-proveedor").close();
            avisar(`Proveedor ${p.nombre} registrado`);
            cargarProveedores();
        } catch (err) {
            alerta("prov-alerta", err.message);
        }
    });

    async function bajaProveedor(p) {
        const ok = await confirmar("Dar de baja proveedor",
            `¿Dar de baja a ${p.nombre}? No aparecerá en nuevos ingresos; su historial se conserva.`, "Sí, dar de baja");
        if (!ok) return;
        try {
            await api(`/api/proveedores/${p.id}/baja`, { method: "PATCH" });
            avisar(`${p.nombre} fue dado de baja`);
            cargarProveedores();
        } catch (err) {
            avisar(err.message, "error");
        }
    }

    // Registro de módulos en el panel (panel.js llama a estas funciones al abrir cada vista).
    window.Modulos.productos = cargarProductos;
    window.Modulos.ingresos = prepararIngreso;
    window.Modulos.proveedores = cargarProveedores;
})();
