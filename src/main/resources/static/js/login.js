// FERRECORP · inicio de sesión (CU01).
"use strict";

(function () {
    // Si ya hay sesión, ir directo al panel.
    if (Sesion.token()) {
        location.href = "/panel.html";
        return;
    }

    const form = document.getElementById("form-login");
    const alerta = document.getElementById("alerta");
    const boton = document.getElementById("btn-ingresar");

    function mostrar(mensaje, tipo = "error") {
        alerta.textContent = mensaje;
        alerta.className = "alerta " + (tipo === "error" ? "alerta-error" : "alerta-info");
        alerta.hidden = false;
    }

    // Motivo del último cierre (inactividad o sesión vencida).
    const motivo = sessionStorage.getItem("fc_motivo");
    if (motivo) {
        mostrar(motivo, "info");
        sessionStorage.removeItem("fc_motivo");
    }

    form.addEventListener("submit", async (e) => {
        e.preventDefault();
        const usuario = form.usuario.value.trim();
        const password = form.password.value;
        if (!usuario || !password) {
            mostrar("Ingrese su usuario y contraseña");
            return;
        }

        boton.disabled = true;
        try {
            const login = await api("/api/auth/login", { method: "POST", body: { usuario, password } });
            Sesion.guardar(login);
            location.href = "/panel.html";
        } catch (err) {
            // CU01 flujos 3.1 y 4.1: «Usuario o contraseña incorrectos» / «Cuenta desactivada».
            mostrar(err.message);
            form.password.value = "";
            form.password.focus();
        } finally {
            boton.disabled = false;
        }
    });
})();
