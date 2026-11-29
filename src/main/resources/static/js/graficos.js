// FERRECORP · gráficos en SVG propio, sin librerías externas (Sprint 7, PS7-8).
// No usa estilos en línea (la CSP los bloquea): los colores salen de clases en estilos.css.
"use strict";

(function () {
    const NS = "http://www.w3.org/2000/svg";

    function el(nombre, atributos = {}, padre) {
        const e = document.createElementNS(NS, nombre);
        Object.entries(atributos).forEach(([k, v]) => e.setAttribute(k, v));
        if (padre) padre.appendChild(e);
        return e;
    }

    /** Texto emergente nativo al pasar el mouse. */
    function titulo(padre, texto) {
        el("title", {}, padre).textContent = texto;
    }

    /** Escala «bonita» para el eje: máximo redondeado y 4 marcas. */
    function escala(min, max) {
        if (min === max) { max = min + 1; }
        const paso0 = (max - min) / 4;
        const mag = Math.pow(10, Math.floor(Math.log10(paso0)));
        const paso = [1, 2, 2.5, 5, 10].map(m => m * mag).find(p => p >= paso0);
        const inicio = Math.floor(min / paso) * paso;
        const fin = Math.ceil(max / paso) * paso;
        const marcas = [];
        for (let v = inicio; v <= fin + paso / 2; v += paso) marcas.push(Number(v.toFixed(6)));
        return { inicio, fin, marcas };
    }

    const abreviar = (v) => {
        const a = Math.abs(v);
        if (a >= 1e6) return (v / 1e6).toFixed(1) + " M";
        if (a >= 1e3) return (v / 1e3).toFixed(a >= 1e4 ? 0 : 1) + " mil";
        return String(Math.round(v * 100) / 100);
    };

    /**
     * Líneas (tendencia). puntos: [{ etiqueta, detalle, valores: [n, n, …] }]; series: [{ nombre, clase }].
     * formato: función para el texto emergente.
     */
    function lineas(contenedor, puntos, series, formato) {
        contenedor.replaceChildren();
        const W = 720, H = 260, izq = 64, der = 16, arr = 14, abj = 34;
        const svg = el("svg", { viewBox: `0 0 ${W} ${H}`, class: "grafico", role: "img" }, contenedor);
        const valores = puntos.flatMap(p => p.valores);
        const e = escala(Math.min(0, ...valores), Math.max(0, ...valores));
        const x = (i) => izq + (puntos.length === 1 ? (W - izq - der) / 2 : i * (W - izq - der) / (puntos.length - 1));
        const y = (v) => arr + (e.fin - v) * (H - arr - abj) / (e.fin - e.inicio);

        e.marcas.forEach(m => {
            el("line", { x1: izq, x2: W - der, y1: y(m), y2: y(m), class: m === 0 ? "eje-cero" : "eje-linea" }, svg);
            el("text", { x: izq - 8, y: y(m) + 4, class: "eje-texto", "text-anchor": "end" }, svg).textContent = abreviar(m);
        });
        // Como mucho ~10 etiquetas. La última siempre se ve: si queda pegada a la anterior, la reemplaza.
        const cada = Math.max(1, Math.ceil(puntos.length / 10));
        const conEtiqueta = puntos.map((_, i) => i).filter(i => i % cada === 0);
        const ultimo = puntos.length - 1;
        if (conEtiqueta[conEtiqueta.length - 1] !== ultimo) {
            if (ultimo - conEtiqueta[conEtiqueta.length - 1] < cada * 0.7 && conEtiqueta.length > 1) conEtiqueta.pop();
            conEtiqueta.push(ultimo);
        }
        conEtiqueta.forEach(i => {
            el("text", { x: x(i), y: H - 12, class: "eje-texto", "text-anchor": "middle" }, svg).textContent = puntos[i].etiqueta;
        });
        series.forEach((s, k) => {
            const d = puntos.map((p, i) => `${i ? "L" : "M"}${x(i).toFixed(1)},${y(p.valores[k]).toFixed(1)}`).join(" ");
            el("path", { d, class: "serie " + s.clase }, svg);
        });
        // Columnas invisibles para el texto emergente de cada punto.
        const ancho = puntos.length > 1 ? (W - izq - der) / (puntos.length - 1) : W - izq - der;
        puntos.forEach((p, i) => {
            const g = el("g", { class: "punto" }, svg);
            el("rect", { x: x(i) - ancho / 2, y: arr, width: ancho, height: H - arr - abj, class: "zona" }, g);
            series.forEach((s, k) => el("circle", { cx: x(i), cy: y(p.valores[k]), r: 3.5, class: "marca " + s.clase }, g));
            titulo(g, p.detalle + "\n" + series.map((s, k) => `${s.nombre}: ${formato(p.valores[k])}`).join("\n"));
        });
    }

    /** Barras horizontales. filas: [{ nombre, valor, detalle }]. */
    function barras(contenedor, filas, formato) {
        contenedor.replaceChildren();
        if (!filas.length) return;
        const W = 720, alto = 26, izq = 170, der = 110;
        const H = filas.length * alto + 8;
        const svg = el("svg", { viewBox: `0 0 ${W} ${H}`, class: "grafico grafico-barras", role: "img" }, contenedor);
        const max = Math.max(...filas.map(f => Math.abs(f.valor)), 1);
        filas.forEach((f, i) => {
            const g = el("g", {}, svg);
            const yy = 4 + i * alto;
            const nombre = f.nombre.length > 24 ? f.nombre.slice(0, 23) + "…" : f.nombre;
            el("text", { x: izq - 8, y: yy + 16, class: "eje-texto barra-nombre", "text-anchor": "end" }, g).textContent = nombre;
            const w = Math.max(2, Math.abs(f.valor) / max * (W - izq - der));
            el("rect", { x: izq, y: yy + 4, width: w, height: alto - 10, rx: 3, class: f.valor < 0 ? "barra negativa" : "barra" }, g);
            el("text", { x: izq + w + 6, y: yy + 16, class: "eje-texto" }, g).textContent = formato(f.valor);
            titulo(g, f.detalle || `${f.nombre}: ${formato(f.valor)}`);
        });
    }

    window.Graficos = { lineas, barras };
})();
