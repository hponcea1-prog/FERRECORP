// FERRECORP · Configuración del Encargado: QR de Yape del negocio (RF24, C16).
"use strict";

(function () {
    if (!window.Panel || window.Panel.yo.rol !== "ENCARGADO") return;
    const { esGeneral, avisar } = window.Panel;
    const $ = (id) => document.getElementById(id);
    let urlActual = null;

    async function cargarQr() {
        try {
            const url = await imagenProtegida("/api/yape/qr");
            if (urlActual) URL.revokeObjectURL(urlActual);
            urlActual = url;
            $("cfg-yape-img").hidden = !url;
            if (url) $("cfg-yape-img").src = url;
            $("cfg-yape-vacio").hidden = !!url;
            $("cfg-yape-quitar").hidden = !url;
        } catch (err) {
            avisar(err.message, "error");
        }
        // Solo el Encargado general sube o quita el QR.
        $("cfg-yape-permiso").hidden = esGeneral;
        document.querySelectorAll("#form-yape input, #form-yape button").forEach(el => el.disabled = !esGeneral);
    }

    $("form-yape").addEventListener("submit", async (e) => {
        e.preventDefault();
        const archivo = $("cfg-yape-archivo").files[0];
        if (!archivo) { avisar("Seleccione la imagen del QR", "error"); return; }
        if (archivo.size > 2 * 1024 * 1024) { avisar("La imagen no puede pesar más de 2 MB", "error"); return; }
        const datos = new FormData();
        datos.append("imagen", archivo);
        try {
            const resp = await fetch("/api/yape/qr", { method: "POST", headers: { "Authorization": "Bearer " + Sesion.token() }, body: datos });
            const renovado = resp.headers.get("X-Token-Renovado");
            if (renovado) sessionStorage.setItem("fc_token", renovado);
            const cuerpo = await resp.json().catch(() => null);
            if (!resp.ok) throw new Error((cuerpo && cuerpo.mensaje) || "No se pudo guardar el QR");
            avisar(cuerpo.mensaje);
            $("cfg-yape-archivo").value = "";
            cargarQr();
        } catch (err) {
            avisar(err.message, "error");
        }
    });

    $("cfg-yape-quitar").addEventListener("click", async () => {
        if (!window.confirm("¿Quitar el QR de Yape? Los cajeros ya no lo verán al cobrar.")) return;
        try {
            avisar((await api("/api/yape/qr", { method: "DELETE" })).mensaje);
            cargarQr();
        } catch (err) {
            avisar(err.message, "error");
        }
    });

    window.Modulos.configuracion = cargarQr;
})();
