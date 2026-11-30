// Capturas reales de PRODUCCIÓN (sin datos de prueba: producción no tiene barberías cargadas).
// Uso: BT_PRODUCCION_URL y BT_ADMIN_CLAVE en el entorno; escribe en ../docs/v2/pruebas/v2-barberia/capturas/.
import { chromium } from '@playwright/test';
import { mkdirSync, writeFileSync } from 'node:fs';
import { join, resolve } from 'node:path';

process.env.PLAYWRIGHT_BROWSERS_PATH ??= resolve('tmp/navegadores');
const BASE = process.env.BT_PRODUCCION_URL;
const CLAVE = process.env.BT_ADMIN_CLAVE;
if (!BASE || !CLAVE) throw new Error('Faltan BT_PRODUCCION_URL o BT_ADMIN_CLAVE.');
const DESTINO = resolve('../docs/v2/pruebas/v2-barberia/capturas');
mkdirSync(DESTINO, { recursive: true });
const resumen = [];
const navegador = await chromium.launch();

async function capturar(p, nombre, completa = true) {
  await p.waitForLoadState('networkidle').catch(() => {});
  await p.waitForTimeout(600);
  const desborde = await p.evaluate(
    () => document.documentElement.scrollWidth > window.innerWidth + 1,
  );
  await p.screenshot({
    path: join(DESTINO, `${nombre}.png`),
    fullPage: completa,
    animations: 'disabled',
  });
  resumen.push({ archivo: `${nombre}.png`, url: p.url().replace(BASE, ''), desborde });
}

for (const [tamano, viewport] of [
  ['escritorio', { width: 1440, height: 900 }],
  ['celular', { width: 390, height: 844 }],
]) {
  const c = await navegador.newContext({
    viewport,
    locale: 'es-PE',
    timezoneId: 'America/Lima',
    reducedMotion: 'reduce',
  });
  const p = await c.newPage();
  for (const [ruta, nombre] of [
    ['/para-barberias', '01-web-comercial'],
    ['/', '02-inicio-buscar-barberia'],
    ['/ingresar', '03-ingresar'],
    ['/registro-negocio', '04-alta-de-duenos'],
    ['/recuperar', '05-recuperar-sin-correo'],
    ['/terminos', '06-terminos'],
  ]) {
    await p.goto(`${BASE}${ruta}`);
    await capturar(p, `${nombre}-${tamano}`, tamano === 'escritorio' || ruta !== '/para-barberias');
  }
  await c.close();
}
{
  const c = await navegador.newContext({
    viewport: { width: 1440, height: 900 },
    locale: 'es-PE',
    timezoneId: 'America/Lima',
  });
  const p = await c.newPage();
  await p.goto(`${BASE}/ingresar`);
  await p.getByLabel('Correo').fill('plataforma-demo@ejemplo.test');
  await p.getByLabel('Contraseña', { exact: true }).fill(CLAVE);
  await p.locator('button[type=submit]').click();
  await p.waitForURL((u) => !u.pathname.startsWith('/ingresar'), { timeout: 20000 });
  await p.goto(`${BASE}/plataforma/negocios`);
  await capturar(p, '07-plataforma-escritorio', false);
  await c.close();
}
await navegador.close();
writeFileSync(join(DESTINO, 'resumen.json'), JSON.stringify(resumen, null, 2));
console.log(
  `Capturas: ${resumen.length}; con desborde: ${
    resumen
      .filter((r) => r.desborde)
      .map((r) => r.archivo)
      .join(', ') || 'ninguna'
  }`,
);
