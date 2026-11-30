// Comprobador de marca centralizada (V2-SAAS S2, docs/v2/29-saas-comercial.md §9.2).
// Lee MARCA.nombre de src/app/core/marca/marca.ts con una expresión regular, verifica que
// src/index.html (<title>) y public/manifest.webmanifest (name, short_name) lo usan, y lista
// las apariciones de «BarberTurno» que queden en src/app/**/*.{html,ts} fuera de *.spec.ts y comprueba
// name/launcherName de ../android/twa-manifest.json (V2-DA-151: el packageId no se toca).
// Sale con 1 si index.html, el manifiesto o la TWA no coinciden, o si queda una aparición visible.
import { readdirSync, readFileSync, statSync } from 'node:fs';
import { join, relative, sep } from 'node:path';

const raizFrontend = join(import.meta.dirname, '..');
const rutaMarca = join(raizFrontend, 'src', 'app', 'core', 'marca', 'marca.ts');
const rutaIndex = join(raizFrontend, 'src', 'index.html');
const rutaManifiesto = join(raizFrontend, 'public', 'manifest.webmanifest');
const raizApp = join(raizFrontend, 'src', 'app');
const rutaTwa = join(raizFrontend, '..', 'android', 'twa-manifest.json');

const fuenteMarca = readFileSync(rutaMarca, 'utf8');
const coincidenciaNombre = /\bnombre\s*:\s*'([^']+)'/.exec(fuenteMarca);
const coincidenciaCorto = /\bnombreCorto\s*:\s*'([^']+)'/.exec(fuenteMarca);

if (!coincidenciaNombre) {
  console.error('No se pudo extraer MARCA.nombre de src/app/core/marca/marca.ts.');
  process.exit(1);
}

const nombreMarca = coincidenciaNombre[1];
const nombreCortoMarca = coincidenciaCorto ? coincidenciaCorto[1] : nombreMarca;

const errores = [];

// 1. Comprobar <title> en src/index.html.
const htmlIndex = readFileSync(rutaIndex, 'utf8');
const coincidenciaTitulo = /<title>\s*([^<]*?)\s*<\/title>/i.exec(htmlIndex);
const tituloIndex = coincidenciaTitulo ? coincidenciaTitulo[1].trim() : '';
if (!tituloIndex || !tituloIndex.includes(nombreMarca)) {
  errores.push(
    `src/index.html: <title> es "${tituloIndex}" y no usa MARCA.nombre ("${nombreMarca}").`,
  );
}

// 2. Comprobar name y short_name en public/manifest.webmanifest.
const manifiesto = JSON.parse(readFileSync(rutaManifiesto, 'utf8'));
if (manifiesto.name !== nombreMarca) {
  errores.push(
    `public/manifest.webmanifest: "name" es "${manifiesto.name ?? ''}" y debe ser "${nombreMarca}".`,
  );
}
if (manifiesto.short_name !== nombreMarca && manifiesto.short_name !== nombreCortoMarca) {
  errores.push(
    `public/manifest.webmanifest: "short_name" es "${manifiesto.short_name ?? ''}" y debe ser "${nombreCortoMarca}".`,
  );
}

// 2b. Comprobar el nombre visible de la TWA (si existe la configuración).
try {
  const twa = JSON.parse(readFileSync(rutaTwa, 'utf8'));
  for (const clave of ['name', 'launcherName']) {
    if (twa[clave] !== nombreMarca && twa[clave] !== nombreCortoMarca) {
      errores.push(
        `android/twa-manifest.json: "${clave}" es "${twa[clave] ?? ''}" y debe ser "${nombreMarca}".`,
      );
    }
  }
} catch (error) {
  if (error.code !== 'ENOENT') throw error;
}

// 2c. El servidor usa la misma marca (backend/src/main/java/pe/barberturno/common/config/Marca.java).
const rutaMarcaServidor = join(
  raizFrontend,
  '..',
  'backend',
  'src',
  'main',
  'java',
  'pe',
  'barberturno',
  'common',
  'config',
  'Marca.java',
);
try {
  const servidor = /NOMBRE\s*=\s*"([^"]+)"/.exec(readFileSync(rutaMarcaServidor, 'utf8'));
  if (!servidor || servidor[1] !== nombreMarca) {
    errores.push(
      `Marca.java: NOMBRE es "${servidor ? servidor[1] : ''}" y debe ser "${nombreMarca}".`,
    );
  }
} catch (error) {
  if (error.code !== 'ENOENT') throw error;
}

// 3. Listar las apariciones restantes de «BarberTurno» en src/app/**/*.{html,ts} fuera de *.spec.ts.
function listarArchivosApp(directorio) {
  return readdirSync(directorio).flatMap((nombre) => {
    const ruta = join(directorio, nombre);
    if (statSync(ruta).isDirectory()) return listarArchivosApp(ruta);
    return /\.(html|ts)$/.test(nombre) && !nombre.endsWith('.spec.ts') ? [ruta] : [];
  });
}

const apariciones = [];
for (const ruta of listarArchivosApp(raizApp)) {
  const rel = relative(raizApp, ruta).split(sep).join('/');
  const lineas = readFileSync(ruta, 'utf8').split(/\r?\n/);
  lineas.forEach((linea, indice) => {
    if (linea.includes('BarberTurno')) {
      apariciones.push({ rel, linea: indice + 1, texto: linea.trim() });
    }
  });
}

if (apariciones.length > 0) {
  errores.push(`Quedan ${apariciones.length} apariciones visibles de «BarberTurno»; use MARCA.`);
  console.log(
    `Apariciones de «BarberTurno» en src/app/**/*.{html,ts} (fuera de *.spec.ts): ${apariciones.length}`,
  );
  for (const item of apariciones) {
    console.log(`  src/app/${item.rel}:${item.linea}  ${item.texto}`);
  }
} else {
  console.log('Sin apariciones de «BarberTurno» en src/app/**/*.{html,ts} fuera de *.spec.ts.');
}

if (errores.length > 0) {
  for (const error of errores) console.error(error);
  process.exit(1);
}

console.log(`Marca verificada en index.html y manifest.webmanifest: "${nombreMarca}".`);
