import { createRequire } from 'node:module';
const require = createRequire(resolve('package.json'));
const { chromium } = require('@playwright/test');
const { default: AxeBuilder } = require('@axe-core/playwright');
import { mkdirSync, writeFileSync } from 'node:fs';
import { resolve } from 'node:path';

process.env.PLAYWRIGHT_BROWSERS_PATH = resolve('tmp/navegadores');
const out = resolve('../docs/pruebas/v2-ux2-189');
mkdirSync(out, { recursive: true });
const browser = await chromium.launch({ executablePath: resolve('tmp/navegadores/chromium_headless_shell-1243/chrome-headless-shell-win64/chrome-headless-shell.exe') });
const results = [];
const unknown = new Set();
const servicio = { id: 1, nombre: 'Corte clásico', descripcion: 'Corte tradicional a tijera y máquina con acabado.', duracionMin: 30, precio: 25, activo: true };
const profesional = { id: 3, nombre: 'Carlos Flores (ficticio)', especialidad: 'Cortes clásicos', activo: true, correo: 'barbero@ejemplo.test' };
const configuracion = { nombre: 'Barbería Ficticia', horizonteDias: 30, anticipacionCambioClienteMin: 120, limiteReservasActivas: 3, limiteBarberosActivos: 10, confirmacionManual: false, toleranciaInicioMin: 15 };
const planes = { registroAbierto: false, diasPrueba: 7, planes: ['PLUS','PRO'].map((codigo, i) => ({ codigo, nombre: i ? 'Pro' : 'Plus', precioCentimos: i ? 7990 : 4000, moneda: 'PEN', limiteBarberos: i ? 15 : 5, funciones: ['RESERVAS_WEB','AGENDA','CLIENTES','REPORTES','EXPORTAR_EXCEL','EQUIPO'] })) };

async function preparar(width, rol) {
  const context = await browser.newContext({ viewport: { width, height: width === 390 ? 844 : 900 }, locale: 'es-PE', timezoneId: 'America/Lima', reducedMotion: 'reduce' });
  const usuario = { id: 9, nombre: 'Ricardo Mendoza (ficticio)', correo: 'propietario@ejemplo.test', rol, rolNegocio: rol === 'ADMIN' ? 'PROPIETARIO' : rol, barberoId: rol === 'BARBERO' ? 3 : null, debeCambiarPassword: false };
  await context.route('**/api/**', async route => {
    const path = new URL(route.request().url()).pathname;
    const json = data => route.fulfill({ json: data });
    if (path.endsWith('/sesion')) return rol ? json(usuario) : route.fulfill({ status: 401, json: {} });
    if (path.endsWith('/negocio')) return json({ slug: 'prueba', ...configuracion });
    if (path === '/api/planes') return json(planes);
    if (path.endsWith('/auth/proveedores')) return json({ google: false, recuperacionCorreo: false });
    if (path.endsWith('/servicios')) return json([servicio, { ...servicio, id: 2, nombre: 'Corte degradado', precio: 35 }]);
    if (path.endsWith('/barberos')) return json([profesional]);
    if (path.endsWith('/configuracion')) return json(configuracion);
    if (path.endsWith('/suscripcion')) return json({ plan: 'PRO', estado: 'ACTIVA', piloto: true, limiteBarberos: 15, funciones: planes.planes[1].funciones });
    if (path.endsWith('/notificaciones/conteo')) return json({ noLeidas: 0 });
    if (/\/barberos\/3\/(jornadas|bloqueos)$/.test(path)) return json([]);
    if (path.endsWith('/equipo')) return json([{ id: 1, usuarioId: 9, nombre: usuario.nombre, correo: usuario.correo, rol: 'PROPIETARIO', estado: 'ACTIVA', motivoRevocacion: null }]);
    if (path.endsWith('/reportes/resumen')) return json({ total: 0, porEstado: { PENDIENTE: 0, CONFIRMADA: 0, EN_ATENCION: 0, COMPLETADA: 0, CANCELADA: 0, NO_ASISTIO: 0 }, porServicio: [], porBarbero: [] });
    if (path.endsWith('/whatsapp/vinculo-profesional')) return json({ vinculado: false, vinculadoEn: null });
    if (path.endsWith('/mis-negocios')) return json([{ slug: 'prueba', nombre: configuracion.nombre, rol: rol === 'ADMIN' ? 'PROPIETARIO' : rol, papeles: [rol === 'ADMIN' ? 'PROPIETARIO' : rol] }]);
    if (/avisos|reservas|agenda|conversaciones/.test(path)) return json({ contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 });
    unknown.add(path);
    return json([]);
  });
  return context;
}

try {
  for (const width of [390, 1440]) {
    for (const [name, path, rol, selector] of [
      ['reserva', '/n/prueba/reservar', null, 'app-reserva-foto img'],
      ['comercial', '/para-barberias', null, '.tabla-planes'],
      ['servicio-dialogo', '/n/prueba/admin/servicios', 'ADMIN', 'app-servicios'],
      ['configuracion', '/n/prueba/configuracion', 'ADMIN', '.formulario app-seccion-formulario'],
      ['equipo', '/n/prueba/equipo', 'ADMIN', '.estado'],
      ['reportes', '/n/prueba/admin/reportes', 'ADMIN', 'app-reportes'],
      ['bandeja', '/n/prueba/whatsapp', 'ADMIN', 'app-bandeja-whatsapp'],
      ['barbero', '/n/prueba/agenda', 'BARBERO', 'app-whatsapp-profesional'],
    ]) {
      const context = await preparar(width, rol);
      const page = await context.newPage();
      const errors = [];
      page.on('pageerror', error => errors.push(error.message));
      await page.goto('http://127.0.0.1:4209' + path);
      await page.locator(selector).first().waitFor({ state: 'attached', timeout: 20000 });
      await page.evaluate(() => document.fonts.ready);
      await page.waitForTimeout(500);
      if (name === 'servicio-dialogo') {
        await page.getByRole('button', { name: 'Nuevo servicio', exact: true }).click();
        await page.locator('mat-dialog-container input').first().focus();
        await page.keyboard.press('Tab');
        await page.keyboard.press('Shift+Tab');
      }
      const measurements = await page.evaluate(() => {
        const rect = sel => { const el = document.querySelector(sel); if (!el) return null; const r = el.getBoundingClientRect(); return { x: r.x, y: r.y, w: r.width, h: r.height }; };
        const title = document.querySelector('.titulo-pagina');
        const input = document.querySelector('mat-dialog-container input');
        const field = input?.closest('mat-form-field');
        return {
          overflow: document.documentElement.scrollWidth > innerWidth,
          photo: rect('app-reserva-foto img'),
          firstService: rect('app-selector-servicio label'),
          title: title ? { text: title.textContent.trim(), fits: title.scrollWidth <= title.clientWidth } : null,
          sections: [...document.querySelectorAll('.formulario > app-seccion-formulario')].map(el => ({ top: el.getBoundingClientRect().top, bottom: el.getBoundingClientRect().bottom, margin: getComputedStyle(el).marginBlock })),
          chip: rect('app-equipo .estado'),
          toggle: rect('.herramientas mat-slide-toggle'),
          focus: input ? { innerOutline: getComputedStyle(input).outlineStyle, fieldBorder: getComputedStyle(field.querySelector('.mdc-notched-outline__leading')).borderTopWidth, active: document.activeElement === input } : null,
          touchAreas: [...document.querySelectorAll('.mat-mdc-slide-toggle-touch-target, .mat-mdc-button-touch-target, .mat-mdc-radio-touch-target')].map(el => ({ w: el.getBoundingClientRect().width, h: el.getBoundingClientRect().height })).filter(r => r.w > 0 && r.h > 0),
          targets: [...document.querySelectorAll('button, a, summary, input')].filter(el => { const r = el.getBoundingClientRect(); return r.width > 0 && r.height > 0; }).map(el => ({ text: (el.getAttribute('aria-label') || el.textContent || el.getAttribute('type') || '').trim().slice(0, 45), w: el.getBoundingClientRect().width, h: el.getBoundingClientRect().height })).filter(r => r.w < 44 || r.h < 44),
        };
      });
      await page.screenshot({ path: `${out}/${name}-${width}.png`, fullPage: true, animations: 'disabled' });
      if (name === 'comercial') await page.locator('#precios').screenshot({ path: `${out}/planes-${width}.png` });
      if (name === 'barbero') await page.locator('app-whatsapp-profesional').screenshot({ path: `${out}/whatsapp-textos-${width}.png` });
      if (name === 'servicio-dialogo') {
        await page.getByRole('button', { name: 'Guardar servicio', exact: true }).click();
        await page.locator('mat-error').first().waitFor({ state: 'visible' });
        measurements.formError = await page.locator('mat-error').allTextContents();
        await page.screenshot({ path: `${out}/servicio-error-${width}.png`, fullPage: true });
      }
      const axe = (await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze()).violations.map(v => ({ id: v.id, count: v.nodes.length }));
      results.push({ name, width, path, ...measurements, errors, axe });
      if (measurements.overflow || errors.length || axe.length) throw new Error(`Fallo visual en ${name}-${width}`);
      console.log(JSON.stringify(results.at(-1)));
      await context.close();
    }
  }
} finally {
  writeFileSync(`${out}/resumen.json`, JSON.stringify({ results, unknown: [...unknown] }, null, 2));
  await browser.close();
}
