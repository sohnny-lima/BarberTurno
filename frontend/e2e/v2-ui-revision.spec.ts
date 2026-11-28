import type { Page } from '@playwright/test';
import { test, expect } from './fixture';

/**
 * Capturas de revisión de la primera versión navegable del rediseño (V2-UI, 28/11/2026).
 * No comprueba reglas: deja PNG en tmp/capturas-ui/<proyecto>/ para que el responsable ajuste el
 * diseño, con títulos rectos y en cursiva (V2-DA-125). Datos de la semilla demo, ficticios.
 */
const destino = (page: Page, nombre: string) =>
  `tmp/capturas-ui/${test.info().project.name}/${nombre}.png`;

async function capturar(page: Page, nombre: string) {
  await expect(page.locator('main [aria-busy="true"]')).toHaveCount(0);
  await expect(page.locator('h1').first()).toBeVisible();
  await page.evaluate(() => document.fonts.ready);
  await page.waitForTimeout(300);
  await page.screenshot({ path: destino(page, nombre), fullPage: true });
  // En el celular, además, la primera pantalla tal como se ve (barras fijas en su sitio).
  if (test.info().project.name === 'celular')
    await page.screenshot({ path: destino(page, nombre + '-pantalla') });
}

async function titulos(page: Page, modo: 'rectos' | 'cursiva') {
  await page.evaluate((valor) => {
    localStorage.setItem('bt-diseno.titulos', valor);
    document.documentElement.dataset['titulos'] = valor;
  }, modo);
}

async function ingresar(page: Page, correo: string) {
  await page.goto('/ingresar');
  await page.getByLabel('Correo', { exact: true }).fill(correo);
  await page.getByLabel('Contraseña', { exact: true }).evaluate((elemento, valor) => {
    (elemento as HTMLInputElement).value = valor;
    elemento.dispatchEvent(new Event('input', { bubbles: true }));
  }, process.env['BT_DEMO_PASSWORD']!);
  await page.getByRole('button', { name: 'Ingresar', exact: true }).click();
  await expect(page).not.toHaveURL(/\/ingresar(?:\?|$)/);
}

async function recorridoReserva(page: Page, sufijo: string) {
  await page.goto('/n/barberturno/reservar');
  await expect(page.locator('mat-step-header')).toHaveCount(3);
  await capturar(page, `03-barberia-servicio${sufijo}`);
  await page.getByRole('radio').first().check();
  await capturar(page, `04-servicio-elegido${sufijo}`);
  await page.getByRole('button', { name: 'Elegir fecha y hora', exact: true }).click();
  const dias = page.locator('button[data-dia]');
  for (let i = 0; i < (await dias.count()); i++) {
    await dias.nth(i).click();
    await expect(page.locator('section.horas')).toHaveAttribute('aria-busy', 'false');
    if (await page.locator('button.franja').count()) break;
  }
  await capturar(page, `05-dia-hora${sufijo}`);
  await page.locator('button.franja').first().click();
  await expect(page.locator('[data-paso="2"]')).toBeVisible();
  await capturar(page, `06-confirmar${sufijo}`);
}

test('capturas de revisión del rediseño', async ({ page }) => {
  test.setTimeout(240_000);
  for (const modo of ['rectos', 'cursiva'] as const) {
    const sufijo = modo === 'cursiva' ? '-cursiva' : '';
    await page.goto('/ingresar?returnUrl=' + encodeURIComponent('/n/barberturno/reservar'));
    await titulos(page, modo);
    await page.reload();
    await capturar(page, `01-ingresar${sufijo}`);
    await page.goto('/registro');
    await capturar(page, `02-registro-sin-barberia${sufijo}`);
    await recorridoReserva(page, sufijo);
    await page.getByRole('button', { name: 'Confirmar reserva', exact: true }).click();
    await expect(page).toHaveURL(/\/ingresar\?/);
    await capturar(page, `07-ingresar-con-seleccion${sufijo}`);
    await ingresar(page, 'encargado@ejemplo.test');
    await page.goto('/n/barberturno/inicio');
    await expect(page.locator('.titulo-marca').first()).toBeVisible();
    await capturar(page, `08-panel-inicio${sufijo}`);
    await page.goto('/n/barberturno/agenda');
    await capturar(page, `09-panel-agenda-base${sufijo}`);
    await page.context().clearCookies();
    await page.evaluate(() => sessionStorage.clear());
  }
});
