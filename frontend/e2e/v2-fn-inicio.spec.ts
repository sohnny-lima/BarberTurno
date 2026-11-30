import AxeBuilder from '@axe-core/playwright';
import type { Page } from '@playwright/test';
import { expect, test } from './fixture';

async function comprobarSinDesbordeYAxe(page: Page, etiqueta: string) {
  await expect(page.locator('main')).toBeVisible();
  await expect(page.locator('main [aria-busy="true"]')).toHaveCount(0);
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= document.documentElement.clientWidth,
    ),
    `Sin desborde horizontal en ${etiqueta}`,
  ).toBe(true);
  const axe = await new AxeBuilder({ page }).analyze();
  const relevantes = axe.violations.filter(
    (v) => v.impact === 'serious' || v.impact === 'critical',
  );
  expect(
    relevantes.map((v) => ({
      id: v.id,
      impact: v.impact,
      elementos: v.nodes.map((n) => n.target),
    })),
    `Axe en ${etiqueta}`,
  ).toEqual([]);
}

test('visitante en / ve el inicio público, valida barbería inexistente, busca la de demostración y al volver ve Volver a {Barbería}', async ({
  page,
}) => {
  await page.context().clearCookies();
  await page.goto('/');
  await page.evaluate(() => localStorage.clear());

  for (const viewport of [
    { width: 360, height: 800 },
    { width: 390, height: 844 },
    { width: 1440, height: 900 },
  ]) {
    await page.setViewportSize(viewport);
    await page.goto('/');
    await expect(page.getByRole('heading', { level: 1 })).toHaveCount(1);
    await expect(
      page.getByRole('heading', { level: 1, name: 'Encontrar su barbería', exact: true }),
    ).toBeVisible();
    await expect(page.getByRole('link', { name: 'Ingresar', exact: true })).toBeVisible();
    await expect(page.getByRole('link', { name: 'Crear cuenta', exact: true })).toBeVisible();
    await expect(page.getByRole('link', { name: 'Privacidad', exact: true })).toBeVisible();
    await expect(page.getByText('Pida el enlace a su barbería', { exact: true })).toBeVisible();
    await expect(page.getByText('Elija servicio, barbero y hora', { exact: true })).toBeVisible();
    await expect(page.getByText('Reciba la confirmación', { exact: true })).toBeVisible();
    await expect(page.locator('main [mat-flat-button]')).toHaveCount(1);
    await expect(page.locator('main [mat-flat-button]')).toHaveText('Buscar');
    await comprobarSinDesbordeYAxe(page, `inicio-${viewport.width}`);
  }

  const campo = page.getByLabel('Enlace o nombre de la barbería', { exact: true });
  await expect(campo).toHaveAttribute('autocomplete', 'off');
  await expect(campo).toHaveAttribute('enterkeyhint', 'go');

  await campo.fill('barberia-inexistente');
  await page.getByRole('button', { name: 'Buscar', exact: true }).click();
  await expect(page.locator('mat-error')).toHaveText(
    'No encontramos esa barbería. Revise el enlace que le dieron.',
  );
  await expect(page).toHaveURL(/\/$/);

  await campo.fill('barberturno');
  await page.getByRole('button', { name: 'Buscar', exact: true }).click();
  await expect(page).toHaveURL(/\/n\/barberturno\/reservar$/);
  await expect(
    page.getByRole('heading', { level: 1, name: 'Reservar un turno', exact: true }),
  ).toBeVisible();
  await expect(page.getByRole('radio', { name: 'Corte clásico', exact: true })).toBeVisible();

  for (const viewport of [
    { width: 360, height: 800 },
    { width: 390, height: 844 },
    { width: 1440, height: 900 },
  ]) {
    await page.setViewportSize(viewport);
    await page.goto('/');
    const volver = page.getByRole('link', { name: 'Volver a BarberTurno', exact: true });
    await expect(volver).toBeVisible();
    await expect(page.locator('main [mat-flat-button]')).toHaveCount(1);
    await expect(page.locator('main [mat-flat-button]')).toHaveText('Volver a BarberTurno');
    await comprobarSinDesbordeYAxe(page, `inicio-retorno-${viewport.width}`);
  }

  await page.getByRole('link', { name: 'Volver a BarberTurno', exact: true }).click();
  await expect(page).toHaveURL(/\/n\/barberturno\/reservar$/);
});
