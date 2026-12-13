import { request, type Page } from '@playwright/test';
import AxeBuilder from '@axe-core/playwright';
import { test, expect, sesionApi, escribir } from './fixture';

const FOTO = /\/api\/n\/barberturno\/barberos\/\d+\/foto\?v=[0-9a-f]{16}$/;

async function entrar(page: Page, correo: string) {
  const api = await sesionApi(correo);
  try {
    await page.context().clearCookies();
    await page.context().addCookies((await api.storageState()).cookies);
  } finally {
    await api.dispose();
  }
}
/** Cuenta propia: las del escenario pueden tener ya el máximo de citas por otras pruebas. */
async function clienteNuevo() {
  const correo = 'cliente-ux4@ejemplo.test';
  const api = await request.newContext({ baseURL: 'http://localhost:8081' });
  try {
    await api.get('/api/auth/sesion');
    await escribir(api, '/api/n/barberturno/registro', {
      nombre: 'Cliente ficticio UX4',
      correo,
      telefono: '999000174',
      password: process.env['BT_DEMO_PASSWORD'],
      aceptaPrivacidad: true,
    });
  } finally {
    await api.dispose();
  }
  return correo;
}
async function accesible(page: Page) {
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
  expect((await new AxeBuilder({ page }).analyze()).violations).toEqual([]);
}
/** Ilustración apaisada dibujada en el navegador: no retrata a nadie. */
async function ilustracion(page: Page) {
  const base64 = await page.evaluate(() => {
    const lienzo = document.createElement('canvas');
    lienzo.width = 1600;
    lienzo.height = 1200;
    const p = lienzo.getContext('2d')!;
    const fondo = p.createLinearGradient(0, 0, 1600, 1200);
    fondo.addColorStop(0, '#ffffff');
    fondo.addColorStop(1, '#ece8e1');
    p.fillStyle = fondo;
    p.fillRect(0, 0, 1600, 1200);
    p.fillStyle = '#ffffff';
    p.beginPath();
    p.ellipse(800, 1150, 420, 480, 0, 0, Math.PI * 2);
    p.fill();
    p.fillStyle = '#c99b78';
    p.beginPath();
    p.ellipse(800, 470, 190, 240, 0, 0, Math.PI * 2);
    p.fill();
    p.fillStyle = '#2a211c';
    p.beginPath();
    p.ellipse(800, 310, 210, 130, 0, 0, Math.PI * 2);
    p.fill();
    return lienzo.toDataURL('image/png').split(',')[1];
  });
  return { name: 'ilustracion.png', mimeType: 'image/png', buffer: Buffer.from(base64, 'base64') };
}
const cargada = (page: Page, selector: string) =>
  page
    .locator(selector)
    .filter({ visible: true })
    .first()
    .evaluate((img: HTMLImageElement) => [img.naturalWidth, img.naturalHeight]);

test.setTimeout(60_000);
test('V2-UX4: el gestor sube la foto y el cliente reserva viéndola, sin esperas', async ({
  page,
}, info) => {
  const captura = async (nombre: string) =>
    page.screenshot({ path: info.outputPath(nombre + '.png') });
  await entrar(page, 'multirol@ejemplo.test');
  await page.goto('/n/barberturno/admin/barberos');
  const abrir = async () => {
    const fila = page
      .locator('tr, .ficha')
      .filter({ hasText: 'Carlos' })
      .filter({ visible: true })
      .first();
    await fila.getByRole('button', { name: /^Editar/ }).click();
    return page.getByRole('dialog');
  };
  let dialogo = await abrir();
  await dialogo.locator('input[type=file]').setInputFiles(await ilustracion(page));
  await expect(dialogo.getByRole('status')).toHaveText('Foto guardada.');
  await expect(dialogo.getByRole('button', { name: 'Cambiar foto', exact: true })).toBeVisible();
  await expect(dialogo.locator('app-retrato img')).toHaveAttribute('src', FOTO);
  await accesible(page);
  await captura('dialogo-foto');
  await dialogo.getByRole('button', { name: 'Cancelar', exact: true }).click();
  await expect(page.locator('app-retrato img').filter({ visible: true }).first()).toBeVisible();

  await entrar(page, await clienteNuevo());
  await page.goto('/n/barberturno/reservar');
  await page.getByRole('radio', { name: 'Corte clásico', exact: true }).check();
  const carlos = page.getByRole('radio', { name: /^Carlos/ });
  await carlos.check({ force: true });
  const activa = 'app-reserva-escaparate .capa.activa';
  await expect(page.locator(activa)).toHaveCount(1);
  await expect(page.locator(activa + ' .nombre')).toHaveText('Carlos');
  await expect(page.locator(activa + ' img')).toHaveAttribute('src', FOTO);
  await expect.poll(() => cargada(page, activa + ' img')).toEqual([720, 900]);
  await page.locator('app-reserva-escaparate').scrollIntoViewIfNeeded();
  await page.waitForTimeout(400);
  await accesible(page);
  await captura('escaparate');

  await page.getByRole('button', { name: 'Elegir fecha y hora', exact: true }).click();
  const telon = page.locator('app-telon .telon');
  await expect(telon).toContainText('¡Vamos con Carlos!');
  // Los toques atraviesan el telón y el paso siguiente ya tiene el foco.
  await expect(telon).toHaveCSS('pointer-events', 'none');
  await expect(page.locator('[data-paso="1"]')).toBeFocused();
  await expect(telon).toHaveCount(0);
  const franja = page.locator('[data-franja]:not(:disabled)').first();
  if (!(await franja.isVisible())) await page.locator('.dia:not(:disabled)').nth(2).click();
  await franja.click();
  await expect(page.locator('.tique-banda img')).toHaveAttribute('src', FOTO);
  await page.waitForTimeout(400);
  await accesible(page);
  await captura('resumen');
  await page.getByRole('button', { name: /^Confirmar/ }).click();
  await expect(telon).toContainText(/¡Cita reservada!|¡Solicitud enviada!/);
  await page.waitForTimeout(500);
  await captura('telon-final');
  await expect(page).toHaveURL(/mis-citas/);
  await expect(telon).toHaveCount(0);

  await entrar(page, 'multirol@ejemplo.test');
  await page.goto('/n/barberturno/admin/barberos');
  dialogo = await abrir();
  await dialogo.getByRole('button', { name: 'Quitar foto', exact: true }).click();
  await expect(dialogo.getByRole('status')).toHaveText('Foto retirada.');
  await expect(dialogo.locator('app-retrato')).toHaveText('C');
});

test('V2-UX4: con movimiento reducido no hay telón ni desplazamientos', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await page.goto('/n/barberturno/reservar');
  await page.getByRole('radio', { name: 'Corte clásico', exact: true }).check();
  await page.getByRole('radio', { name: /^Carlos/ }).check({ force: true });
  await page.getByRole('button', { name: 'Elegir fecha y hora', exact: true }).click();
  await expect(page.locator('[data-paso="1"]')).toBeFocused();
  await expect(page.locator('app-telon .telon')).toHaveCount(0);
});
