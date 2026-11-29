// FERRECORP · panel principal según el rol (RF02, RNF05) y gestión de empleados y sedes.
"use strict";

(function () {
    const yo = Sesion.empleado();
    if (!Sesion.token() || !yo) {
        location.href = "/";
        return;
    }
    Inactividad.iniciar();

    const $ = (id) => document.getElementById(id);
    const ROLES = { ENCARGADO: "Encargado", VENDEDOR: "Vendedor", CAJERO: "Cajero" };
    const esGeneral = yo.rol === "ENCARGADO" && yo.sedeId === null;

    // ---------- Barra superior ----------
    $("usr-nombre").textContent = yo.nombres;
    $("usr-rol").textContent = ROLES[yo.rol].toUpperCase();
    $("usr-sede").textContent = yo.sedeNombre;
    $("btn-salir").addEventListener("click", () => Sesion.cerrar());

    // ---------- Menú por rol ----------
    // Lo que el rol todavía no tiene se muestra deshabilitado con su sprint.
    const MENUS = {
        ENCARGADO: [
            { id: "dashboard", texto: "Dashboard" }, // PS7-2: primera opción y pantalla de inicio
            { id: "empleados", texto: "Empleados" },
            { id: "sedes", texto: "Sedes" },
            { id: "productos", texto: "Productos" },
            { id: "ingresos", texto: "Ingreso de mercadería" },
            { id: "proveedores", texto: "Proveedores" },
            { id: "clientes", texto: "Clientes" },
            { id: "padron", texto: "Padrón DNI/RUC" },
            { id: "cajas", texto: "Cajas" },
            { id: "ventas", texto: "Ventas" },
            { id: "comprobantes", texto: "Comprobantes" },
            { id: "finanzas", texto: "Finanzas" },
            { id: "configuracion", texto: "Configuración" }
        ],
        VENDEDOR: [
            { id: "nuevo-ticket", texto: "Nuevo ticket" },
            { id: "mis-tickets", texto: "Mis tickets de hoy" }
        ],
        CAJERO: [
            { id: "mi-caja", texto: "Mi caja" },
            { id: "cobrar", texto: "Cobrar" }
        ]
    };

    const menu = $("menu");
    // Cada <section id="vista-xxx"> es una vista. Los módulos de otros archivos se registran en window.Modulos.
    const vistas = {};
    document.querySelectorAll("section[id^='vista-']").forEach(s => vistas[s.id.slice(6)] = s);
    window.Modulos = window.Modulos || {};

    function mostrarVista(opcion, boton) {
        Object.values(vistas).forEach(v => v.hidden = true);
        menu.querySelectorAll("button").forEach(b => b.classList.remove("activo"));
        boton.classList.add("activo");
        vistas[opcion.id].hidden = false;
        if (opcion.id === "empleados") cargarEmpleados();
        if (opcion.id === "sedes") cargarSedes();
        if (window.Modulos[opcion.id]) window.Modulos[opcion.id]();
        if (opcion.id === "proximo") {
            $("proximo-titulo").textContent = opcion.titulo;
            $("proximo-texto").textContent = opcion.detalle;
        }
    }

    // Datos compartidos con los módulos (inventario.js).
    window.Panel = { yo, esGeneral, avisar, celda: (t, c) => celda(t, c) };

    let primero = null;
    const botones = {};
    // Abre una vista desde otro módulo (por ejemplo, una alerta del dashboard).
    window.Panel.ir = (id) => { if (botones[id]) mostrarVista(...botones[id]); };
    MENUS[yo.rol].forEach(opcion => {
        const b = document.createElement("button");
        b.type = "button";
        b.textContent = opcion.texto;
        if (opcion.proximo) {
            b.disabled = true;
            const s = document.createElement("span");
            s.className = "proximo";
            s.textContent = opcion.proximo;
            b.appendChild(s);
        } else {
            b.addEventListener("click", () => mostrarVista(opcion, b));
            botones[opcion.id] = [opcion, b];
            primero = primero || [opcion, b];
        }
        menu.appendChild(b);
    });
    // Se espera a que carguen los demás módulos (inventario.js, ventas.js) para abrir la primera vista.
    if (primero) document.addEventListener("DOMContentLoaded", () => mostrarVista(primero[0], primero[1]));

    // ---------- Utilidades de diálogos ----------
    document.querySelectorAll("dialog [data-cerrar]").forEach(b =>
        b.addEventListener("click", () => b.closest("dialog").close()));

    function alertaEn(id, mensaje) {
        const a = $(id);
        a.textContent = mensaje || "";
        a.hidden = !mensaje;
    }

    function celda(texto, clase) {
        const td = document.createElement("td");
        td.textContent = texto;
        if (clase) td.className = clase;
        return td;
    }

    function celdaEstado(activo, textoActivo = "Activo", textoInactivo = "De baja") {
        const td = document.createElement("td");
        const s = document.createElement("span");
        s.className = "estado " + (activo ? "estado-activo" : "estado-baja");
        s.textContent = activo ? textoActivo : textoInactivo;
        td.appendChild(s);
        return td;
    }

    // ---------- Empleados (CU17, CU18, CU19) ----------
    let filtroActual = "";

    async function cargarEmpleados() {
        const cuerpo = $("tabla-empleados");
        const vacio = $("empleados-vacio");
        try {
            const ruta = "/api/empleados" + (filtroActual ? "?nombre=" + encodeURIComponent(filtroActual) : "");
            const lista = await api(ruta);
            cuerpo.replaceChildren();
            lista.forEach(e => {
                const tr = document.createElement("tr");
                tr.append(celda(e.nombres), celda(e.usuario, "mono"), celda(ROLES[e.rol]),
                    celda(e.sedeNombre), celdaEstado(e.activo));
                const acciones = document.createElement("td");
                if (e.activo && e.id !== yo.id) {
                    const b = document.createElement("button");
                    b.type = "button";
                    b.className = "btn btn-peligro";
                    b.textContent = "Dar de baja";
                    b.addEventListener("click", () => pedirBaja(e));
                    acciones.appendChild(b);
                }
                tr.appendChild(acciones);
                cuerpo.appendChild(tr);
            });
            // CU18 flujos 2.1 y 3.1
            vacio.textContent = filtroActual ? "No se encontraron empleados" : "No hay empleados registrados";
            vacio.hidden = lista.length > 0;
        } catch (err) {
            avisar(err.message, "error");
        }
    }

    $("form-buscar").addEventListener("submit", (e) => {
        e.preventDefault();
        filtroActual = $("buscar-nombre").value.trim();
        cargarEmpleados();
    });

    // Opciones de sede según el rol elegido y el alcance del Encargado (T3).
    let sedesCache = [];
    function llenarSedes() {
        const select = $("emp-sede");
        const rol = $("emp-rol").value;
        select.replaceChildren();
        if (!esGeneral) {
            select.append(new Option(yo.sedeNombre, yo.sedeId));
            select.disabled = true;
            return;
        }
        select.disabled = false;
        if (rol === "ENCARGADO") select.append(new Option("Todas las sedes", ""));
        else select.append(new Option("Seleccione…", ""));
        sedesCache.filter(s => s.activo).forEach(s => select.append(new Option(s.nombre, s.id)));
    }
    $("emp-rol").addEventListener("change", llenarSedes);

    $("btn-nuevo-empleado").addEventListener("click", async () => {
        $("form-empleado").reset();
        alertaEn("emp-alerta", "");
        if (esGeneral) {
            try { sedesCache = await api("/api/sedes"); } catch (err) { avisar(err.message, "error"); return; }
        }
        llenarSedes();
        $("dlg-empleado").showModal();
        $("emp-nombres").focus();
    });

    $("form-empleado").addEventListener("submit", async (e) => {
        e.preventDefault();
        const f = e.target;
        const datos = {
            nombres: f.nombres.value.trim(),
            usuario: f.usuario.value.trim(),
            password: f.password.value,
            rol: f.rol.value || null,
            sedeId: f.sedeId.value ? Number(f.sedeId.value) : null
        };
        // CU17 flujo 3.1: datos incompletos
        if (!datos.nombres || !datos.usuario || !datos.password || !datos.rol) {
            alertaEn("emp-alerta", "Complete todos los datos del empleado");
            return;
        }
        try {
            const nuevo = await api("/api/empleados", { method: "POST", body: datos });
            $("dlg-empleado").close();
            avisar(`Empleado ${nuevo.nombres} registrado correctamente`);
            cargarEmpleados();
        } catch (err) {
            alertaEn("emp-alerta", err.message); // CU17 flujo 4.1: «El usuario ya existe»
            if (err.message === "El usuario ya existe") f.usuario.select();
        }
    });

    let pendienteBaja = null;
    function pedirBaja(empleado) {
        pendienteBaja = empleado;
        $("baja-texto").textContent =
            `¿Dar de baja a ${empleado.nombres} (${empleado.usuario})? Ya no podrá iniciar sesión, pero su historial se conserva.`;
        $("dlg-baja").showModal();
    }

    $("btn-confirmar-baja").addEventListener("click", async () => {
        if (!pendienteBaja) return;
        try {
            await api(`/api/empleados/${pendienteBaja.id}/baja`, { method: "PATCH" });
            avisar(`${pendienteBaja.nombres} fue dado de baja`);
            cargarEmpleados();
        } catch (err) {
            avisar(err.message, "error");
        } finally {
            pendienteBaja = null;
            $("dlg-baja").close();
        }
    });

    // ---------- Sedes (C09) ----------
    $("btn-nueva-sede").hidden = !esGeneral;

    async function cargarSedes() {
        const cuerpo = $("tabla-sedes");
        try {
            const lista = await api("/api/sedes");
            sedesCache = lista;
            cuerpo.replaceChildren();
            lista.forEach(s => {
                const tr = document.createElement("tr");
                tr.append(celda(s.nombre), celda(s.direccion), celda(s.codigoEstablecimiento, "mono"),
                    celdaEstado(s.activo, "Activa", "Inactiva"));
                cuerpo.appendChild(tr);
            });
            $("sedes-vacio").hidden = lista.length > 0;
        } catch (err) {
            avisar(err.message, "error");
        }
    }

    $("btn-nueva-sede").addEventListener("click", () => {
        $("form-sede").reset();
        alertaEn("sede-alerta", "");
        $("dlg-sede").showModal();
        $("sede-nombre").focus();
    });

    $("form-sede").addEventListener("submit", async (e) => {
        e.preventDefault();
        const f = e.target;
        const datos = {
            nombre: f.nombre.value.trim(),
            direccion: f.direccion.value.trim(),
            codigoEstablecimiento: f.codigoEstablecimiento.value.trim()
        };
        if (!datos.nombre || !datos.direccion || !datos.codigoEstablecimiento) {
            alertaEn("sede-alerta", "Complete todos los datos de la sede");
            return;
        }
        try {
            const nueva = await api("/api/sedes", { method: "POST", body: datos });
            $("dlg-sede").close();
            avisar(`Sede ${nueva.nombre} registrada correctamente`);
            cargarSedes();
        } catch (err) {
            alertaEn("sede-alerta", err.message);
        }
    });
})();
