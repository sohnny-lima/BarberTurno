// Inventario por pantalla del rediseño (V2-UI E6): une los JSONL que deja e2e/v2-ui-rediseno.spec.ts,
// copia las capturas a docs/v2/pruebas/v2-ui-rediseno/capturas/<proyecto>/ y escribe la tabla en
// docs/v2/pruebas/<carpeta>/inventario.md. Uso: node tools/inventario-rediseno.mjs [carpeta]
// (por defecto v2-ui-rediseno; V2-FN usa v2-fn).
import {
  copyFileSync,
  existsSync,
  mkdirSync,
  readdirSync,
  readFileSync,
  writeFileSync,
} from 'node:fs';
import { join, resolve } from 'node:path';

const origen = resolve(import.meta.dirname, '..', 'tmp', 'capturas-rediseno');
const carpetaDestino = process.argv[2] ?? 'v2-ui-rediseno';
if (!/^[a-z0-9-]+$/.test(carpetaDestino)) throw new Error('Carpeta de destino no válida.');
const destino = resolve(import.meta.dirname, '..', '..', 'docs', 'v2', 'pruebas', carpetaDestino);
const proyectos = ['celular', 'estrecho', 'escritorio'];
const filas = new Map();
for (const proyecto of proyectos) {
  const archivo = join(origen, `inventario-${proyecto}.jsonl`);
  if (!existsSync(archivo)) continue;
  const lineas = readFileSync(archivo, 'utf8').split(/\r?\n/).filter(Boolean);
  for (const fila of lineas.map((l) => JSON.parse(l))) {
    const clave = fila.pantalla;
    const actual = filas.get(clave) ?? {
      pantalla: clave,
      perfil: fila.perfil,
      ruta: fila.ruta,
      por: {},
    };
    actual.por[proyecto] = fila;
    filas.set(clave, actual);
  }
  const carpeta = join(origen, proyecto);
  if (!existsSync(carpeta)) continue;
  mkdirSync(join(destino, 'capturas', proyecto), { recursive: true });
  for (const png of readdirSync(carpeta).filter((n) => n.endsWith('.png')))
    copyFileSync(join(carpeta, png), join(destino, 'capturas', proyecto, png));
}

const celda = (fila, proyecto) => {
  const dato = fila.por[proyecto];
  if (!dato) return '—';
  const problemas = [
    dato.desborde ? 'desborde' : '',
    ...dato.axe.map((a) => 'axe ' + a.split(':')[0]),
  ]
    .filter(Boolean)
    .join(', ');
  return `[${problemas ? '⚠ ' + problemas : 'OK'}](capturas/${proyecto}/${fila.pantalla}.png)`;
};
const ordenadas = [...filas.values()].sort((a, b) => a.pantalla.localeCompare(b.pantalla));
const lineas = [
  '| Pantalla | Perfil | Ruta | Celular 390 | Estrecho 360 | Escritorio 1440 |',
  '|---|---|---|---|---|---|',
  ...ordenadas.map(
    (f) =>
      `| ${f.pantalla} | ${f.perfil} | \`${f.ruta}\` | ${celda(f, 'celular')} | ${celda(f, 'estrecho')} | ${celda(f, 'escritorio')} |`,
  ),
];
const total = ordenadas.length;
const conProblemas = ordenadas.filter((f) =>
  Object.values(f.por).some((d) => d.desborde || d.axe.length),
).length;
mkdirSync(destino, { recursive: true });
writeFileSync(
  join(destino, 'inventario.md'),
  `# Inventario de pantallas (generado)\n\nGenerado por \`frontend/tools/inventario-rediseno.mjs\` a partir de \`e2e/v2-ui-rediseno.spec.ts\`. ` +
    `Cada celda enlaza la captura; «OK» = sin desborde horizontal y sin infracciones graves o críticas de axe.\n\n` +
    `${total} pantallas o estados; ${conProblemas} con alguna advertencia.\n\n${lineas.join('\n')}\n`,
);
console.log(
  `${total} pantallas; ${conProblemas} con advertencias → ${join(destino, 'inventario.md')}`,
);
