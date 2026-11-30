import type { Page } from '@playwright/test';
import { expect, test } from './fixture';

async function comprobarSinDesbordeHorizontal(page: Page, etiqueta: string) {
  await expect(page.locator('main')).toBeVisible();
  await expect(page.locator('main [aria-busy="true"]')).toHaveCount(0);
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= document.documentElement.clientWidth,
    ),
    `Sin desborde horizontal en ${etiqueta}`,
  ).toBe(true);
}

test('web comercial /para-barberias carga con sus anclas, tabla de precios desde GET /api/planes real y sin desborde en 390 px', async ({
  page,
}) => {
  await page.context().clearCookies();
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto('/para-barberias');

  await expect(page.getByRole('heading', { level: 1 })).toHaveCount(1);
  await expect(page.getByRole('link', { name: 'Busco una barbería' }).first()).toBeVisible();
  await expect(page.getByRole('link', { name: 'Ingresar' }).first()).toBeVisible();
  await expect(page.getByRole('link', { name: 'Empezar prueba gratis' }).first()).toBeVisible();

  for (const seccionId of ['funciones', 'demostracion', 'precios', 'preguntas', 'contacto']) {
    await expect(page.locator(`#${seccionId}`)).toBeVisible();
    await expect(page.locator(`a[href="#${seccionId}"]`).first()).toBeVisible();
  }

  await expect(page.locator('#demostracion')).toContainText(
    'Capturas reales con datos ficticios de demostración',
  );

  const tabla = page.locator('#precios table');
  await expect(tabla).toBeVisible();
  await expect(tabla).toContainText('S/0');
  await expect(tabla).toContainText('7 días sin tarjeta');
  await expect(tabla).toContainText(/S\/\s*40[.,]00/);
  await expect(tabla).toContainText(/S\/\s*79[.,]90/);
  await expect(tabla).toContainText('Disponible pronto');

  await comprobarSinDesbordeHorizontal(page, 'para-barberias-1440');

  // En celular (390 px), la tabla selecciona un plan con el control segmentado y no desborda.
  await page.setViewportSize({ width: 390, height: 844 });
  await comprobarSinDesbordeHorizontal(page, 'para-barberias-390-plus');

  const selectorMovil = page.getByRole('group', { name: 'Elegir plan para comparar' });
  await expect(selectorMovil).toBeVisible();

  await selectorMovil.getByRole('button', { name: 'Pro', exact: true }).click();
  await expect(tabla).toContainText(/S\/\s*79[.,]90/);
  await comprobarSinDesbordeHorizontal(page, 'para-barberias-390-pro');

  await selectorMovil.getByRole('button', { name: 'Prueba', exact: true }).click();
  await expect(tabla).toContainText('7 días sin tarjeta');
  await comprobarSinDesbordeHorizontal(page, 'para-barberias-390-prueba');
});

test('alta de dueño en /registro-negocio llega a /n/<slug>/primeros-pasos y rechaza un slug duplicado en el campo dirección', async ({
  page,
}, testInfo) => {
  await page.context().clearCookies();
  const sufijo = `${testInfo.project.name}-${Date.now().toString(36)}`
    .toLowerCase()
    .replace(/[^a-z0-9-]+/g, '-');
  const nombreBarberia = `Barbería Piloto ${sufijo}`;
  const slugEsperado = `barberia-piloto-${sufijo}`;
  const correoDueno = `dueno-${sufijo}@ejemplo.test`;

  await page.goto('/registro-negocio');
  await expect(
    page.getByRole('heading', { level: 1, name: 'Registrar su barbería', exact: true }),
  ).toBeVisible();

  await page.getByLabel('Nombre de la barbería', { exact: true }).fill(nombreBarberia);
  const campoSlug = page.getByLabel('Dirección web', { exact: true });
  await expect(campoSlug).toHaveValue(slugEsperado);
  await expect(page.locator('#vista-previa-slug')).toContainText(`/n/${slugEsperado}`);

  await page.getByLabel('Nombre', { exact: true }).fill('Propietario Ficticio E2E');
  await page.getByLabel('Correo', { exact: true }).fill(correoDueno);
  await page.getByLabel('Teléfono', { exact: true }).fill('999123456');
  await page.getByLabel('Contraseña', { exact: true }).fill('ClaveFicticia123');
  await page
    .getByRole('checkbox', {
      name: 'Acepto los términos del servicio y el aviso de privacidad',
    })
    .check();

  await page.getByRole('button', { name: 'Empezar prueba gratis', exact: true }).click();
  await expect(page).toHaveURL(new RegExp(`/n/${slugEsperado}/primeros-pasos(?:\\?|$)`));

  // Segundo intento con el mismo slug desde una sesión limpia → 409 SLUG_DUPLICADO en el campo dirección.
  await page.context().clearCookies();
  await page.goto('/registro-negocio');
  await page.getByLabel('Nombre de la barbería', { exact: true }).fill('Otra Barbería Ficticia');
  await page.getByLabel('Dirección web', { exact: true }).fill(slugEsperado);
  await page.getByLabel('Nombre', { exact: true }).fill('Segundo Propietario Ficticio');
  await page.getByLabel('Correo', { exact: true }).fill(`dueno-dup-${sufijo}@ejemplo.test`);
  await page.getByLabel('Contraseña', { exact: true }).fill('ClaveFicticia123');
  await page
    .getByRole('checkbox', {
      name: 'Acepto los términos del servicio y el aviso de privacidad',
    })
    .check();

  await page.getByRole('button', { name: 'Empezar prueba gratis', exact: true }).click();
  await expect(page).toHaveURL(/\/registro-negocio$/);

  const campoDireccion = page.locator('mat-form-field').filter({ hasText: 'Dirección web' });
  await expect(campoDireccion.locator('mat-error')).toBeVisible();
});
