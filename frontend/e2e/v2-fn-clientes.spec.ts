import type { Page } from '@playwright/test';
import { test, expect, sesionApi } from './fixture';

async function entrarComo(page: Page, correo: string) {
  const api = await sesionApi(correo);
  try {
    await page.context().clearCookies();
    await page.context().addCookies((await api.storageState()).cookies);
  } finally {
    await api.dispose();
  }
}

async function asegurarFichaEnSur(): Promise<number> {
  const clienteSur = await sesionApi('cliente@ejemplo.test');
  try {
    const estado = await clienteSur.storageState();
    const token = estado.cookies.find((c) => c.name === 'XSRF-TOKEN')?.value ?? '';
    const alta = await clienteSur.post('/api/n/sur/clientes/alta', {
      headers: { 'X-XSRF-TOKEN': decodeURIComponent(token) },
    });
    if (alta.status() === 201) {
      const creada = (await alta.json()) as { id: number };
      return creada.id;
    }
    expect(alta.status()).toBe(409);
  } finally {
    await clienteSur.dispose();
  }
  const propietarioSur = await sesionApi('encargado@ejemplo.test');
  try {
    const respuesta = await propietarioSur.get('/api/n/sur/clientes');
    expect(respuesta.status()).toBe(200);
    const pagina = (await respuesta.json()) as { contenido: { id: number }[] };
    expect(pagina.contenido.length).toBeGreaterThan(0);
    return pagina.contenido[0].id;
  } finally {
    await propietarioSur.dispose();
  }
}

for (const viewport of [
  { width: 1440, height: 900 },
  { width: 390, height: 844 },
]) {
  test(`lista de clientes, búsqueda, ficha, historial, edición de teléfono y 404 ajeno (${viewport.width} px)`, async ({
    page,
  }) => {
    await page.setViewportSize(viewport);
    const idFichaSur = await asegurarFichaEnSur();

    await entrarComo(page, 'multirol@ejemplo.test');
    await page.goto('/n/barberturno/clientes');

    await expect(page.getByRole('heading', { name: 'Clientes', exact: true })).toBeVisible();
    await expect(page.getByRole('link', { name: 'Ver ficha de Luis', exact: true })).toBeVisible();
    await expect(page.getByRole('link', { name: 'Ver ficha de Ana', exact: true })).toBeVisible();
    expect(
      await page.evaluate(
        () => document.documentElement.scrollWidth <= document.documentElement.clientWidth,
      ),
    ).toBe(true);

    const campoBusqueda = page.getByLabel('Buscar por nombre o teléfono', { exact: true });
    await campoBusqueda.fill('Luis');
    // El reloj fijo del fixture (setFixedTime) congela Date.now y debounceTime no vence en el E2E;
    // la búsqueda automática a los 300 ms la cubren las unitarias. Aquí se envía con Intro.
    await campoBusqueda.press('Enter');
    await expect(page).toHaveURL(/q=Luis/);
    await expect(page.getByRole('link', { name: 'Ver ficha de Luis', exact: true })).toBeVisible();
    await expect(page.getByRole('link', { name: 'Ver ficha de Ana', exact: true })).toHaveCount(0);

    await page.getByRole('link', { name: 'Ver ficha de Luis', exact: true }).click();
    await expect(page).toHaveURL(/\/n\/barberturno\/clientes\/\d+$/);
    await expect(page.getByRole('heading', { name: 'Luis', exact: true })).toBeVisible();

    const resumenCitas = page.getByRole('region', {
      name: 'Resumen de citas del cliente',
      exact: true,
    });
    await expect(resumenCitas).toContainText('Citas');
    await expect(resumenCitas).toContainText('Completadas');
    await expect(resumenCitas).toContainText('Inasistencias');
    await expect(resumenCitas).toContainText('Canceladas');

    const historial = page.getByRole('region', { name: 'Historial de citas', exact: true });
    await expect(historial).toBeVisible();
    await expect(historial).toContainText('Barba');
    await expect(historial).toContainText('Carlos');

    const nuevoTelefono = viewport.width === 1440 ? '999888777' : '999888666';
    const telefonoFormateado = viewport.width === 1440 ? '999 888 777' : '999 888 666';
    await page.getByRole('button', { name: 'Editar', exact: true }).click();
    const dialogo = page.getByRole('dialog');
    await expect(
      dialogo.getByRole('heading', { name: 'Editar cliente', exact: true }),
    ).toBeVisible();
    await dialogo.getByLabel('Teléfono', { exact: true }).fill(nuevoTelefono);
    await dialogo.getByRole('button', { name: 'Guardar', exact: true }).click();
    await expect(dialogo).toHaveCount(0);

    const enlaceTel = page.locator('a.telefono');
    await expect(enlaceTel).toHaveAttribute('href', `tel:${nuevoTelefono}`);
    await expect(enlaceTel).toContainText(telefonoFormateado);
    expect(
      await page.evaluate(
        () => document.documentElement.scrollWidth <= document.documentElement.clientWidth,
      ),
    ).toBe(true);

    await page.goto(`/n/barberturno/clientes/${idFichaSur}`);
    await expect(
      page.getByRole('heading', { name: 'Cliente no encontrado', exact: true }),
    ).toBeVisible();
    await expect(page.getByRole('link', { name: 'Volver a Clientes', exact: true })).toBeVisible();
    expect(
      await page.evaluate(
        () => document.documentElement.scrollWidth <= document.documentElement.clientWidth,
      ),
    ).toBe(true);
  });
}
