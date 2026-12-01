// FERRECORP · Padrón local de DNI/RUC (C27): estado, carga de CSV y vaciado.
"use strict";

(function () {
    if (!window.Panel || window.Panel.yo.rol !== "ENCARGADO") return;
    const { esGeneral, avisar } = window.Panel;
    const $ = (id) => document.getElementById(id);
    const PROVEEDORES = { padron: "Padrón local (base de datos)", decolecta: "Decolecta (API)", apiperu: "ApiPeru (API)", ninguno: "Ninguno: registro manual" };

    async function cargarEstado() {
        try {
            const e = await api("/api/padron");
            $("pd-proveedor").textContent = PROVEEDORES[e.proveedorActivo] || e.proveedorActivo;
            $("pd-dni").textContent = e.dni.toLocaleString("es-PE");
            $("pd-ruc").textContent = e.ruc.toLocaleString("es-PE");
            // Solo el Encargado general carga y vacía el padrón.
            document.querySelectorAll("#vista-padron form button, #vista-padron form input").forEach(el => el.disabled = !esGeneral);
        } catch (err) {
            avisar(err.message, "error");
        }
    }

    /** Sube el archivo con el token; {@code api()} solo envía JSON. */
    async function subir(tipo, archivo, rucOficial) {
        const datos = new FormData();
        datos.append("archivo", archivo);
        const resp = await fetch(`/api/padron/${tipo}/importar?rucOficial=${rucOficial}`, {
            method: "POST", headers: { "Authorization": "Bearer " + Sesion.token() }, body: datos
        });
        const renovado = resp.headers.get("X-Token-Renovado");
        if (renovado) sessionStorage.setItem("fc_token", renovado);
        const cuerpo = await resp.json().catch(() => null);
        if (resp.status === 401) { Sesion.cerrar("Su sesión expiró. Vuelva a iniciar sesión."); throw new Error("Sesión expirada"); }
        if (!resp.ok) throw new Error((cuerpo && cuerpo.mensaje) || "No se pudo cargar el archivo");
        return cuerpo;
    }

    function mostrarResultado(r) {
        const caja = $("pd-resultado");
        caja.hidden = false;
        caja.replaceChildren();
        const h = document.createElement("h3");
        h.textContent = `Carga de ${r.tipo}: ${r.cargadas.toLocaleString("es-PE")} de ${r.leidas.toLocaleString("es-PE")} filas`;
        const p = document.createElement("p");
        p.className = "ayuda";
        p.textContent = `Rechazadas: ${r.rechazadas}. Total en el padrón: ${r.totalEnPadron.toLocaleString("es-PE")}.`;
        caja.append(h, p);
        if (r.errores.length) {
            const ul = document.createElement("ul");
            ul.className = "ayuda";
            r.errores.forEach(e => { const li = document.createElement("li"); li.textContent = e; ul.appendChild(li); });
            caja.appendChild(ul);
        }
    }

    async function enviar(e, tipo) {
        e.preventDefault();
        const input = $(tipo === "DNI" ? "pd-archivo-dni" : "pd-archivo-ruc");
        if (!input.files.length) { avisar("Seleccione un archivo CSV", "error"); return; }
        const boton = e.target.querySelector("button[type='submit']");
        boton.disabled = true;
        try {
            const r = await subir(tipo, input.files[0], tipo === "RUC" && $("pd-oficial").checked);
            mostrarResultado(r);
            avisar(`${r.cargadas.toLocaleString("es-PE")} ${tipo} cargados`);
            input.value = "";
            cargarEstado();
        } catch (err) {
            avisar(err.message, "error");
        } finally {
            boton.disabled = false;
        }
    }
    $("form-padron-dni").addEventListener("submit", (e) => enviar(e, "DNI"));
    $("form-padron-ruc").addEventListener("submit", (e) => enviar(e, "RUC"));

    document.querySelectorAll("#vista-padron [data-vaciar]").forEach(b => b.addEventListener("click", async () => {
        const tipo = b.dataset.vaciar;
        // Borrado definitivo del padrón: se confirma siempre. Los clientes ya registrados no se tocan.
        if (!window.confirm(`¿Vaciar el padrón de ${tipo}? Se borran todos sus registros y no se puede deshacer. Los clientes ya registrados no cambian.`)) return;
        try {
            const r = await api(`/api/padron/${tipo}`, { method: "DELETE" });
            avisar(r.mensaje);
            cargarEstado();
        } catch (err) {
            avisar(err.message, "error");
        }
    }));

    window.Modulos.padron = cargarEstado;
})();
