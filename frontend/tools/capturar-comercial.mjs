// Regenera las capturas de la sección «Conozca el sistema por dentro» de la web de ventas (public/comercial/)
// con la marca vigente y los datos FICTICIOS del piloto (Barbería Elegant). Requiere el servidor de
// .local/navegar-v2-saas.ps1 en http://localhost:8081 y la clave de las cuentas ficticias en BT_NAVEGAR_CLAVE.
// Imprime las dimensiones de cada PNG para actualizar `para-barberias.ts`.
import { chromium } from '@playwright/test';
import { join, resolve } from 'node:path';

process.env.PLAYWRIGHT_BROWSERS_PATH ??= resolve('tmp/navegadores');
const BASE = 'http://localhost:8081';
const CLAVE = process.env.BT_NAVEGAR_CLAVE;
if (!CLAVE) throw new Error('Falta BT_NAVEGAR_CLAVE.');
const DESTINO = resolve('public/comercial');
const navegador = await chromium.launch();
const tamanos = [];

async function contexto(ancho, alto) {
  return navegador.newContext({
    viewport: { width: ancho, height: alto },
    locale: 'es-PE',
    timezoneId: 'America/Lima',
    reducedMotion: 'reduce',
  });
}
async function guardar(pagina, archivo, completa) {
  await pagina.waitForLoadState('networkidle').catch(() => {});
  await pagina.waitForTimeout(500);
  await pagina.screenshot({
    path: join(DESTINO, archivo),
    fullPage: completa,
    animations: 'disabled',
  });
  const dim = await pagina.evaluate(
    (c) =>
      c
        ? [document.documentElement.scrollWidth, document.documentElement.scrollHeight]
        : [window.innerWidth, window.innerHeight],
    completa,
  );
  tamanos.push(`${archivo} ${dim[0]}x${dim[1]}`);
}

// Personal: propietario de Barbería Elegant (ficticio).
{
  const c = await contexto(1440, 900);
  const p = await c.newPage();
  await p.goto(`${BASE}/ingresar`);
  await p.getByLabel('Correo').fill('propietario.elegant@ejemplo.test');
  await p.getByLabel('Contraseña', { exact: true }).fill(CLAVE);
  await p.locator('button[type=submit]').click();
  await p.waitForURL((u) => !u.pathname.startsWith('/ingresar'), { timeout: 15000 });

  await p.goto(`${BASE}/n/elegant/agenda`);
  await p.getByRole('radio', { name: 'Semana', exact: true }).click();
  await guardar(p, 'agenda-semana.png', true);

  // Detalle: se abre una cita de la propia semana (la vista de día de hoy puede no tener citas).
  await p
    .locator('app-agenda [data-codigo]')
    .filter({ visible: true })
    .first()
    .waitFor({ timeout: 10000 });
  await p.waitForTimeout(800);
  await p
    .locator('app-agenda [data-codigo]')
    .filter({ visible: true })
    .first()
    .click({ timeout: 10000 });
  await p.locator('[data-detalle-cita]').waitFor({ timeout: 8000 });
  await p.evaluate(() => window.scrollTo(0, 0));
  await guardar(p, 'agenda-detalle.png', false);

  await p.goto(`${BASE}/n/elegant/citas`);
  await guardar(p, 'citas.png', false);

  await p.goto(`${BASE}/n/elegant/clientes`);
  await p.locator('main a[href*="/clientes/"]').first().click();
  await p.waitForURL(/\/clientes\/\d+/);
  await guardar(p, 'cliente-ficha.png', false);

  await p.goto(`${BASE}/n/elegant/admin/reportes`);
  await guardar(p, 'reportes.png', true);

  await p.goto(`${BASE}/n/elegant/admin/servicios`);
  await guardar(p, 'servicios.png', false);
  await c.close();
}

// Cliente sin sesión en el celular: reserva pública de Barbería Elegant.
{
  const c = await contexto(390, 844);
  const p = await c.newPage();
  await p.goto(`${BASE}/n/elegant/reservar`);
  await p.getByRole('radio', { name: 'Corte clásico Elegant', exact: true }).check();
  await guardar(p, 'reserva-celular-servicio.png', false);
  await p.getByRole('button', { name: 'Elegir fecha y hora', exact: true }).click();
  await p
    .locator('[data-franja]')
    .first()
    .waitFor({ timeout: 10000 })
    .catch(() => {});
  await guardar(p, 'reserva-celular-dia-hora.png', false);
  await c.close();
}
await navegador.close();
console.log(tamanos.join('\n'));
