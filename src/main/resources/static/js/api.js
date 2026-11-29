// FERRECORP · sesión y llamadas a la API (RF03, RNF04).
// El token se guarda en sessionStorage: se borra al cerrar la pestaña.
"use strict";

const Sesion = {
    token() { return sessionStorage.getItem("fc_token"); },
    empleado() {
        const e = sessionStorage.getItem("fc_empleado");
        return e ? JSON.parse(e) : null;
    },
    minutos() { return Number(sessionStorage.getItem("fc_minutos")) || 5; },

    guardar(login) {
        sessionStorage.setItem("fc_token", login.token);
        sessionStorage.setItem("fc_empleado", JSON.stringify(login.empleado));
        sessionStorage.setItem("fc_minutos", String(login.minutosInactividad));
    },

    /** Cierra la sesión y vuelve al login, con un aviso opcional (CU01 flujo 6.1). */
    cerrar(motivo) {
        // C31: avisa al servidor para liberar al usuario y que pueda entrar desde otro equipo.
        // keepalive: el aviso se envía aunque la página ya esté cambiando.
        const token = this.token();
        if (token) {
            fetch("/api/auth/logout", { method: "POST", headers: { "Authorization": "Bearer " + token }, keepalive: true })
                .catch(() => { /* si falla, la sesión vence sola por inactividad */ });
        }
        sessionStorage.removeItem("fc_token");
        sessionStorage.removeItem("fc_empleado");
        sessionStorage.removeItem("fc_minutos");
        if (motivo) sessionStorage.setItem("fc_motivo", motivo);
        location.href = "/";
    }
};

/** Llama a la API con el token. Guarda el token renovado (T4) y lanza Error con el mensaje del servidor. */
async function api(ruta, { method = "GET", body } = {}) {
    const cabeceras = { "Accept": "application/json" };
    if (body !== undefined) cabeceras["Content-Type"] = "application/json";
    const token = Sesion.token();
    if (token) cabeceras["Authorization"] = "Bearer " + token;

    let respuesta;
    try {
        respuesta = await fetch(ruta, { method, headers: cabeceras, body: body === undefined ? undefined : JSON.stringify(body) });
    } catch {
        throw new Error("No se pudo conectar con el servidor");
    }

    const renovado = respuesta.headers.get("X-Token-Renovado");
    if (renovado) {
        sessionStorage.setItem("fc_token", renovado);
        Inactividad.renovado();
    }

    const datos = await respuesta.json().catch(() => null);

    // Token vencido o inexistente en una ruta protegida → vuelta al login.
    if (respuesta.status === 401 && token && ruta !== "/api/auth/login") {
        Sesion.cerrar("Su sesión expiró. Vuelva a iniciar sesión.");
        throw new Error("Sesión expirada");
    }
    if (!respuesta.ok) {
        const error = new Error((datos && datos.mensaje) || "Ocurrió un error inesperado");
        error.codigo = datos && datos.codigo; // ej. NOMBRE_SIMILAR
        error.estado = respuesta.status;
        throw error;
    }
    return datos;
}

/**
 * Descarga una imagen de una ruta protegida (con el token) y devuelve una URL local para {@code <img>},
 * o null si no hay imagen (204). Un {@code <img src>} normal no puede enviar el token.
 */
async function imagenProtegida(ruta) {
    const resp = await fetch(ruta, { headers: { "Authorization": "Bearer " + Sesion.token() }, cache: "no-store" });
    const renovado = resp.headers.get("X-Token-Renovado");
    if (renovado) sessionStorage.setItem("fc_token", renovado);
    if (resp.status === 204) return null;
    if (resp.status === 401) { Sesion.cerrar("Su sesión expiró. Vuelva a iniciar sesión."); throw new Error("Sesión expirada"); }
    if (!resp.ok) throw new Error("No se pudo cargar la imagen");
    return URL.createObjectURL(await resp.blob());
}

/**
 * Cierre por inactividad (RNF04). Cuenta el tiempo sin teclado ni ratón.
 * Mientras haya actividad, renueva el token cada minuto para que el servidor no lo dé por vencido.
 */
const Inactividad = {
    ultimaActividad: Date.now(),
    ultimaRenovacion: Date.now(),

    renovado() { this.ultimaRenovacion = Date.now(); },

    iniciar() {
        const marcar = () => {
            this.ultimaActividad = Date.now();
            if (Date.now() - this.ultimaRenovacion > 60_000) {
                this.ultimaRenovacion = Date.now();
                api("/api/auth/yo").catch(() => {});
            }
        };
        ["mousemove", "mousedown", "keydown", "scroll", "touchstart"].forEach(ev =>
            window.addEventListener(ev, marcar, { passive: true }));

        setInterval(() => {
            if (Date.now() - this.ultimaActividad >= Sesion.minutos() * 60_000) {
                Sesion.cerrar(`Sesión cerrada tras ${Sesion.minutos()} minutos sin actividad.`);
            }
        }, 10_000);
    }
};

/** Aviso flotante breve. */
function avisar(mensaje, tipo = "ok") {
    let caja = document.querySelector(".avisos");
    if (!caja) {
        caja = document.createElement("div");
        caja.className = "avisos";
        document.body.appendChild(caja);
    }
    const aviso = document.createElement("div");
    aviso.className = "aviso" + (tipo === "error" ? " aviso-error" : "");
    aviso.setAttribute("role", "status");
    aviso.textContent = mensaje;
    caja.appendChild(aviso);
    setTimeout(() => aviso.remove(), 4000);
}
