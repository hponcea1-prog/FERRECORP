// Lee las clases Java de src/main/java/com/ferrecorp y devuelve su estructura (clases, miembros y relaciones).
// No usa dependencias: un analizador simple basado en el formato del proyecto.
const fs = require('fs');
const path = require('path');

const CAPAS = {
  controller: 'Controlador', service: 'Servicio', repository: 'Repositorio', model: 'Entidad',
  dto: 'DTO', security: 'Seguridad', integracion: 'Integración', '': 'Aplicación'
};

// Módulo funcional según el nombre de la clase (el primero que coincida).
const MODULOS = [
  ['Acceso y seguridad', /^(Auth|Jwt|Security|SesionesActivas|ProteccionLogin|EmpleadoAutenticado|Empleado|Rol)/],
  ['Ticket de pedido', /^Ticket/],
  ['Caja y cobro', /^(Caja|SesionCaja|Cobro|MiCaja|Yape)/],
  ['Ventas y comprobantes', /^(Venta|Comprobante|SerieComprobante|DocumentoElectronico|Facturacion|Facturador|Nubefact|Reintento|AnulacionVenta|NotaCredito)/],
  ['Devoluciones', /^Devolucion/],
  ['Inventario', /^(Producto|Inventario|StockSede|IngresoMercaderia|Proveedor|ReglasInventario)/],
  ['Clientes y padrón', /^(Cliente|Padron|ConsultaDocumento|Decolecta)/],
  ['Finanzas y dashboard', /^(Gasto|Finanzas|ReporteMensual|Dashboard)/],
  ['Sedes y configuración', /^(Sede|Configuracion|Inicializador)/],
  ['Transversal', /./]
];

function modulo(nombre) { return MODULOS.find(([, re]) => re.test(nombre))[0]; }

// Quita comentarios y reemplaza los textos por marcadores (guardando su valor) para poder contar llaves.
function limpiar(src) {
  const textos = [];
  let out = '', i = 0, javadoc = [];
  while (i < src.length) {
    if (src.startsWith('"""', i)) {
      const f = src.indexOf('"""', i + 3); textos.push(src.slice(i + 3, f)); out += '"§' + (textos.length - 1) + '§"'; i = f + 3;
    } else if (src[i] === '"') {
      let j = i + 1; while (src[j] !== '"') { if (src[j] === '\\') j++; j++; }
      textos.push(src.slice(i + 1, j)); out += '"§' + (textos.length - 1) + '§"'; i = j + 1;
    } else if (src[i] === "'") {
      let j = i + 1; while (src[j] !== "'") { if (src[j] === '\\') j++; j++; } out += "' '"; i = j + 1;
    } else if (src.startsWith('/**', i)) {
      const f = src.indexOf('*/', i); javadoc.push({ pos: out.length, txt: src.slice(i + 3, f) }); out += ' '; i = f + 2;
    } else if (src.startsWith('/*', i)) { i = src.indexOf('*/', i) + 2; out += ' ';
    } else if (src.startsWith('//', i)) { const f = src.indexOf('\n', i); i = f < 0 ? src.length : f;
    } else { out += src[i++]; }
  }
  return { codigo: out, textos, javadoc };
}

const limpiarDoc = t => t.split('\n').map(l => l.replace(/^\s*\*\s?/, '')).join(' ')
  .replace(/\{@code ([^}]*)\}/g, '$1').replace(/\{@link ([^}]*)\}/g, '$1').replace(/<[^>]+>/g, '')
  .replace(/@(param|return|throws)\b.*$/, '').replace(/\s+/g, ' ').trim();

const QUITAR_ANOT = /@[\w.]+(\s*\((?:[^()]|\((?:[^()]|\([^()]*\))*\))*\))?/g;

// Divide un cuerpo (texto entre llaves) en declaraciones de primer nivel.
function declaraciones(cuerpo, base) {
  const res = []; let prof = 0, ini = 0;
  for (let i = 0; i < cuerpo.length; i++) {
    const c = cuerpo[i];
    if (c === '{') { if (prof === 0) { res.push({ cab: cuerpo.slice(ini, i), conCuerpo: true, ini: i, pos: base + ini }); } prof++; }
    else if (c === '}') { prof--; if (prof === 0) { res[res.length - 1].fin = i; ini = i + 1; } }
    else if (c === ';' && prof === 0) { res.push({ cab: cuerpo.slice(ini, i), conCuerpo: false, pos: base + ini }); ini = i + 1; }
  }
  return res;
}

function tipoSimple(t) { return t.replace(/\s+/g, ' ').replace(/java\.(util|time|math)\./g, '').trim(); }
function textoDe(s, textos) { return s.replace(/"§(\d+)§"/g, (_, n) => '"' + textos[+n] + '"'); }
function valorAnot(anots, nombre, textos) {
  const m = anots.match(new RegExp('@' + nombre + '\\s*(\\(([^)]*)\\))?'));
  if (!m) return null; if (!m[2]) return '';
  const t = m[2].match(/"§(\d+)§"/); return t ? textos[+t[1]] : '';
}

function analizarTipo(cab, cuerpo, ctx, base) {
  const anots = (cab.match(QUITAR_ANOT) || []).join(' ');
  const limpio = cab.replace(QUITAR_ANOT, ' ').replace(/\s+/g, ' ').trim();
  const m = limpio.match(/\b(class|interface|record|enum)\s+(\w+)(<[^>]*>)?\s*(\(([\s\S]*)\))?\s*(extends\s+([\w<>,. ]+?))?\s*(implements\s+([\w<>,. ]+?))?\s*$/);
  if (!m) return null;
  const t = { nombre: m[2], tipo: m[1], anotaciones: [...anots.matchAll(/@(\w+)/g)].map(x => x[1]),
    abstracta: /\babstract\b/.test(limpio), extiende: [], implementa: [], atributos: [], metodos: [], constantes: [], anidados: [], endpoints: [] };
  if (m[7]) t.extiende = m[7].split(/,(?![^<]*>)/).map(s => s.trim());
  if (m[9]) t.implementa = m[9].split(/,(?![^<]*>)/).map(s => s.trim());
  if (t.tipo === 'interface' && t.extiende.length) { t.implementa = t.extiende; t.extiende = []; }
  if (m[5] !== undefined) {   // componentes de un record
    for (const p of partirParams(m[5])) t.atributos.push({ nombre: p.nombre, tipo: p.tipo, vis: '+', anots: p.anots });
  }
  t.ruta = valorAnot(anots, 'RequestMapping', ctx.textos);
  let decls = declaraciones(cuerpo, base);
  if (t.tipo === 'enum') {
    const primero = cuerpo.indexOf(';');
    const lista = (primero < 0 ? cuerpo : cuerpo.slice(0, primero)).replace(QUITAR_ANOT, '');
    t.constantes = lista.split(',').map(s => s.replace(/\(.*\)/s, '').trim()).filter(s => /^[A-Z_0-9]+$/.test(s));
    decls = primero < 0 ? [] : declaraciones(cuerpo.slice(primero + 1), base + primero + 1);
  }
  for (const d of decls) {
    const anotsD = (d.cab.match(QUITAR_ANOT) || []).join(' ');
    const s = d.cab.replace(QUITAR_ANOT, ' ').replace(/\s+/g, ' ').trim();
    if (!s) continue;
    const vis = /\bprivate\b/.test(s) ? '-' : /\bprotected\b/.test(s) ? '#' : /\bpublic\b/.test(s) || ctx.esInterfaz(t) ? '+' : '~';
    const estatico = /\bstatic\b/.test(s);
    if (/\b(class|interface|record|enum)\s+\w+/.test(s) && d.conCuerpo) {
      const sub = analizarTipo(d.cab, cuerpo.slice(d.ini + 1, d.fin), ctx, base + d.ini + 1);
      if (sub) t.anidados.push(sub);
      continue;
    }
    const iPar = s.indexOf('('), iIg = s.indexOf('=');
    if (iPar < 0 || (iIg >= 0 && iIg < iPar)) {   // atributo
      const dec = (iIg >= 0 ? s.slice(0, iIg) : s).replace(/\b(private|protected|public|static|final|transient|volatile)\b/g, '').trim();
      const mm = dec.match(/^([\w<>\[\],.? ]+?)\s+(\w+)$/);
      if (mm) t.atributos.push({ nombre: mm[2], tipo: tipoSimple(mm[1]), vis, estatico, final: /\bfinal\b/.test(s), anots: anotsD,
        valor: iIg >= 0 && estatico ? textoDe(s.slice(iIg + 1).trim(), ctx.textos).slice(0, 60) : undefined });
      continue;
    }
    const firma = s.slice(0, s.lastIndexOf(')') + 1);
    const mm = firma.match(/^(.*?)(\w+)\s*\(([\s\S]*)\)$/);
    if (!mm) continue;
    const pre = mm[1].replace(/\b(private|protected|public|static|final|abstract|synchronized|default)\b/g, '').trim().replace(/^<[^<>]*(<[^<>]*>[^<>]*)*>\s*/, '').trim();
    const params = partirParams(mm[3]);
    const doc = ctx.docEn(d.pos, d.cab.length);
    if (!pre && mm[2] === t.nombre) { t.constructores = (t.constructores || []).concat([{ params }]); continue; }
    if (!pre) continue;
    const met = { nombre: mm[2], retorno: tipoSimple(pre), params, vis, estatico, abstracto: /\babstract\b/.test(s), doc };
    for (const verbo of ['Get', 'Post', 'Put', 'Patch', 'Delete']) {
      const v = valorAnot(anotsD, verbo + 'Mapping', ctx.textos);
      if (v !== null) { met.http = verbo.toUpperCase() + ' ' + ((t.ruta || '') + v || '/'); t.endpoints.push(met.http); }
    }
    t.metodos.push(met);
  }
  return t;
}

function partirParams(txt) {
  const res = []; let prof = 0, act = '';
  for (const c of txt + ',') {
    if ('<(['.includes(c)) prof++; else if ('>)]'.includes(c)) prof--;
    if (c === ',' && prof === 0) { if (act.trim()) res.push(act.trim()); act = ''; } else act += c;
  }
  return res.map(p => {
    const anots = (p.match(QUITAR_ANOT) || []).join(' ');
    const q = p.replace(QUITAR_ANOT, ' ').replace(/\bfinal\b/, '').replace(/\s+/g, ' ').trim();
    const m = q.match(/^(.+?)\s+(\w+)$/);
    return m ? { tipo: tipoSimple(m[1]), nombre: m[2], anots } : { tipo: q, nombre: '', anots };
  });
}

function leer(raiz) {
  const clases = [];
  const recorrer = dir => fs.readdirSync(dir, { withFileTypes: true }).forEach(e => {
    const p = path.join(dir, e.name);
    if (e.isDirectory()) recorrer(p); else if (e.name.endsWith('.java')) clases.push(leerArchivo(p, raiz));
  });
  recorrer(raiz);
  return relacionar(clases.filter(Boolean));
}

function leerArchivo(archivo, raiz) {
  const fuente = fs.readFileSync(archivo, 'utf8');
  const { codigo, textos, javadoc } = limpiar(fuente);
  const paquete = path.relative(raiz, path.dirname(archivo)).replace(/\\/g, '/');
  const ctx = {
    textos, esInterfaz: t => t.tipo === 'interface',
    docEn(ini, largo) {   // último javadoc dentro del tramo de la declaración (va justo antes de ella)
      const dentro = javadoc.filter(j => j.pos >= ini && j.pos < ini + largo);
      return dentro.length ? limpiarDoc(dentro[dentro.length - 1].txt) : undefined;
    }
  };
  // Primer tipo de nivel superior
  const decls = declaraciones(codigo, 0);
  const d = decls.find(x => x.conCuerpo && /\b(class|interface|record|enum)\s+\w+/.test(x.cab.replace(QUITAR_ANOT, ' ')));
  if (!d) return null;
  const t = analizarTipo(d.cab.replace(/^[\s\S]*?(?=(@|public|final|abstract|class|interface|record|enum))/, ''), codigo.slice(d.ini + 1, d.fin), ctx, d.ini + 1);
  // javadoc de la clase: el último antes de la declaración
  t.doc = ctx.docEn(d.pos, d.cab.length);
  t.paquete = paquete;
  t.capa = CAPAS[paquete] || paquete;
  t.modulo = modulo(t.nombre);
  t.archivo = 'src/main/java/com/ferrecorp/' + (paquete ? paquete + '/' : '') + path.basename(archivo);
  t.lineas = fuente.split('\n').length;
  return t;
}

// Relaciones entre clases del proyecto.
function relacionar(clases) {
  const nombres = new Set(clases.map(c => c.nombre));
  // Solo cuentan los tipos de primer nivel (Venta, no Venta.Estado ni un enum anidado con el mismo nombre en otra clase).
  const refs = tipo => [...new Set((tipo.replace(/\b[A-Z]\w*\.[A-Z]\w*/g, ' ').match(/\b[A-Z]\w*/g) || []).filter(n => nombres.has(n)))];
  const base = tipo => tipo.replace(/<[\s\S]*$/, '').trim();
  const rel = [];
  const agregar = r => { if (r.de !== r.a && !rel.some(x => x.de === r.de && x.a === r.a && x.tipo === r.tipo && x.rol === r.rol)) rel.push(r); };
  for (const c of clases) {
    c.extiende.forEach(e => refs(base(e)).forEach(a => agregar({ de: c.nombre, a, tipo: 'herencia' })));
    c.implementa.forEach(e => refs(base(e)).forEach(a => agregar({ de: c.nombre, a, tipo: 'implementa' })));
    if (c.capa === 'Repositorio') {
      const m = c.extiende.concat(c.implementa).join(' ').match(/JpaRepository<\s*(\w+)/);
      if (m && nombres.has(m[1])) agregar({ de: c.nombre, a: m[1], tipo: 'gestiona' });
    }
    for (const at of c.atributos) {
      if (at.estatico) continue;
      // Entidades enlazadas solo por el id (columna xxx_id sin @ManyToOne): referencia
      const fk = c.capa === 'Entidad' && /^(Long|long)$/.test(at.tipo) && at.nombre.match(/^(\w+)Id$/);
      if (fk) {
        const destino = fk[1][0].toUpperCase() + fk[1].slice(1);
        if (nombres.has(destino)) agregar({ de: c.nombre, a: destino, tipo: 'referencia', rol: at.nombre,
          mult: /nullable\s*=\s*false/.test(at.anots || '') ? '1' : '0..1', multOrigen: '*' });
      }
      for (const a of refs(at.tipo)) {
        if (c.capa === 'Entidad') {
          const muchos = /^(List|Set|Collection)</.test(at.tipo);
          const anot = at.anots || '';
          const tipoRel = /OneToMany/.test(anot) ? 'composicion' : 'asociacion';
          const mult = /OneToMany|ManyToMany/.test(anot) || muchos ? '0..*' : /optional\s*=\s*false|nullable\s*=\s*false/.test(anot) ? '1' : '0..1';
          const multOrigen = tipoRel === 'composicion' ? '1' : /OneToOne/.test(anot) ? '0..1' : '*';
          agregar({ de: c.nombre, a, tipo: tipoRel, rol: at.nombre, mult, multOrigen });
        } else if (c.capa !== 'DTO') agregar({ de: c.nombre, a, tipo: 'usa', rol: at.nombre });
      }
    }
    // inyección por constructor de tipos que no quedaron como atributo
    (c.constructores || []).forEach(k => k.params.forEach(p => refs(p.tipo).forEach(a => {
      if (c.capa !== 'Entidad' && c.capa !== 'DTO' && !rel.some(x => x.de === c.nombre && x.a === a)) agregar({ de: c.nombre, a, tipo: 'usa', rol: p.nombre });
    })));
    // DTO y entidades que aparecen en las firmas públicas (dependencia débil)
    const firmas = new Set();
    c.metodos.filter(m => m.vis === '+').forEach(m => [m.retorno, ...m.params.map(p => p.tipo)].forEach(t => refs(t).forEach(a => firmas.add(a))));
    c.dependeDe = [...firmas].filter(a => a !== c.nombre);
  }
  return { clases, relaciones: rel };
}

module.exports = { leer };

if (require.main === module) {
  const r = leer(path.resolve(__dirname, '../../src/main/java/com/ferrecorp'));
  const porTipo = {}; r.relaciones.forEach(x => { porTipo[x.tipo] = (porTipo[x.tipo] || 0) + 1; });
  console.log('clases', r.clases.length, 'relaciones', r.relaciones.length, porTipo);
  for (const c of r.clases) console.log(c.capa.padEnd(12), c.modulo.padEnd(22), c.nombre.padEnd(30), 'at', c.atributos.length, 'met', c.metodos.length, 'anid', c.anidados.length, 'ep', c.endpoints.length, c.doc ? '' : '(sin doc)');
}
