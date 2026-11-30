// Capturas reales de V2-SAAS (web de ventas, alta del dueño, piloto Elegant/Kusi, «Su plan», plataforma).
// Uso: con el servidor de .local/navegar-v2-saas.ps1 en http://localhost:8081 y la clave de las cuentas ficticias en
// BT_NAVEGAR_CLAVE; escribe PNG en ../docs/v2/pruebas/v2-saas/capturas/ y un resumen JSON. Solo datos ficticios.
import { chromium } from '@playwright/test';
import { mkdirSync, writeFileSync } from 'node:fs';
import { join, resolve } from 'node:path';

process.env.PLAYWRIGHT_BROWSERS_PATH ??= resolve('tmp/navegadores');
const BASE = 'http://localhost:8081';
const CLAVE = process.env.BT_NAVEGAR_CLAVE;
if (!CLAVE) throw new Error('Falta BT_NAVEGAR_CLAVE.');
const DESTINO = resolve('../docs/v2/pruebas/v2-saas/capturas');
mkdirSync(DESTINO, { recursive: true });
const TAMANOS = { escritorio: { width: 1440, height: 900 }, celular: { width: 390, height: 844 } };
const resumen = [];

const navegador = await chromium.launch();
async function contexto(tamano) {
  return navegador.newContext({
    viewport: TAMANOS[tamano],
    locale: 'es-PE',
    timezoneId: 'America/Lima',
    reducedMotion: 'reduce',
  });
}
async function capturar(pagina, nombre, tamano, completa = true) {
  await pagina.waitForLoadState('networkidle').catch(() => {});
  await pagina.waitForTimeout(400);
  const desborde = await pagina.evaluate(
    () => document.documentElement.scrollWidth > window.innerWidth + 1,
  );
  const archivo = `${nombre}-${tamano}.png`;
  await pagina.screenshot({
    path: join(DESTINO, archivo),
    fullPage: completa,
    animations: 'disabled',
  });
  resumen.push({ archivo, url: pagina.url().replace(BASE, ''), desborde });
}
async function ingresar(pagina, correo) {
  await pagina.goto(`${BASE}/ingresar`);
  await pagina.getByLabel('Correo').fill(correo);
  await pagina.getByLabel('Contraseña', { exact: true }).fill(CLAVE);
  await pagina.locator('button[type=submit]').click();
  await pagina.waitForURL((url) => !url.pathname.startsWith('/ingresar'), { timeout: 15000 });
}

// 1. Web de ventas, términos y alta (visitante).
for (const tamano of ['escritorio', 'celular']) {
  const c = await contexto(tamano);
  const p = await c.newPage();
  await p.goto(`${BASE}/para-barberias`);
  await p.getByRole('heading', { level: 1 }).waitFor();
  await capturar(p, '01-para-barberias', tamano);
  await p.goto(`${BASE}/registro-negocio`);
  await capturar(p, '02-registro-negocio', tamano);
  await p.goto(`${BASE}/terminos`);
  await capturar(p, '03-terminos', tamano);
  await p.goto(`${BASE}/`);
  await capturar(p, '04-inicio-buscar-barberia', tamano);
  for (const slug of ['elegant', 'kusi']) {
    await p.goto(`${BASE}/n/${slug}/reservar`);
    await p.waitForTimeout(800);
    await capturar(p, `05-reserva-publica-${slug}`, tamano);
  }
  await c.close();
}

// 2. Alta de un dueño ficticio con prueba de 7 días → Primeros pasos.
{
  const c = await contexto('escritorio');
  const p = await c.newPage();
  const sufijo = Date.now().toString(36);
  await p.goto(`${BASE}/registro-negocio`);
  await p.getByLabel('Nombre de la barbería').fill(`Barbería Demostración ${sufijo} (ficticia)`);
  await p.getByLabel('Dirección web').fill(`demo-${sufijo}`);
  await p.getByLabel('Nombre', { exact: true }).fill('Dueño ficticio');
  await p.getByLabel('Correo').fill(`dueno-${sufijo}@ejemplo.test`);
  await p.getByLabel('Contraseña').fill(CLAVE);
  await p.getByRole('checkbox').check();
  await p.getByRole('button', { name: 'Empezar prueba gratis' }).click();
  await p.waitForURL(/\/primeros-pasos/, { timeout: 15000 });
  await capturar(p, '06-alta-primeros-pasos', 'escritorio');
  await p.goto(`${BASE}/n/demo-${sufijo}/plan`);
  await capturar(p, '07-su-plan-en-prueba', 'escritorio');
  await c.close();
}

// 3. Piloto: propietario de Elegant, persona compartida y plataforma.
for (const [correo, rutas, prefijo] of [
  [
    'propietario.elegant@ejemplo.test',
    [
      '/n/elegant/inicio',
      '/n/elegant/agenda',
      '/n/elegant/citas',
      '/n/elegant/clientes',
      '/n/elegant/plan',
      '/n/elegant/primeros-pasos',
    ],
    '10-elegant-propietario',
  ],
  [
    'propietario.kusi@ejemplo.test',
    ['/n/kusi/inicio', '/n/kusi/agenda', '/n/kusi/plan'],
    '20-kusi-propietario',
  ],
  [
    'valeria.compartida@ejemplo.test',
    ['/negocios', '/n/elegant/agenda', '/n/kusi/agenda', '/n/kusi/equipo'],
    '30-valeria-compartida',
  ],
  [
    'diego.compartido@ejemplo.test',
    ['/negocios', '/n/elegant/mis-citas', '/n/kusi/mis-citas'],
    '40-diego-compartido',
  ],
]) {
  const c = await contexto('escritorio');
  const p = await c.newPage();
  await ingresar(p, correo);
  for (const ruta of rutas) {
    await p.goto(`${BASE}${ruta}`);
    await p.waitForTimeout(800);
    await capturar(
      p,
      `${prefijo}-${ruta.split('/').filter(Boolean).slice(-1)[0]}-${ruta.split('/')[2] ?? 'cuenta'}`,
      'escritorio',
    );
  }
  await c.close();
}
{
  const c = await contexto('escritorio');
  const p = await c.newPage();
  await ingresar(p, 'plataforma-local@ejemplo.test');
  await p.goto(`${BASE}/plataforma/negocios`);
  await p.waitForTimeout(800);
  await capturar(p, '50-plataforma-negocios', 'escritorio');
  await p.getByRole('button', { name: 'Administrar suscripción de Barbería Elegant' }).click();
  await p.getByRole('dialog').waitFor();
  await p.waitForTimeout(600);
  await capturar(p, '51-plataforma-suscripcion-elegant', 'escritorio', false);
  await c.close();
}
await navegador.close();
writeFileSync(join(DESTINO, 'resumen.json'), JSON.stringify(resumen, null, 2));
console.log(
  `Capturas: ${resumen.length}; con desborde horizontal: ${
    resumen
      .filter((r) => r.desborde)
      .map((r) => r.archivo)
      .join(', ') || 'ninguna'
  }`,
);
