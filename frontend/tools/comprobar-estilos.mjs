// Comprobación del sistema de diseño (V2-UI E6, docs/v2/27-sistema-diseno.md §8).
// Recorre src/app y rechaza valores visuales escritos a mano: los componentes deben usar los roles de
// src/tailwind.css (colores, tamaños y pesos de letra, radios y sombras). Uso: node tools/comprobar-estilos.mjs
// [--inventario]. Sale con 1 si hay infracciones; con --inventario lista el recuento por archivo y sale con 0.
import { readdirSync, readFileSync, statSync } from 'node:fs';
import { join, relative, sep } from 'node:path';

const raiz = join(import.meta.dirname, '..', 'src', 'app');
// Excepciones justificadas: el logotipo oficial de Google no se altera (directrices de marca de Google).
const EXCEPCIONES = new Map([['features/auth/boton-google.ts', ['color']]]);

const REGLAS = [
  {
    id: 'color',
    texto: 'color literal (use un rol --color-*)',
    patron:
      /(?<=[\s:=(,]['"]?)#[0-9a-f]{3}(?:[0-9a-f]{3})?(?:[0-9a-f]{2})?\b(?![\w-])|\b(?:rgba?|hsla?|oklch)\(\s*\d/gi,
  },
  {
    id: 'tamano',
    texto: 'font-size literal (use var(--texto-*) o font: var(--fuente-*))',
    patron: /font-size\s*:\s*[\d.]+(?:px|rem|em)\b/gi,
  },
  {
    id: 'font',
    texto: 'atajo font con tamaño literal (use font: var(--fuente-*))',
    patron: /\bfont\s*:\s*(?:\d{3}\s+)?[\d.]+px\b/gi,
  },
  {
    id: 'peso',
    texto: 'font-weight numérico (use var(--peso-*))',
    patron: /font-weight\s*:\s*\d{3}\b/gi,
  },
  {
    id: 'radio',
    texto: 'border-radius literal (use var(--radius-*))',
    patron: /border-radius\s*:(?!\s*(?:0|50%|inherit)\s*(?:;|}|$))(?![^;]*var\()\s*[^;}]+/gi,
  },
  {
    id: 'grosor',
    texto: 'grosor de borde o contorno con un token de espacio (use 1, 2 o 3 px; foco: 3 px)',
    patron: /\b(?:border|outline)(?:-[a-z]+)*\s*:\s*(?:calc\()?var\(--espacio-/gi,
  },
  {
    id: 'sombra',
    texto: 'box-shadow literal (use var(--sombra-*) o un anillo con var(--color-*))',
    patron: /box-shadow\s*:(?!\s*none\b)(?![^;]*var\()\s*[^;}]+/gi,
  },
];

function archivos(dir) {
  return readdirSync(dir).flatMap((nombre) => {
    const ruta = join(dir, nombre);
    if (statSync(ruta).isDirectory()) return archivos(ruta);
    return /\.(scss|css|html|ts)$/.test(nombre) && !nombre.endsWith('.spec.ts') ? [ruta] : [];
  });
}

const inventario = process.argv.includes('--inventario');
const hallazgos = [];
for (const ruta of archivos(raiz)) {
  const rel = relative(raiz, ruta).split(sep).join('/');
  const permitidas = EXCEPCIONES.get(rel) ?? [];
  const lineas = readFileSync(ruta, 'utf8').split(/\r?\n/);
  lineas.forEach((linea, i) => {
    if (/^\s*(\/\/|\*|\/\*)/.test(linea)) return;
    for (const regla of REGLAS) {
      if (permitidas.includes(regla.id)) continue;
      for (const coincidencia of linea.matchAll(regla.patron))
        hallazgos.push({ rel, linea: i + 1, regla, valor: coincidencia[0].trim() });
    }
  });
}

if (inventario) {
  const porArchivo = new Map();
  for (const h of hallazgos) porArchivo.set(h.rel, [...(porArchivo.get(h.rel) ?? []), h]);
  for (const [rel, lista] of [...porArchivo].sort((a, b) => b[1].length - a[1].length))
    console.log(String(lista.length).padStart(4), rel);
  console.log(`${hallazgos.length} valores escritos a mano en ${porArchivo.size} archivos.`);
  process.exit(0);
}
for (const h of hallazgos) console.error(`${h.rel}:${h.linea}  ${h.regla.texto}: ${h.valor}`);
if (hallazgos.length) {
  console.error(
    `\n${hallazgos.length} infracciones del sistema de diseño (docs/v2/27-sistema-diseno.md).`,
  );
  process.exit(1);
}
console.log('Sistema de diseño: sin valores escritos a mano en src/app.');
