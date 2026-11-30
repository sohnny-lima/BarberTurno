import { readFileSync, writeFileSync, mkdirSync } from 'node:fs';
import { join } from 'node:path';
import type { Page } from '@playwright/test';
import { test, expect } from './fixture';

/**
 * Capturas de comparación de las propuestas de sistema de diseño A, B y C (V2-UI E5, 28/11/2026).
 * Inyecta el CSS generado por e2e/sistemas/generar.mjs sobre la aplicación real, sin cambiar su
 * código, y recorre las mismas pantallas con cada propuesta (títulos rectos). No comprueba reglas:
 * deja PNG en tmp/capturas-sistemas/<proyecto>/<propuesta>-<pantalla>.png. Datos demo, ficticios.
 */
const carpeta = join(__dirname, 'sistemas');

/** CSS de la propuesta; la fuente se sirve desde el mismo origen porque la CSP solo admite font-src 'self'. */
function estilos(id: string): string {
  const css = readFileSync(join(carpeta, `${id}.css`), 'utf8');
  return css.replace(
    /__FUENTE_([A-Z]+)__/,
    (_, nombre: string) => `/__propuesta/${nombre.toLowerCase()}.woff2`,
  );
}

const destino = (id: string, nombre: string, sufijo = '') =>
  `tmp/capturas-sistemas/${test.info().project.name}/${id}-${nombre}${sufijo}.png`;

async function capturar(page: Page, id: string, nombre: string) {
  await expect(page.locator('main [aria-busy="true"]')).toHaveCount(0);
  await expect(page.locator('h1').first()).toBeVisible();
  await page.evaluate(() => document.fonts.ready);
  // Sin animaciones en curso: el paso del stepper deja fotogramas desplazados si se captura antes.
  await page.waitForFunction(() =>
    document.getAnimations().every((a) => a.playState !== 'running'),
  );
  await page.waitForTimeout(300);
  await page.screenshot({ path: destino(id, nombre), fullPage: true });
  if (test.info().project.name === 'celular')
    await page.screenshot({ path: destino(id, nombre, '-pantalla') });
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

for (const id of ['a', 'b', 'c']) {
  test(`propuesta ${id.toUpperCase()} sobre las pantallas reales`, async ({ page }) => {
    test.setTimeout(180_000);
    const css = estilos(id);
    await page.route('**/__propuesta/*.woff2', (ruta) => {
      const nombre = new URL(ruta.request().url()).pathname.split('/').pop()!.replace('.woff2', '');
      return ruta.fulfill({
        contentType: 'font/woff2',
        body: readFileSync(join(carpeta, 'fuentes', `${nombre}-latin-wght-normal.woff2`)),
      });
    });
    await page.addInitScript((texto) => {
      localStorage.setItem('bt-diseno.titulos', 'rectos');
      const poner = () => {
        const s = document.createElement('style');
        s.dataset['propuesta'] = 'si';
        s.textContent = texto;
        document.head.appendChild(s);
      };
      if (document.head) poner();
      else document.addEventListener('DOMContentLoaded', poner, { once: true });
    }, css);

    await page.goto('/ingresar');
    // Comprobación de la fuente efectiva y de las cifras tabulares (dato para el informe).
    const medida = await page.evaluate(async () => {
      await document.fonts.ready;
      const span = (texto: string, tabular: boolean) => {
        const e = document.createElement('span');
        e.textContent = texto;
        e.style.cssText = `font: 600 20px 'BT Propuesta'; position: absolute;${tabular ? 'font-variant-numeric: tabular-nums' : ''}`;
        document.body.appendChild(e);
        const ancho = e.getBoundingClientRect().width;
        e.remove();
        return ancho;
      };
      return {
        caras: [...document.fonts].map((c) => c.family + ' ' + c.weight + ' ' + c.status),
        cargada: [...document.fonts].some(
          (c) => c.family.includes('BT Propuesta') && c.status === 'loaded',
        ),
        proporcional: { unos: span('1111', false), ceros: span('0000', false) },
        tabular: { unos: span('1111', true), ceros: span('0000', true) },
      };
    });
    mkdirSync('tmp/capturas-sistemas', { recursive: true });
    writeFileSync(
      `tmp/capturas-sistemas/fuente-${id}-${test.info().project.name}.json`,
      JSON.stringify(medida),
    );
    // La comparación solo vale si la fuente de la propuesta llegó a cargarse.
    expect(medida.cargada).toBe(true);
    expect(medida.tabular.unos).toBeCloseTo(medida.tabular.ceros, 1);

    await capturar(page, id, '01-ingresar');
    await page.goto('/n/barberturno/reservar');
    await expect(page.locator('mat-step-header')).toHaveCount(3);
    await page.getByRole('radio').first().check();
    await capturar(page, id, '02-servicio-elegido');
    await page.getByRole('button', { name: 'Elegir fecha y hora', exact: true }).click();
    const dias = page.locator('button[data-dia]');
    for (let i = 0; i < (await dias.count()); i++) {
      await dias.nth(i).click();
      await expect(page.locator('section.horas')).toHaveAttribute('aria-busy', 'false');
      if (await page.locator('button.franja').count()) break;
    }
    await capturar(page, id, '03-dia-hora');
    await page.locator('button.franja').first().click();
    await expect(page.locator('[data-paso="2"]')).toBeVisible();
    await capturar(page, id, '04-confirmar');
    await page.getByRole('button', { name: 'Confirmar reserva', exact: true }).click();
    await expect(page).toHaveURL(/\/ingresar\?/);
    await ingresar(page, 'encargado@ejemplo.test');
    await page.goto('/n/barberturno/inicio');
    await expect(page.locator('main h1').first()).toBeVisible();
    await capturar(page, id, '05-panel-inicio');
  });
}
