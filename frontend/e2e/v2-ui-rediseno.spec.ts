import AxeBuilder from '@axe-core/playwright';
import { appendFileSync, mkdirSync, readdirSync, readFileSync } from 'node:fs';
import type { Locator, Page } from '@playwright/test';
import { test, expect, sesionApi } from './fixture';

/**
 * Recorrido de TODAS las pantallas existentes con el sistema de diseño A (V2-UI E6, docs/v2/27).
 * Por pantalla: captura de página completa, sin desborde horizontal y sin infracciones graves de axe
 * (comprobaciones blandas: el recorrido sigue y el informe las lista todas). Deja PNG en
 * tmp/capturas-rediseno/<proyecto>/ y el inventario en tmp/capturas-rediseno/inventario-<proyecto>.jsonl.
 * Datos de la semilla demo, ficticios; reloj fijo del fixture (28/09/2026 09:00 Lima).
 */
interface Fila {
  pantalla: string;
  perfil: string;
  ruta: string;
  ancho: number;
  desborde: boolean;
  axe: string[];
}
const carpeta = () => `tmp/capturas-rediseno/${test.info().project.name}`;

async function entrar(page: Page, correo: string) {
  const api = await sesionApi(correo);
  try {
    await page.context().clearCookies();
    await page.context().addCookies((await api.storageState()).cookies);
  } finally {
    await api.dispose();
  }
}

async function estable(page: Page) {
  await page.mouse.move(0, 0);
  await expect(page.locator('main [aria-busy="true"]')).toHaveCount(0);
  await expect(page.locator('main app-estado-contenido .esqueletos')).toHaveCount(0);
  await page.evaluate(async () => {
    await new Promise((listo) => requestAnimationFrame(() => requestAnimationFrame(listo)));
    await document.fonts.ready;
    await Promise.all(Array.from(document.images).map((i) => i.decode().catch(() => undefined)));
    await Promise.all(
      document
        .getAnimations()
        .filter((a) => Number.isFinite(a.effect?.getComputedTiming().endTime))
        .map((a) => a.finished.catch(() => undefined)),
    );
  });
  await page.waitForTimeout(250);
}

/** Captura la pantalla tal cual (diálogos y cajones) o ampliada al alto del contenido. */
async function capturar(page: Page, pantalla: string, perfil: string) {
  await estable(page);
  const ancho = page.viewportSize()!.width;
  const desborde = await page.evaluate(
    () => document.documentElement.scrollWidth > document.documentElement.clientWidth,
  );
  const axe = (await new AxeBuilder({ page }).analyze()).violations
    .filter((v) => v.impact === 'serious' || v.impact === 'critical')
    .map((v) => `${v.id}: ${v.nodes.map((n) => n.target.join(' ')).join(' | ')}`);
  const fila: Fila = { pantalla, perfil, ruta: new URL(page.url()).pathname, ancho, desborde, axe };
  // Una línea por pantalla: sobrevive a los reinicios del proceso de pruebas tras un fallo.
  mkdirSync('tmp/capturas-rediseno', { recursive: true });
  appendFileSync(
    `tmp/capturas-rediseno/inventario-${test.info().project.name}.jsonl`,
    JSON.stringify(fila) + '\n',
  );
  expect.soft(desborde, `${pantalla}: desborde horizontal`).toBe(false);
  expect.soft(axe, `${pantalla}: axe`).toEqual([]);
  // Diálogos, menús y el panel u hoja de detalle (fijos): se captura la ventana tal cual; ampliarla
  // al alto del contenido dejaba la hoja inferior al final de la imagen (revisión visual g164).
  const superpuesta =
    (await page
      .locator('.cdk-overlay-pane, [data-detalle-cita]')
      .filter({ visible: true })
      .count()) > 0;
  const original = page.viewportSize()!;
  if (!superpuesta) {
    const alto = await page.evaluate(() => {
      const contenido = document.querySelector('mat-sidenav-content');
      return Math.ceil(
        Math.max(
          document.documentElement.scrollHeight,
          contenido ? contenido.scrollHeight + innerHeight - contenido.clientHeight : 0,
        ),
      );
    });
    if (alto > original.height) await page.setViewportSize({ width: original.width, height: alto });
    await page.evaluate(() => new Promise((listo) => requestAnimationFrame(listo)));
  }
  await page.screenshot({ path: `${carpeta()}/${pantalla}.png` });
  await page.setViewportSize(original);
}

async function cerrarDialogo(page: Page) {
  await page.keyboard.press('Escape');
  await expect(page.locator('mat-dialog-container')).toHaveCount(0);
}

async function abrirSiExiste(boton: Locator) {
  if (await boton.count()) {
    await boton.first().click();
    return true;
  }
  return false;
}

async function recorrerReserva(page: Page, prefijo: string, perfil: string) {
  await page.goto('/n/barberturno/reservar');
  await expect(page.locator('mat-step-header')).toHaveCount(3);
  await capturar(page, `${prefijo}-1-servicio`, perfil);
  await page.getByRole('radio').first().check();
  await capturar(page, `${prefijo}-1-servicio-elegido`, perfil);
  await page.getByRole('button', { name: 'Elegir fecha y hora', exact: true }).click();
  const dias = page.locator('button[data-dia]');
  for (let i = 0; i < (await dias.count()); i++) {
    await dias.nth(i).click();
    await expect(page.locator('section.horas')).toHaveAttribute('aria-busy', 'false');
    if (await page.locator('button.franja').count()) break;
  }
  await capturar(page, `${prefijo}-2-dia-hora`, perfil);
  await page.locator('button.franja').first().click();
  await expect(page.locator('[data-paso="2"]')).toBeVisible();
  await capturar(page, `${prefijo}-3-confirmar`, perfil);
}

/** Abre el detalle de la primera cita visible de la agenda (cuadrícula o lista). */
async function abrirCita(page: Page) {
  const bloque = page.locator('[data-codigo]').filter({ visible: true }).first();
  await bloque.click();
  await expect(page.locator('[data-detalle-cita]')).toBeVisible();
}

test('visitante: acceso, registro, privacidad, reserva y estados', async ({ page }) => {
  test.setTimeout(300_000);
  mkdirSync(carpeta(), { recursive: true });
  const perfil = 'visitante';
  await page.goto('/ingresar');
  await capturar(page, '01-ingresar', perfil);
  await page.goto('/ingresar?returnUrl=%2Fn%2Fbarberturno%2Freservar');
  await expect(page.getByLabel('Contexto de la reserva')).toBeVisible();
  await capturar(page, '02-ingresar-con-barberia', perfil);
  await page.getByRole('button', { name: 'Ingresar', exact: true }).click();
  await capturar(page, '03-ingresar-errores', perfil);
  await page.goto('/registro');
  await capturar(page, '04-registro-sin-barberia', perfil);
  await page.goto('/registro?returnUrl=%2Fn%2Fbarberturno%2Freservar');
  await capturar(page, '05-registro-con-barberia', perfil);
  await page.goto('/acceso/google?resultado=error');
  await capturar(page, '06-acceso-google-error', perfil);
  await page.goto('/privacidad');
  await capturar(page, '07-privacidad', perfil);
  await recorrerReserva(page, '08-reserva', perfil);
  await page.goto('/n/no-existe/reservar');
  await capturar(page, '09-barberia-inexistente', perfil);
  await page.goto('/invitacion/token-que-no-existe');
  await capturar(page, '10-invitacion-invalida', perfil);
  await page.goto('/una-ruta-que-no-existe');
  await expect(page.locator('main')).toBeVisible();
  await capturar(page, '11-ruta-desconocida', perfil);
});

test('cliente: Mis citas, avisos, cancelar, reprogramar, perfil y barberías', async ({ page }) => {
  test.setTimeout(300_000);
  mkdirSync(carpeta(), { recursive: true });
  const perfil = 'cliente';
  await entrar(page, 'cliente@ejemplo.test');
  await page.goto('/n/barberturno/mis-citas');
  await expect(page.locator('h1').first()).toBeVisible();
  await capturar(page, '20-mis-citas', perfil);
  if (await abrirSiExiste(page.getByRole('button', { name: /^Avisos/ }))) {
    await capturar(page, '21-avisos', perfil);
    await cerrarDialogo(page);
  }
  if (await abrirSiExiste(page.getByRole('button', { name: 'Cancelar', exact: true }))) {
    await capturar(page, '22-cancelar-cita', perfil);
    await cerrarDialogo(page);
  }
  if (await abrirSiExiste(page.getByRole('link', { name: 'Reprogramar', exact: true }))) {
    await expect(page.locator('h1').first()).toBeVisible();
    await capturar(page, '23-reprogramar-cliente', perfil);
  }
  await recorrerReserva(page, '24-reserva-cliente', perfil);
  await page.goto('/perfil');
  await capturar(page, '25-perfil', perfil);
  await page.goto('/negocios');
  await capturar(page, '26-sus-barberias', perfil);
  await page.goto('/cambiar-password');
  await capturar(page, '27-cambiar-contrasena', perfil);
  await page.goto('/n/barberturno/configuracion');
  await expect(page.locator('main h1').first()).toBeVisible();
  await capturar(page, '28-sin-acceso-en-barberia', perfil);
});

test('barbero: agenda del día, detalle, semana y cuenta', async ({ page }) => {
  test.setTimeout(300_000);
  mkdirSync(carpeta(), { recursive: true });
  const perfil = 'barbero';
  await entrar(page, 'carlos@ejemplo.test');
  await page.goto('/n/barberturno/agenda');
  await expect(page.locator('app-agenda .linea-tiempo')).toHaveAttribute('aria-busy', 'false');
  await capturar(page, '30-agenda-barbero-dia', perfil);
  await abrirCita(page);
  await capturar(page, '31-agenda-barbero-detalle', perfil);
  await page.getByRole('button', { name: 'Cerrar detalle', exact: true }).click();
  await expect(page.locator('[data-detalle-cita]')).toHaveCount(0);
  await page.getByRole('radio', { name: 'Semana', exact: true }).click();
  await expect(page.locator('app-agenda .linea-tiempo')).toHaveAttribute('aria-busy', 'false');
  await capturar(page, '32-agenda-barbero-semana', perfil);
  await page.goto('/perfil');
  await capturar(page, '33-perfil-barbero', perfil);
});

test('propietario: panel, agenda, reserva asistida, administración y gestión', async ({ page }) => {
  test.setTimeout(600_000);
  mkdirSync(carpeta(), { recursive: true });
  const perfil = 'propietario';
  await entrar(page, 'encargado@ejemplo.test');
  await page.goto('/n/barberturno/inicio');
  await expect(page.locator('main h1').first()).toBeVisible();
  await capturar(page, '40-inicio', perfil);
  if (page.viewportSize()!.width < 768) {
    if (await abrirSiExiste(page.getByRole('button', { name: /^(Más|Abrir menú)$/ }))) {
      await capturar(page, '41-menu-celular', perfil);
      // El cajón abierto añade una entrada al historial (Atrás lo cierra, CP-5); Escape la retira con
      // history.back(), que abortaría el goto siguiente si no se espera.
      const atras = page.waitForEvent('framenavigated', { timeout: 3000 }).catch(() => undefined);
      await page.keyboard.press('Escape');
      await atras;
    }
  }
  await page.goto('/n/barberturno/agenda');
  await expect(page.locator('app-agenda .linea-tiempo')).toHaveAttribute('aria-busy', 'false');
  await capturar(page, '42-agenda-dia', perfil);
  await page.getByLabel('Fecha de Lima', { exact: true }).fill('2026-12-25');
  await page.getByRole('button', { name: 'Actualizar agenda', exact: true }).click();
  await expect(page.locator('app-agenda .linea-tiempo')).toHaveAttribute('aria-busy', 'false');
  await capturar(page, '42b-agenda-vacia', perfil);
  await page.route('**/api/n/barberturno/reservas?*', (r) =>
    r.fulfill({
      status: 503,
      contentType: 'application/problem+json',
      body: JSON.stringify({ detail: 'Agenda temporalmente no disponible.' }),
    }),
  );
  await page.getByRole('button', { name: 'Actualizar agenda', exact: true }).click();
  await expect(page.locator('app-agenda [role="alert"]').first()).toBeVisible();
  await capturar(page, '42c-agenda-error', perfil);
  await page.unroute('**/api/n/barberturno/reservas?*');
  await page.goto('/n/barberturno/agenda');
  await expect(page.locator('app-agenda .linea-tiempo')).toHaveAttribute('aria-busy', 'false');
  await abrirCita(page);
  await capturar(page, '43-agenda-detalle', perfil);
  const detalle = page.locator('[data-detalle-cita]');
  if (await abrirSiExiste(detalle.getByRole('button', { name: 'Reprogramar', exact: true }))) {
    await capturar(page, '44-agenda-reprogramar', perfil);
    await cerrarDialogo(page);
  }
  if (await abrirSiExiste(detalle.getByRole('button', { name: /^Más acciones para / }))) {
    await capturar(page, '45-agenda-mas-acciones', perfil);
    if (await abrirSiExiste(page.getByRole('menuitem', { name: 'Ver cambios', exact: true }))) {
      await capturar(page, '46-agenda-cambios', perfil);
      await cerrarDialogo(page);
    } else await page.keyboard.press('Escape');
  }
  if (
    await abrirSiExiste(detalle.getByRole('button', { name: /^(Iniciar atención|Confirmar)$/ }))
  ) {
    await capturar(page, '47-agenda-transicion', perfil);
    await cerrarDialogo(page);
  }
  await page.goto('/n/barberturno/agenda');
  await page.getByRole('radio', { name: 'Semana', exact: true }).click();
  await expect(page.locator('app-agenda .linea-tiempo')).toHaveAttribute('aria-busy', 'false');
  await capturar(page, '48-agenda-semana', perfil);
  // Reserva asistida: cuatro pasos, empieza por el cliente.
  await page.goto('/n/barberturno/reservar');
  await expect(page.locator('mat-step-header')).toHaveCount(4);
  await capturar(page, '49-reserva-asistida-1-cliente', perfil);
  for (const [n, ruta, boton] of [
    ['50-servicios', 'admin/servicios', 'Nuevo servicio'],
    ['52-barberos', 'admin/barberos', 'Nuevo barbero'],
  ] as const) {
    await page.goto('/n/barberturno/' + ruta);
    await expect(page.locator('main h1').first()).toBeVisible();
    await capturar(page, n, perfil);
    if (await abrirSiExiste(page.getByRole('button', { name: boton, exact: true }))) {
      await capturar(page, n.replace(/^(\d+)/, (d) => String(Number(d) + 1)) + '-dialogo', perfil);
      await cerrarDialogo(page);
    }
  }
  for (const [n, ruta] of [
    ['54-horarios', 'admin/horarios'],
    ['55-reportes', 'admin/reportes'],
    ['56-usuarios', 'admin/usuarios'],
    ['57-equipo', 'equipo'],
    ['58-invitaciones', 'invitaciones'],
    ['59-whatsapp', 'whatsapp'],
    ['60-configuracion', 'configuracion'],
  ] as const) {
    await page.goto('/n/barberturno/' + ruta);
    await expect(page.locator('main h1').first()).toBeVisible();
    await capturar(page, n, perfil);
    if (n === '59-whatsapp' && (await abrirSiExiste(page.locator('main a[href*="/whatsapp/"]')))) {
      await expect(page.locator('main h1').first()).toBeVisible();
      await capturar(page, '59b-whatsapp-conversacion', perfil);
    }
  }
  await page.goto('/n/barberturno/admin/horarios');
  await page.getByLabel('Barbero', { exact: true }).click();
  await page.getByRole('option').first().click();
  await expect(page.locator('main [aria-busy="true"]')).toHaveCount(0);
  await capturar(page, '54b-horarios-barbero', perfil);
  await page.goto('/negocios');
  await capturar(page, '61-sus-barberias-propietario', perfil);
});

test('multirol y plataforma: selección de barbería y papel, negocios de la plataforma', async ({
  page,
}) => {
  test.setTimeout(300_000);
  mkdirSync(carpeta(), { recursive: true });
  await entrar(page, 'multirol@ejemplo.test');
  await page.goto('/negocios');
  await expect(page.locator('main h1').first()).toBeVisible();
  await capturar(page, '70-multirol-barberias', 'multirol');
  await page.goto('/n/barberturno/configuracion');
  await expect(page.locator('main h1').first()).toBeVisible();
  await capturar(page, '72-configuracion-propietario', 'multirol');
  await page.goto('/negocios');
  if (await abrirSiExiste(page.getByRole('button', { name: /^Entrar/ }))) {
    if (await page.locator('mat-dialog-container').count()) {
      await capturar(page, '71-multirol-papel', 'multirol');
      await cerrarDialogo(page);
    }
  }
  await entrar(page, 'plataforma@ejemplo.test');
  await page.goto('/plataforma/negocios');
  await expect(page.locator('main h1').first()).toBeVisible();
  await capturar(page, '80-plataforma-negocios', 'plataforma');
  if (
    await abrirSiExiste(page.getByRole('button', { name: /^(Nueva barbería|Nuevo negocio|Crear)/ }))
  ) {
    if (await page.locator('mat-dialog-container').count()) {
      await capturar(page, '81-plataforma-alta', 'plataforma');
      await cerrarDialogo(page);
    }
  }
});

/** Último token del buzón local (V2-DA-134); el fixture fija BT_CORREO_BUZON. */
async function tokenDelBuzon(antes: Set<string>) {
  const directorio = process.env['BT_CORREO_BUZON']!;
  const limite = Date.now() + 10_000;
  while (Date.now() < limite) {
    for (const archivo of readdirSync(directorio).filter(
      (a) => a.endsWith('.txt') && !antes.has(a),
    )) {
      const token = /#([A-Za-z0-9_-]{43})/.exec(
        readFileSync(`${directorio}/${archivo}`, 'utf8'),
      )?.[1];
      if (token) return token;
    }
    await new Promise((seguir) => setTimeout(seguir, 100));
  }
  throw new Error('Sin mensaje nuevo en el buzón local.');
}

test('funciones V2-FN: inicio público, recuperación, Citas, Clientes y panel de la Agenda', async ({
  page,
}) => {
  test.setTimeout(600_000);
  mkdirSync(carpeta(), { recursive: true });
  // Visitante: inicio público sin y con última barbería, error de búsqueda y recuperación.
  await page.goto('/');
  await page.evaluate(() => localStorage.removeItem('barberturno.ultima-barberia'));
  await page.goto('/');
  await expect(page.getByLabel('Enlace o nombre de la barbería')).toBeVisible();
  await capturar(page, '90-inicio-publico', 'visitante');
  await page.getByLabel('Enlace o nombre de la barbería').fill('no-existe-esta');
  await page.getByRole('button', { name: 'Buscar', exact: true }).click();
  await expect(page.getByText('No encontramos esa barbería', { exact: false })).toBeVisible();
  await capturar(page, '91-inicio-publico-no-encontrada', 'visitante');
  await page.evaluate(() => localStorage.setItem('barberturno.ultima-barberia', 'barberturno'));
  await page.goto('/');
  await expect(page.getByRole('link', { name: /^Volver a / })).toBeVisible();
  await capturar(page, '92-inicio-publico-ultima-barberia', 'visitante');
  await page.goto('/ingresar');
  await page.getByRole('link', { name: '¿Olvidó su contraseña?' }).click();
  await expect(page).toHaveURL(/\/recuperar/);
  await capturar(page, '93-recuperar', 'visitante');
  const antes = new Set(readdirSync(process.env['BT_CORREO_BUZON']!));
  await page.getByLabel('Correo').fill('cliente@ejemplo.test');
  await page.getByRole('button', { name: 'Enviar enlace' }).click();
  await expect(page.locator('main').getByRole('status')).toContainText(
    'Si ese correo tiene una cuenta',
  );
  await capturar(page, '94-recuperar-enviado', 'visitante');
  const token = await tokenDelBuzon(antes);
  await page.goto(`/restablecer#${token}`);
  await expect(page.getByLabel('Nueva contraseña')).toBeVisible();
  await capturar(page, '95-restablecer', 'visitante');
  await page.getByRole('button', { name: 'Guardar contraseña' }).click();
  await capturar(page, '96-restablecer-errores', 'visitante');
  await page.goto('/');
  await page.goto('/restablecer#enlace-que-no-sirve');
  await expect(page.getByRole('alert')).toContainText('Este enlace ya no sirve');
  await capturar(page, '97-restablecer-enlace-vencido', 'visitante');

  // Propietario o encargado: Citas, Clientes y ficha.
  const perfil = 'propietario';
  await entrar(page, 'encargado@ejemplo.test');
  await page.goto('/n/barberturno/citas');
  await expect(page.getByRole('heading', { name: 'Citas', exact: true })).toBeVisible();
  await capturar(page, '100-citas', perfil);
  // En el celular los filtros empiezan plegados.
  const abrirFiltros = page.getByRole('button', { name: 'Mostrar filtros', exact: true });
  if (await abrirFiltros.isVisible()) {
    await abrirFiltros.click();
    await capturar(page, '101-citas-filtros-celular', perfil);
  }
  await expect(page.getByLabel('Buscar por cliente, teléfono o código')).toBeVisible();
  await page.getByLabel('Buscar por cliente, teléfono o código').fill('Luis');
  await page.getByLabel('Buscar por cliente, teléfono o código').press('Enter');
  await expect(page.locator('main [aria-busy="true"]')).toHaveCount(0);
  await capturar(page, '102-citas-busqueda', perfil);
  const fila = page.getByRole('button', { name: /^Abrir cita BT-/ }).filter({ visible: true });
  if (await fila.count()) {
    await fila.first().click();
    await expect(page.getByRole('region', { name: /^Detalle de la cita BT-/ })).toBeVisible();
    await capturar(page, '103-citas-detalle', perfil);
    await page.keyboard.press('Escape');
  }
  await page.getByLabel('Buscar por cliente, teléfono o código').fill('zzzz-sin-resultados');
  await page.getByLabel('Buscar por cliente, teléfono o código').press('Enter');
  await expect(page.locator('main [aria-busy="true"]')).toHaveCount(0);
  await capturar(page, '104-citas-sin-resultados', perfil);
  await page.goto('/n/barberturno/clientes');
  await expect(page.getByLabel('Buscar por nombre o teléfono')).toBeVisible();
  await capturar(page, '110-clientes', perfil);
  await page
    .getByRole('link', { name: /^Ver ficha de / })
    .filter({ visible: true })
    .first()
    .click();
  await expect(page.getByRole('region', { name: 'Historial de citas' })).toBeVisible();
  await capturar(page, '111-cliente-ficha', perfil);
  await page.getByRole('button', { name: 'Editar', exact: true }).click();
  await expect(page.locator('mat-dialog-container')).toBeVisible();
  await capturar(page, '112-cliente-editar', perfil);
  await cerrarDialogo(page);
  await page.goto('/n/barberturno/clientes/999999');
  await expect(page.getByRole('link', { name: 'Volver a Clientes' })).toBeVisible();
  await capturar(page, '113-cliente-no-encontrado', perfil);

  // Agenda con el panel abierto en tableta (corrección del solapamiento): 800 y 1024 px.
  if (page.viewportSize()!.width >= 1200) {
    const original = page.viewportSize()!;
    for (const width of [800, 1024]) {
      await page.setViewportSize({ width, height: 900 });
      await page.goto('/n/barberturno/agenda');
      await expect(page.locator('app-agenda .linea-tiempo')).toHaveAttribute('aria-busy', 'false');
      await abrirCita(page);
      await capturar(page, `105-agenda-detalle-${width}`, perfil);
    }
    await page.setViewportSize(original);
  }
});
