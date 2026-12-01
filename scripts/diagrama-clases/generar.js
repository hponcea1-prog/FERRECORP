// Genera docs/diagrama-clases.html a partir del código Java.
// Uso (desde la raíz del proyecto):  node scripts/diagrama-clases/generar.js
const fs = require('fs');
const path = require('path');
const { leer } = require('./leer-codigo');

const raiz = path.resolve(__dirname, '../..');
const datos = leer(path.join(raiz, 'src/main/java/com/ferrecorp'));
const hoy = new Date();
datos.fecha = hoy.toLocaleDateString('es-PE', { day: '2-digit', month: '2-digit', year: 'numeric' });

const plantilla = fs.readFileSync(path.join(__dirname, 'plantilla.html'), 'utf8');
const json = JSON.stringify(datos).replace(/</g, '\\u003c');
const salida = path.join(raiz, 'docs/diagrama-clases.html');
fs.writeFileSync(salida, plantilla.replace('/*DATOS*/null', json), 'utf8');
console.log(`Diagrama generado: ${path.relative(raiz, salida)} (${datos.clases.length} clases, ${datos.relaciones.length} relaciones)`);
