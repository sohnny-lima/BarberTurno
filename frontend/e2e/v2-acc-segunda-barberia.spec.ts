import { test, expect } from './fixture';

/** Cuenta nueva y ficticia, cliente solo de la barbería principal: sin ficha en Sur. */
async function registrarClienteNuevo(page: import('@playwright/test').Page, sufijo: string) {
  await page.goto('/registro?returnUrl=' + encodeURIComponent('/n/barberturno/reservar'));
  await page.getByLabel('Nombre', { exact: true }).fill('Cliente Segunda Barbería');
  await page.getByLabel('Correo', { exact: true }).fill(`e2e-acc-${sufijo}@ejemplo.test`);
  await page.getByLabel('Teléfono', { exact: true }).fill('999000123');
  await page.getByLabel('Contraseña', { exact: true }).fill('ClaveFicticia123');
  await page.getByLabel('Confirmar contraseña', { exact: true }).fill('ClaveFicticia123');
  await page.getByRole('checkbox', { name: 'Acepto el aviso de privacidad' }).check();
  await page.getByRole('button', { name: 'Crear cuenta', exact: true }).click();
  // V2-DA-122: el registro vuelve a la reserva de la barbería de origen.
  await expect(page).toHaveURL(/\/n\/barberturno\/reservar(?:\?|$)/);
  return `e2e-acc-${sufijo}@ejemplo.test`;
}

async function elegirPrimeraFranja(page: import('@playwright/test').Page) {
  await page.getByRole('radio').first().check();
  await page.getByRole('button', { name: 'Elegir fecha y hora', exact: true }).click();
  const dias = page.locator('button[data-dia]');
  const horas = page.locator('button.franja');
  for (let indice = 0; indice < (await dias.count()); indice++) {
    await dias.nth(indice).click();
    await expect(page.locator('section.horas')).toHaveAttribute('aria-busy', 'false');
    if (await horas.count()) {
      await horas.first().click();
      await expect(page.locator('[data-paso="2"]')).toBeVisible();
      return;
    }
  }
  throw new Error('No se encontró una franja disponible en los próximos siete días.');
}

test('cliente de la barbería principal se da de alta expresamente en Sur y reserva', async ({
  page,
}, informacion) => {
  const correo = await registrarClienteNuevo(
    page,
    informacion.project.name + '-' + Date.now().toString(36),
  );
  await page.goto('/n/sur/reservar');
  await expect(page.locator('mat-step-header')).toHaveCount(3);
  await elegirPrimeraFranja(page);
  await expect(page.locator('.resumen')).toBeVisible();
  // V2-CIERRE (U-5): el profesional asignado se ve en la banda del resumen, sin desplazarse en el celular.
  await expect(page.locator('.resumen .tique-profesional')).toBeInViewport();
  await expect(page.locator('.resumen .tique-profesional')).toHaveText(/^Con .+/);
  const servicio = (await page.locator('.resumen .tique-cuerpo h2').textContent())?.trim();
  const hora = (await page.locator('.resumen .tique-hora').textContent())?.trim();
  await page.getByRole('button', { name: 'Confirmar reserva', exact: true }).click();
  const tarjeta = page.getByRole('region', { name: 'Registro como cliente', exact: true });
  await expect(tarjeta).toContainText(correo);
  await expect(tarjeta).toContainText('La barbería verá su nombre, correo y teléfono.');
  const alta = page.waitForResponse(
    (respuesta) =>
      new URL(respuesta.url()).pathname === '/api/n/sur/clientes/alta' &&
      respuesta.request().method() === 'POST',
  );
  await tarjeta.getByRole('button', { name: 'Registrarme y reservar', exact: true }).click();
  expect((await alta).status()).toBe(201);
  await expect(page).toHaveURL(/\/n\/sur\/mis-citas(?:\?|$)/);
  const cita = page.locator('app-reserva-tarjeta');
  await expect(cita).toHaveCount(1);
  await expect(cita).toContainText(servicio!);
  await expect(cita).toContainText(hora!);
});

test('visitante recarga Ingresar y recupera su selección al iniciar sesión', async ({ page }) => {
  await page.goto('/n/sur/reservar');
  await expect(page.locator('mat-step-header')).toHaveCount(3);
  await elegirPrimeraFranja(page);
  const servicio = (await page.locator('.resumen .tique-cuerpo h2').textContent())?.trim();
  const hora = (await page.locator('.resumen .tique-hora').textContent())?.trim();
  expect(servicio).toBeTruthy();
  expect(hora).toBeTruthy();
  await page.getByRole('button', { name: 'Confirmar reserva', exact: true }).click();
  await expect(page).toHaveURL(/\/ingresar\?returnUrl=/);
  const retorno = new URL(page.url()).searchParams.get('returnUrl');
  expect(retorno).toBe('/n/sur/reservar');
  await page.reload();
  await expect(page.getByRole('heading', { name: 'Iniciar sesión' })).toBeVisible();
  // La tarjeta de contexto muestra el nombre público, no el nombre corto (V2-ACC E1b).
  await expect(page.getByLabel('Contexto de la reserva')).toHaveText('Reservando en Barbería Sur');
  await page.getByLabel('Correo', { exact: true }).fill('cliente@ejemplo.test');
  await page.getByLabel('Contraseña', { exact: true }).evaluate((elemento, valor) => {
    (elemento as HTMLInputElement).value = valor;
    elemento.dispatchEvent(new Event('input', { bubbles: true }));
  }, process.env['BT_DEMO_PASSWORD']!);
  await page.getByRole('button', { name: 'Ingresar', exact: true }).click();
  await expect(page).toHaveURL(/\/n\/sur\/reservar/);
  await expect(page.locator('.resumen .tique-cuerpo h2')).toHaveText(servicio!);
  await expect(page.locator('.resumen .tique-hora')).toHaveText(hora!);
});
