// Propuestas de sistema de diseño A, B y C (V2-UI E5, 28/11/2026).
// Fuente única de los valores: genera el CSS que las capturas inyectan sobre la aplicación real
// (a.css, b.css, c.css), los datos del muestrario (sistemas.json) y la verificación de contraste
// (docs/v2/pruebas/v2-ui-sistemas/contraste.md). Uso: node e2e/sistemas/generar.mjs
// Paletas: Tailwind CSS 4.3.3, node_modules/tailwindcss/theme.css (son las bases Zinc, Neutral y
// Stone de shadcn/ui). Fuentes: @fontsource-variable/{figtree,inter,manrope} 5.3.0, OFL-1.1.
import { writeFileSync, mkdirSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const aqui = dirname(fileURLToPath(import.meta.url));
const raiz = join(aqui, '..', '..', '..');

// OKLCH (L 0–1, C, h en grados) de theme.css, sin redondear.
const PALETAS = {
  zinc: {
    50: [0.985, 0, 0],
    100: [0.967, 0.001, 286.375],
    200: [0.92, 0.004, 286.32],
    300: [0.871, 0.006, 286.286],
    400: [0.705, 0.015, 286.067],
    500: [0.552, 0.016, 285.938],
    600: [0.442, 0.017, 285.786],
    700: [0.37, 0.013, 285.805],
    800: [0.274, 0.006, 286.033],
    900: [0.21, 0.006, 285.885],
    950: [0.141, 0.005, 285.823],
  },
  neutral: {
    50: [0.985, 0, 0],
    100: [0.97, 0, 0],
    200: [0.922, 0, 0],
    300: [0.87, 0, 0],
    400: [0.708, 0, 0],
    500: [0.556, 0, 0],
    600: [0.439, 0, 0],
    700: [0.371, 0, 0],
    800: [0.269, 0, 0],
    900: [0.205, 0, 0],
    950: [0.145, 0, 0],
  },
  stone: {
    50: [0.985, 0.001, 106.423],
    100: [0.97, 0.001, 106.424],
    200: [0.923, 0.003, 48.717],
    300: [0.869, 0.005, 56.366],
    400: [0.709, 0.01, 56.259],
    500: [0.553, 0.013, 58.071],
    600: [0.444, 0.011, 73.639],
    700: [0.374, 0.01, 67.558],
    800: [0.268, 0.007, 34.298],
    900: [0.216, 0.006, 56.043],
    950: [0.147, 0.004, 49.25],
  },
};

function oklchAHex([L, C, h]) {
  const a = C * Math.cos((h * Math.PI) / 180),
    b = C * Math.sin((h * Math.PI) / 180);
  const l = (L + 0.3963377774 * a + 0.2158037573 * b) ** 3;
  const m = (L - 0.1055613458 * a - 0.0638541728 * b) ** 3;
  const s = (L - 0.0894841775 * a - 1.291485548 * b) ** 3;
  const lin = [
    4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
    -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
    -0.0041960863 * l - 0.7034186147 * m + 1.707614701 * s,
  ];
  return (
    '#' +
    lin
      .map((v) => {
        const c = v <= 0.0031308 ? 12.92 * v : 1.055 * v ** (1 / 2.4) - 0.055;
        return Math.round(Math.min(1, Math.max(0, c)) * 255)
          .toString(16)
          .padStart(2, '0');
      })
      .join('')
  );
}
function luminancia(hex) {
  const [r, g, b] = [1, 3, 5]
    .map((i) => parseInt(hex.slice(i, i + 2), 16) / 255)
    .map((c) => (c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4));
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}
const contraste = (x, y) => {
  const [a, b] = [luminancia(x), luminancia(y)].sort((p, q) => q - p);
  return (a + 0.05) / (b + 0.05);
};
function escala(nombre) {
  const p = PALETAS[nombre];
  const e = Object.fromEntries(Object.entries(p).map(([k, v]) => [k, oklchAHex(v)]));
  // Paso intermedio 450 (L media de 400 y 500): borde de controles con ≥ 3:1 (WCAG 1.4.11).
  e[450] = oklchAHex(p[400].map((v, i) => (i === 2 ? v : (v + p[500][i]) / 2)));
  e.blanco = '#ffffff';
  return e;
}

// Comunes a las tres: estados, avisos y gráficos (los gráficos, validados con el validador de
// paletas de dataviz: banda de luminosidad, croma, daltonismo y ≥ 3:1 sobre blanco).
const COMUNES = {
  estados: {
    pendiente: ['#92400e', '#fef3c7'],
    enAtencion: ['#1e40af', '#dbeafe'],
    completada: ['#166534', '#dcfce7'],
    noAsistio: ['#991b1b', '#fee2e2'],
  },
  avisos: {
    error: ['#991b1b', '#fef2f2', '#fecaca'],
    advertencia: ['#92400e', '#fffbeb', '#fde68a'],
    exito: ['#166534', '#f0fdf4', '#bbf7d0'],
    info: ['#1e40af', '#eff6ff', '#bfdbfe'],
  },
  errorCampo: '#b91c1c',
  graficos: ['#2370cd', '#d9601f', '#00897a', '#6a4ce2', '#c2417a'],
  tamanos: {
    display: [32, 38, 40, 46],
    titulo: [28, 34],
    subtitulo: [20, 28],
    seccion: [17, 24],
    cuerpo: [16, 24],
    pequeno: [14, 20],
    etiqueta: [13, 16],
    boton: [15, 20],
    cifraGrande: [36, 40],
    cifra: [14, 20],
  },
  espacios: [4, 8, 12, 16, 20, 24, 32, 40, 48, 64],
};

const SISTEMAS = {
  a: {
    nombre: 'A · Zinc + Figtree',
    base: 'zinc',
    fuente: 'Figtree',
    archivo: 'figtree',
    caracter: 'Cercana y redonda: botones en píldora, esquinas amplias y un gris apenas frío.',
    pesos: { titulo: 800, subtitulo: 700, cuerpo: 400, etiqueta: 600, boton: 650, cifra: 750 },
    tracking: { titulo: '-0.01em', cuerpo: '0em' },
    radios: { control: 12, tarjeta: 16, dia: 14, dialogo: 20, panel: 20, boton: 999 },
    sombras: {
      tarjeta: 'none',
      flotante: '0 1px 2px rgb(24 24 27 / 0.06), 0 8px 24px rgb(24 24 27 / 0.08)',
      dialogo: '0 24px 48px -12px rgb(24 24 27 / 0.28)',
    },
    trazoIconos: 1.75,
  },
  b: {
    nombre: 'B · Neutral + Inter',
    base: 'neutral',
    fuente: 'Inter',
    archivo: 'inter',
    caracter:
      'Precisa y sobria: gris puro, esquinas contenidas, botones rectangulares y sin sombras en tarjetas.',
    pesos: { titulo: 700, subtitulo: 600, cuerpo: 400, etiqueta: 500, boton: 600, cifra: 600 },
    tracking: { titulo: '-0.022em', cuerpo: '-0.006em' },
    radios: { control: 8, tarjeta: 12, dia: 10, dialogo: 14, panel: 14, boton: 8 },
    sombras: {
      tarjeta: 'none',
      flotante: '0 4px 12px rgb(0 0 0 / 0.08)',
      dialogo: '0 16px 40px rgb(0 0 0 / 0.16)',
    },
    trazoIconos: 1.5,
  },
  c: {
    nombre: 'C · Stone + Manrope',
    base: 'stone',
    fuente: 'Manrope',
    archivo: 'manrope',
    caracter:
      'Cálida y editorial: gris piedra, letra ancha, sombras suaves y trazo de iconos firme.',
    pesos: { titulo: 800, subtitulo: 700, cuerpo: 500, etiqueta: 600, boton: 700, cifra: 800 },
    tracking: { titulo: '-0.02em', cuerpo: '0em' },
    radios: { control: 10, tarjeta: 14, dia: 12, dialogo: 18, panel: 18, boton: 999 },
    sombras: {
      tarjeta: '0 1px 2px rgb(28 25 23 / 0.05)',
      flotante: '0 2px 6px rgb(28 25 23 / 0.06), 0 12px 28px rgb(28 25 23 / 0.08)',
      dialogo: '0 24px 56px -16px rgb(28 25 23 / 0.30)',
    },
    trazoIconos: 2,
  },
};

// Roles semánticos sobre la escala (iguales en las tres; cambia la escala).
function roles(e) {
  return {
    fondo: e[50],
    superficie: e.blanco,
    superficie2: e[100],
    barraLateral: e.blanco,
    linea: e[200],
    bordeControl: e[450],
    tinta: e[950],
    texto2: e[600],
    texto3: e[500],
    textoDesactivado: e[400],
    fondoDesactivado: e[100],
    primario: e[900],
    primarioHover: e[800],
    primarioActivo: e[700],
    sobrePrimario: e[50],
    secundario: e[100],
    secundarioHover: e[200],
    secundarioActivo: e[300],
    foco: e[950],
    seleccionBorde: e[950],
    seleccionFondo: e[100],
    confirmada: [e[950], e[100]],
    cancelada: [e[600], e.blanco],
    velo: e[950],
  };
}

const AA = 4.5,
  UI = 3;
function verificar(r) {
  const filas = [];
  const par = (uso, frente, fondo, minimo) =>
    filas.push({ uso, frente, fondo, ratio: contraste(frente, fondo), minimo });
  for (const [n, f] of [
    ['fondo', r.fondo],
    ['superficie', r.superficie],
    ['superficie 2 / barra activa suave', r.superficie2],
    ['secundario en hover', r.secundarioHover],
  ]) {
    par(`Texto principal sobre ${n}`, r.tinta, f, AA);
    par(`Texto secundario sobre ${n}`, r.texto2, f, AA);
  }
  par('Texto terciario / marcador de posición sobre superficie', r.texto3, r.superficie, AA);
  par('Texto terciario sobre fondo', r.texto3, r.fondo, AA);
  par('Botón principal: texto', r.sobrePrimario, r.primario, AA);
  par('Botón principal en hover', r.sobrePrimario, r.primarioHover, AA);
  par('Botón principal activo', r.sobrePrimario, r.primarioActivo, AA);
  par('Botón secundario: texto', r.tinta, r.secundario, AA);
  par('Botón secundario activo', r.tinta, r.secundarioActivo, AA);
  par('Botón deshabilitado (exento, WCAG 1.4.3)', r.texto3, r.fondoDesactivado, 0);
  par('Borde de campo sobre superficie', r.bordeControl, r.superficie, UI);
  par('Borde de campo sobre fondo', r.bordeControl, r.fondo, UI);
  par('Anillo de foco sobre superficie', r.foco, r.superficie, UI);
  par('Anillo de foco sobre fondo', r.foco, r.fondo, UI);
  par('Borde de selección sobre superficie', r.seleccionBorde, r.superficie, UI);
  par('Botón principal frente a superficie (forma)', r.primario, r.superficie, UI);
  par('Cita confirmada', ...r.confirmada, AA);
  par('Cita cancelada', ...r.cancelada, AA);
  for (const [n, [t, f]] of Object.entries(COMUNES.estados)) par(`Cita ${n}`, t, f, AA);
  for (const [n, [t, f]] of Object.entries(COMUNES.avisos)) par(`Aviso ${n}`, t, f, AA);
  par('Mensaje de error de campo', COMUNES.errorCampo, r.superficie, AA);
  COMUNES.graficos.forEach((g, i) => par(`Gráfico, serie ${i + 1}`, g, r.superficie, UI));
  return filas;
}

function css(id, s, e, r) {
  const ruta = `__FUENTE_${s.archivo.toUpperCase()}__`;
  const pildora = (v) => (v >= 999 ? '999px' : `${v}px`);
  return `/* Propuesta ${s.nombre} — generado por generar.mjs; solo para las capturas de comparación. */
/* La fuente de la propuesta se aplica a todo el documento con una familia propia: la aplicación
   usa una sola familia en todas partes (también Angular Material), así que el resultado equivale
   a cambiarla en los tokens. Reutilizar el nombre 'Figtree Variable' no funcionó: Chrome mantuvo
   la cara original. */
@font-face { font-family: 'BT Propuesta'; font-style: normal; font-display: block;
  font-weight: 100 900; src: url('${ruta}') format('woff2'); }
html:root, html:root body, html:root *:not(svg, svg *) {
  font-family: 'BT Propuesta', system-ui, sans-serif !important; }
html:root {
  --color-bt-negro: ${e[950]}; --color-bt-gris-800: ${e[800]}; --color-bt-gris-700: ${e[700]};
  --color-bt-gris-600: ${e[600]}; --color-bt-gris-500: ${e[500]}; --color-bt-gris-450: ${e[450]};
  --color-bt-gris-400: ${e[400]}; --color-bt-gris-300: ${e[300]}; --color-bt-gris-200: ${e[200]};
  --color-bt-gris-100: ${e[100]}; --color-bt-gris-50: ${e[50]};
  --color-fondo: ${r.fondo}; --color-superficie: ${r.superficie}; --color-tinta: ${r.tinta};
  --color-texto-2: ${r.texto2}; --color-linea: ${r.linea}; --color-borde-control: ${r.bordeControl};
  --color-verde: ${r.primario}; --color-verde-hover: ${r.primarioHover};
  --color-verde-claro: ${r.seleccionFondo}; --color-desactivado: ${r.fondoDesactivado};
  --color-confirmada: ${r.confirmada[0]}; --color-confirmada-fondo: ${r.confirmada[1]};
  --color-cancelada: ${r.cancelada[0]};
  --radius-tarjeta: ${s.radios.tarjeta}px; --radius-control: ${s.radios.control}px;
  --radius-dia: ${s.radios.dia}px; --radius-dialogo: ${s.radios.dialogo}px;
  --radius-panel: ${s.radios.panel}px;
  --mat-button-filled-container-shape: ${pildora(s.radios.boton)};
  --mat-button-outlined-container-shape: ${pildora(s.radios.boton)};
  --mat-button-toggle-shape: ${pildora(s.radios.boton)};
  --mat-menu-container-shape: ${s.radios.tarjeta}px;
  --mat-dialog-container-shape: ${s.radios.dialogo}px;
  --mat-dialog-container-elevation-shadow: ${s.sombras.dialogo};
  --mat-button-filled-label-text-weight: ${s.pesos.boton};
  --mat-button-outlined-label-text-weight: ${s.pesos.boton};
  --mat-button-text-label-text-weight: ${s.pesos.boton};
}
${
  s.radios.boton < 999
    ? `/* Botones y enlaces de navegación con radio propio: hoy varios componentes escriben 999px. */
html:root .mat-mdc-button-base, html:root .boton-accion, html:root app-shell .enlace,
html:root app-shell .activo { border-radius: ${s.radios.boton}px !important; }
`
    : ''
}html:root body { letter-spacing: ${s.tracking.cuerpo}; }
html:root h1, html:root h2, html:root .titulo-marca {
  letter-spacing: ${s.tracking.titulo}; font-weight: ${s.pesos.titulo} !important; }
html:root h3 { font-weight: ${s.pesos.subtitulo} !important; }
html:root svg [stroke-width] { stroke-width: ${s.trazoIconos}; }
html:root .franja, html:root time { font-variant-numeric: tabular-nums; }
`;
}

const salida = {};
let md = `# Contraste de las propuestas A, B y C (V2-UI E5)\n\nGenerado el 28/11/2026 por \`frontend/e2e/sistemas/generar.mjs\` (WCAG 2.2, luminancia relativa). Mínimos: 4,5:1 para texto (1.4.3) y 3:1 para bordes de controles, foco, selección y series de gráficos (1.4.11). El texto deshabilitado está exento y se muestra solo como referencia.\n`;
let fallos = 0;
for (const [id, s] of Object.entries(SISTEMAS)) {
  const e = escala(s.base),
    r = roles(e),
    filas = verificar(r);
  writeFileSync(join(aqui, `${id}.css`), css(id, s, e, r));
  salida[id] = { ...s, escala: e, roles: r, contraste: filas };
  md += `\n## ${s.nombre}\n\n| Uso | Frente | Fondo | Contraste | Mínimo | Resultado |\n|---|---|---|---|---|---|\n`;
  for (const f of filas) {
    const ok = f.ratio >= f.minimo;
    if (!ok) fallos++;
    md += `| ${f.uso} | \`${f.frente}\` | \`${f.fondo}\` | ${f.ratio.toFixed(2).replace('.', ',')}:1 | ${f.minimo ? String(f.minimo).replace('.', ',') + ':1' : 'exento'} | ${ok ? 'cumple' : '**NO CUMPLE**'} |\n`;
  }
}
salida.comunes = COMUNES;
writeFileSync(join(aqui, 'sistemas.json'), JSON.stringify(salida, null, 2));
const destino = join(raiz, 'docs', 'v2', 'pruebas', 'v2-ui-sistemas');
mkdirSync(destino, { recursive: true });
writeFileSync(join(destino, 'contraste.md'), md);
console.log(`Generado. Combinaciones por debajo del mínimo: ${fallos}`);
for (const [id, v] of Object.entries(salida))
  if (v.escala) console.log(id, JSON.stringify(v.escala));
