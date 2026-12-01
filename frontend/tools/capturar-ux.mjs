// Capturas comparables de la revisión UX (antes/después), con datos FICTICIOS del piloto Elegant/Kusi.
// Uso: con el servidor de .local/navegar-v2-saas.ps1 (-Capturar -Capturador tools/capturar-ux.mjs) en
// http://localhost:8081 y la clave en BT_NAVEGAR_CLAVE. Destino: BT_CAPTURAS_DESTINO (por defecto
// ../docs/v2/pruebas/v2-ux/capturas). Registra desborde horizontal y las infracciones de axe (WCAG 2.1 A/AA).
import AxeBuilder from '@axe-core/playwright';
import { chromium } from '@playwright/test';
import { mkdirSync, writeFileSync } from 'node:fs';
import { join, resolve } from 'node:path';

process.env.PLAYWRIGHT_BROWSERS_PATH ??= resolve('tmp/navegadores');
const BASE = 'http://localhost:8081';
const CLAVE = process.env.BT_NAVEGAR_CLAVE;
if (!CLAVE) throw new Error('Falta BT_NAVEGAR_CLAVE.');
const DESTINO = resolve(process.env.BT_CAPTURAS_DESTINO ?? '../docs/v2/pruebas/v2-ux/capturas');
mkdirSync(DESTINO, { recursive: true });
const TAMANOS = { escritorio: { width: 1440, height: 900 }, celular: { width: 390, height: 844 } };
const resumen = [];
const navegador = await chromium.launch();

// V2-UX3: siembra únicamente preferencias ficticias y contacto público en el piloto local.
// Se ejecutará por el coordinador junto al resto del recorrido; no cambia identidad ni tokens.
async function prepararContactoNotas() {
  const c = await contexto('escritorio');
  const p = await c.newPage();
  try {
    await ingresar(p, 'propietario.elegant@ejemplo.test');
    await p.goto(`${BASE}/n/elegant/configuracion`);
    // Primera carga tras arrancar el servidor en frío: margen mayor que el predeterminado.
    const campo = p.getByLabel('WhatsApp público (opcional)', { exact: true });
    await campo.waitFor({ timeout: 30000 });
    await campo.fill('999111222');
    await p.getByRole('button', { name: 'Guardar configuración', exact: true }).click();
    await p.getByText('Configuración guardada.', { exact: false }).waitFor();
    await p.goto(`${BASE}/n/elegant/clientes`);
    await p
      .getByRole('link', { name: /Ver ficha/ })
      .first()
      .click();
    await p
      .getByRole('textbox', { name: 'Nota para el equipo', exact: true })
      .fill('Prefiere corte con tijera (dato ficticio).');
    await p.getByRole('button', { name: 'Guardar nota', exact: true }).click();
    await p.getByText('Nota guardada.', { exact: true }).waitFor();
  } finally {
    await c.close();
  }
}

async function contexto(tamano) {
  const c = await navegador.newContext({
    viewport: TAMANOS[tamano],
    locale: 'es-PE',
    timezoneId: 'America/Lima',
    reducedMotion: 'reduce',
  });
  c.setDefaultTimeout(6000);
  return c;
}
async function capturar(p, nombre, tamano, completa = true) {
  await p.waitForLoadState('networkidle').catch(() => {});
  await p.waitForTimeout(500);
  const desborde = await p.evaluate(
    () => document.documentElement.scrollWidth > window.innerWidth + 1,
  );
  let axe = [];
  try {
    const r = await new AxeBuilder({ page: p })
      .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
      .analyze();
    axe = r.violations.map((v) => `${v.id}(${v.nodes.length})`);
  } catch (e) {
    axe = [`error-axe: ${e.message.slice(0, 80)}`];
  }
  const archivo = `${nombre}-${tamano}.png`;
  await p.screenshot({ path: join(DESTINO, archivo), fullPage: completa, animations: 'disabled' });
  resumen.push({ archivo, url: p.url().replace(BASE, ''), desborde, axe });
}
async function ingresar(p, correo) {
  await p.goto(`${BASE}/ingresar`);
  await p.getByLabel('Correo').fill(correo);
  await p.getByLabel('Contraseña', { exact: true }).fill(CLAVE);
  await p.locator('button[type=submit]').click();
  await p.waitForURL((url) => !url.pathname.startsWith('/ingresar'), { timeout: 20000 });
}

async function capturarAyuda(p, nombre, tamano) {
  const boton = p.getByRole('button', { name: 'Ayuda', exact: true });
  await boton.click();
  await p.getByRole('region', { name: 'Cómo usar esta pantalla', exact: true }).waitFor();
  await capturar(p, nombre, tamano);
  await boton.press('Escape');
}

await prepararContactoNotas();
for (const tamano of ['escritorio', 'celular']) {
  // 1. Visitante.
  {
    const c = await contexto(tamano);
    const p = await c.newPage();
    for (const [ruta, nombre] of [
      ['/', '01-visitante-inicio'],
      ['/ingresar', '02-visitante-ingresar'],
      ['/registro', '03-visitante-registro'],
      ['/para-barberias', '80-ux3-para-barberias'],
      ['/n/elegant/reservar', '04-visitante-reservar-elegant'],
      ['/n/kusi/reservar', '05-visitante-reservar-kusi'],
      ['/n/no-existe/reservar', '06-visitante-barberia-inexistente'],
    ]) {
      await p.goto(`${BASE}${ruta}`);
      await p.waitForTimeout(800);
      await capturar(p, nombre, tamano);
      if (ruta === '/n/elegant/reservar') await capturar(p, '70-ux3-publica-whatsapp', tamano);
    }
    await c.close();
  }
  // 2. Cliente: recorrido de reserva hasta Mis citas.
  {
    const c = await contexto(tamano);
    const p = await c.newPage();
    await ingresar(p, 'cliente1.elegant@ejemplo.test');
    await p.goto(`${BASE}/n/elegant/reservar`);
    await p.waitForTimeout(800);
    await p
      .locator('label.servicio input')
      .first()
      .check({ force: true })
      .catch(() => {});
    await capturar(p, '10-cliente-reserva-servicio', tamano);
    await capturarAyuda(p, '78-ux3-ayuda-reservar', tamano);
    await p
      .getByRole('button', { name: 'Elegir fecha y hora' })
      .filter({ visible: true })
      .first()
      .click()
      .catch(() => {});
    await p.waitForTimeout(1200);
    // Si hoy no quedan horas suficientes (capturas de tarde o de noche), avanza al siguiente día.
    for (let i = 1; i < 7; i++) {
      const minimo = tamano === 'celular' ? 9 : 3; // la hora elegida abajo es nth(8) o nth(2)
      if ((await p.locator('.rejilla-horas button:not([disabled])').count()) >= minimo) break;
      await p
        .locator('.dias button.dia')
        .nth(i)
        .click()
        .catch(() => {});
      await p.waitForTimeout(800);
    }
    await capturar(p, '11-cliente-reserva-horas', tamano);
    await p
      .locator('.rejilla-horas button:not([disabled])')
      .nth(tamano === 'celular' ? 8 : 2) // horas distintas: el cliente no puede solapar sus citas
      .click()
      .catch(() => {});
    await p.waitForTimeout(400);
    await p
      .getByRole('button', { name: 'Siguiente' })
      .filter({ visible: true })
      .first()
      .click()
      .catch(() => {});
    await p.waitForTimeout(800);
    await capturar(p, '12-cliente-reserva-confirmar', tamano);
    const confirmar = p.locator('[data-confirmar]');
    if (await confirmar.isEnabled().catch(() => false)) {
      await confirmar.click();
      await p.waitForURL(/mis-citas/, { timeout: 15000 }).catch(() => {});
      await p.waitForTimeout(800);
    } else {
      await p.goto(`${BASE}/n/elegant/mis-citas`);
    }
    // Espera la tarjeta de la cita (con su botón de contacto), no el esqueleto de carga.
    await p
      .getByRole('link', { name: /Escribir por WhatsApp/ })
      .filter({ visible: true })
      .first()
      .waitFor({ timeout: 20000 });
    await capturar(p, '13-cliente-mis-citas', tamano);
    await capturar(p, '71-ux3-mis-citas-whatsapp', tamano);
    await capturarAyuda(p, '79-ux3-ayuda-mis-citas', tamano);
    for (const [ruta, nombre] of [
      ['/negocios', '14-cliente-sus-barberias'],
      ['/perfil', '15-cliente-perfil'],
    ]) {
      await p.goto(`${BASE}${ruta}`);
      await p.waitForTimeout(800);
      await capturar(p, nombre, tamano);
    }
    await c.close();
  }
  // 3. Propietario de Elegant: todas las secciones.
  {
    const c = await contexto(tamano);
    const p = await c.newPage();
    await ingresar(p, 'propietario.elegant@ejemplo.test');
    const rutas = [
      'inicio',
      'agenda',
      'citas',
      'clientes',
      'admin/servicios',
      'admin/barberos',
      'admin/horarios',
      'admin/reportes',
      'admin/usuarios',
      'equipo',
      'invitaciones',
      'whatsapp',
      'configuracion',
      'plan',
      'primeros-pasos',
    ];
    for (const [i, ruta] of rutas.entries()) {
      await p.goto(`${BASE}/n/elegant/${ruta}`);
      await p.waitForTimeout(900);
      await capturar(p, `${20 + i}-dueno-${ruta.replace('/', '-')}`, tamano);
      if (ruta === 'configuracion') await capturar(p, '72-ux3-configuracion-whatsapp', tamano);
      if (['inicio', 'agenda', 'clientes', 'configuracion'].includes(ruta)) {
        await capturarAyuda(p, '76-ux3-ayuda-' + ruta, tamano);
      }
    }
    await p.goto(`${BASE}/n/elegant/clientes`);
    const verFicha = p
      .getByRole('link', { name: /Ver ficha/ })
      .filter({ visible: true })
      .first();
    await verFicha.waitFor({ timeout: 15000 });
    await verFicha.click();
    await p.waitForURL(/\/clientes\/\d+$/, { timeout: 15000 });
    await p.waitForTimeout(900);
    await capturar(p, '40-dueno-cliente-ficha', tamano);
    await capturar(p, '73-ux3-ficha-nota', tamano);
    const fichaId = new URL(p.url()).pathname.split('/').at(-1);
    await p.goto(`${BASE}/n/elegant/agenda`);
    const hoy = new Intl.DateTimeFormat('sv-SE', { timeZone: 'America/Lima' }).format(new Date());
    const desde = hoy.slice(0, 4) + '-01-01';
    const hasta = hoy.slice(0, 4) + '-12-31';
    const consulta = await c.request.get(
      `${BASE}/api/n/elegant/reservas?desde=${desde}&hasta=${hasta}&fichaId=${fichaId}&tamano=100`,
    );
    if (!consulta.ok()) throw new Error(`Agenda para capturas UX3: ${consulta.status()}`);
    const cita = (await consulta.json()).contenido[0];
    if (!cita) throw new Error('La ficha del piloto necesita una cita para la captura UX3.');
    const fecha = new Intl.DateTimeFormat('sv-SE', { timeZone: 'America/Lima' }).format(
      new Date(cita.inicio),
    );
    await p.getByLabel('Fecha de Lima', { exact: true }).fill(fecha);
    await p.getByLabel('Fecha de Lima', { exact: true }).press('Tab');
    await p.locator(`[data-codigo="${cita.codigo}"]`).filter({ visible: true }).first().click();
    await capturar(p, '74-ux3-agenda-nota', tamano, false);
    if (tamano === 'celular') {
      await p.goto(`${BASE}/n/elegant/inicio`);
      await p.waitForTimeout(900);
      const abrir = p.getByRole('button', { name: /Abrir menú|Más secciones/ }).first();
      if (await abrir.isVisible().catch(() => false)) {
        await abrir.click();
        await p.waitForTimeout(600);
        await capturar(p, '41-dueno-menu-abierto', tamano, false);
      }
    }
    // Diálogo de alta: las acciones finales deben quedar al alcance (dentro de la ventana o desplazables).
    await p.goto(`${BASE}/n/elegant/admin/servicios`);
    await p.waitForTimeout(900);
    await p
      .getByRole('button', { name: 'Nuevo servicio' })
      .filter({ visible: true })
      .first()
      .click()
      .catch(() => {});
    await p
      .getByRole('dialog')
      .waitFor()
      .catch(() => {});
    await p.waitForTimeout(600);
    const acciones = await p
      .locator('mat-dialog-actions button, [mat-dialog-actions] button')
      .last()
      .evaluate((b) => {
        b.scrollIntoView({ block: 'nearest' });
        const r = b.getBoundingClientRect();
        return r.bottom <= window.innerHeight && r.top >= 0;
      })
      .catch(() => null);
    console.log(
      `Diálogo Nuevo servicio (${tamano}): acción final visible tras desplazar = ${acciones}`,
    );
    await capturar(p, '42-dueno-dialogo-nuevo-servicio', tamano, false);
    await c.close();
  }
  // 4. Barbero y persona compartida.
  {
    const c = await contexto(tamano);
    const p = await c.newPage();
    await ingresar(p, 'barbero1.elegant@ejemplo.test');
    await p.goto(`${BASE}/n/elegant/agenda`);
    await p.waitForTimeout(900);
    await capturar(p, '50-barbero-agenda', tamano);
    await c.close();
  }
}
// 5. Barbería recién creada (sin servicios ni barberos): página pública e Inicio del dueño.
{
  const c = await contexto('escritorio');
  const p = await c.newPage();
  const sufijo = Date.now().toString(36);
  await p.goto(`${BASE}/registro-negocio`);
  await p.getByLabel('Nombre de la barbería').fill(`Barbería Nueva ${sufijo} (ficticia)`);
  await p.getByLabel('Dirección web').fill(`nueva-${sufijo}`);
  await p.getByLabel('Nombre', { exact: true }).fill('Dueño ficticio');
  await p.getByLabel('Correo').fill(`nueva-${sufijo}@ejemplo.test`);
  await p.getByLabel('Contraseña').fill(CLAVE);
  await p.getByRole('checkbox').check();
  await p.getByRole('button', { name: 'Empezar prueba gratis' }).click();
  await p.waitForURL(/\/primeros-pasos/, { timeout: 15000 });
  await capturar(p, '60-nueva-primeros-pasos', 'escritorio');
  for (const [ruta, nombre] of [
    ['inicio', '61-nueva-inicio'],
    ['admin/servicios', '62-nueva-servicios'],
    ['admin/barberos', '63-nueva-barberos'],
    ['agenda', '64-nueva-agenda'],
  ]) {
    await p.goto(`${BASE}/n/nueva-${sufijo}/${ruta}`);
    await p.waitForTimeout(900);
    await capturar(p, nombre, 'escritorio');
  }
  const c2 = await contexto('celular');
  const p2 = await c2.newPage();
  await p2.goto(`${BASE}/n/nueva-${sufijo}/reservar`);
  await p2.waitForTimeout(900);
  await capturar(p2, '65-nueva-reserva-publica', 'celular');
  await c2.close();
  await c.close();
}
await navegador.close();
writeFileSync(join(DESTINO, 'resumen.json'), JSON.stringify(resumen, null, 2));
const conAxe = resumen.filter((r) => r.axe.length);
console.log(
  `Capturas: ${resumen.length}; con desborde: ${
    resumen
      .filter((r) => r.desborde)
      .map((r) => r.archivo)
      .join(', ') || 'ninguna'
  }; con infracciones axe: ${conAxe.length}`,
);
for (const r of conAxe) console.log(`  ${r.archivo}: ${r.axe.join(' ')}`);
