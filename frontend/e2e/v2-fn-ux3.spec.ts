import type { APIRequestContext, Page } from '@playwright/test';
import AxeBuilder from '@axe-core/playwright';
import { test, expect, sesionApi } from './fixture';
import type { ConfiguracionNegocioDto } from '../src/app/core/modelos/gestion';
import type { ReservaDto } from '../src/app/core/modelos/reservas';
import type { ClienteDto } from '../src/app/core/modelos/clientes';

async function entrar(page: Page, correo: string) {
  const api = await sesionApi(correo);
  try {
    await page.context().clearCookies();
    await page.context().addCookies((await api.storageState()).cookies);
  } finally {
    await api.dispose();
  }
}
async function put(api: APIRequestContext, ruta: string, data: unknown) {
  const token = (await api.storageState()).cookies.find((c) => c.name === 'XSRF-TOKEN')!.value;
  const r = await api.put(ruta, { data, headers: { 'X-XSRF-TOKEN': decodeURIComponent(token) } });
  expect(r.status()).toBe(200);
}
async function accesible(page: Page) {
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
  expect((await new AxeBuilder({ page }).analyze()).violations).toEqual([]);
}

/** La prueba de bandeja convierte multirol en encargado; se descubre un propietario activo real. */
async function cuentaPropietario(): Promise<string> {
  const gestor = await sesionApi('multirol@ejemplo.test');
  try {
    const respuesta = await gestor.get('/api/n/barberturno/equipo');
    expect(respuesta.status()).toBe(200);
    const equipo = (await respuesta.json()) as {
      rol: string;
      estado: string;
      correo: string | null;
    }[];
    const propietario = equipo.find(
      (fila) => fila.rol === 'PROPIETARIO' && fila.estado === 'ACTIVA' && fila.correo,
    );
    expect(propietario).toBeTruthy();
    return propietario!.correo!;
  } finally {
    await gestor.dispose();
  }
}

for (const escenario of [
  { rol: 'dueño', cuenta: null, ruta: 'inicio' },
  { rol: 'cliente', cuenta: 'luis@ejemplo.test', ruta: 'mis-citas' },
]) {
  test(`V2-UX3: ayuda del ${escenario.rol} abre en línea y Escape devuelve el foco`, async ({
    page,
  }) => {
    await entrar(page, escenario.cuenta ?? (await cuentaPropietario()));
    await page.goto('/n/barberturno/' + escenario.ruta);
    const boton = page.getByRole('button', { name: 'Ayuda', exact: true });
    await expect(boton).toHaveAttribute('aria-expanded', 'false');
    await boton.click();
    const panel = page.getByRole('region', { name: 'Cómo usar esta pantalla', exact: true });
    await expect(panel).toBeVisible();
    await expect(boton).toHaveAttribute('aria-controls', (await panel.getAttribute('id'))!);
    expect((await boton.boundingBox())!.height).toBeGreaterThanOrEqual(44);
    await accesible(page);
    await panel.getByRole('link').focus();
    await page.keyboard.press('Escape');
    await expect(panel).toBeHidden();
    await expect(boton).toHaveAttribute('aria-expanded', 'false');
    await expect(boton).toBeFocused();
  });
}

test('V2-UX3: propietario configura contacto y nota; visitante contacta, barbero lee y cliente no la recibe', async ({
  page,
}) => {
  const cuenta = await cuentaPropietario();
  const propietario = await sesionApi(cuenta);
  const respuestaConfiguracion = await propietario.get('/api/n/barberturno/configuracion');
  expect(respuestaConfiguracion.status()).toBe(200);
  const configuracion = (await respuestaConfiguracion.json()) as ConfiguracionNegocioDto;
  const agenda = (await (
    await propietario.get(
      '/api/n/barberturno/reservas?desde=2026-09-01&hasta=2026-10-28&tamano=100',
    )
  ).json()) as { contenido: ReservaDto[] };
  const cita = agenda.contenido.find(
    (r) => r.cliente.nombre === 'Luis' && r.barbero.nombre === 'Carlos',
  )!;
  expect(cita).toBeTruthy();
  const ficha = (await (
    await propietario.get(`/api/n/barberturno/clientes/${cita.cliente.fichaId}`)
  ).json()) as ClienteDto;
  try {
    await entrar(page, cuenta);
    await page.goto('/n/barberturno/configuracion');
    await page.getByLabel('WhatsApp público (opcional)', { exact: true }).fill('999111222');
    await page.getByRole('button', { name: 'Guardar configuración', exact: true }).click();
    await expect(page.locator('main').getByRole('status')).toContainText('Configuración guardada');
    await accesible(page);

    await page.context().clearCookies();
    await page.goto('/n/barberturno/reservar');
    const enlace = page.getByRole('link', {
      name: 'Escribir por WhatsApp (se abre en otra pestaña)',
      exact: true,
    });
    await expect(enlace).toHaveAttribute(
      'href',
      'https://wa.me/51999111222?text=' + encodeURIComponent(`Hola, ${configuracion.nombre}. `),
    );
    await expect(enlace).toHaveAttribute('rel', 'noopener noreferrer');
    await accesible(page);

    await entrar(page, cuenta);
    await page.goto(`/n/barberturno/clientes/${ficha.id}`);
    const nota = page.getByRole('region', { name: 'Nota para el equipo', exact: true });
    await expect(nota).toContainText(
      `Solo la ve el equipo de ${configuracion.nombre}. Anote preferencias de servicio; no registre datos de salud ni otros datos sensibles.`,
    );
    await nota
      .getByRole('textbox', { name: 'Nota para el equipo', exact: true })
      .fill('Prefiere corte con tijera (prueba ficticia UX3)');
    await nota.getByRole('button', { name: 'Guardar nota', exact: true }).click();
    await expect(nota.locator('textarea')).toHaveValue(
      'Prefiere corte con tijera (prueba ficticia UX3)',
    );
    await expect(nota.locator('[aria-busy=true]')).toHaveCount(0);
    await expect(nota.getByRole('status')).toContainText('Nota guardada');
    await accesible(page);

    await entrar(page, 'carlos@ejemplo.test');
    await page.goto('/n/barberturno/agenda');
    const fecha = new Intl.DateTimeFormat('sv-SE', { timeZone: 'America/Lima' }).format(
      new Date(cita.inicio),
    );
    await page.getByLabel('Fecha de Lima', { exact: true }).fill(fecha);
    await page.getByLabel('Fecha de Lima', { exact: true }).press('Tab');
    await page.locator(`[data-codigo="${cita.codigo}"]`).filter({ visible: true }).first().click();
    const detalle = page.locator('[data-detalle-cita]');
    await expect(
      detalle.getByRole('textbox', { name: 'Nota para el equipo', exact: true }),
    ).toHaveValue('Prefiere corte con tijera (prueba ficticia UX3)');
    await accesible(page);

    await entrar(page, 'luis@ejemplo.test');
    const r = await page.request.get(`/api/n/barberturno/reservas/${cita.id}`);
    expect(r.status()).toBe(200);
    expect(await r.text()).not.toMatch(
      /notaEquipo|notaActualizadaEn|puedeAnotar|prueba ficticia UX3/,
    );
    await page.goto('/n/barberturno/mis-citas');
    await expect(page.locator('app-nota-equipo')).toHaveCount(0);
    await expect(page.getByText('Prefiere corte con tijera (prueba ficticia UX3)')).toHaveCount(0);
    await expect(
      page
        .getByRole('link', { name: 'Escribir por WhatsApp (se abre en otra pestaña)', exact: true })
        .first(),
    ).toHaveAttribute('href', /^https:\/\/wa.me\/51999111222\?text=/);
  } finally {
    await put(propietario, '/api/n/barberturno/configuracion', configuracion);
    await put(propietario, `/api/n/barberturno/clientes/${ficha.id}/nota`, {
      texto: ficha.notaEquipo ?? '',
    });
    await propietario.dispose();
  }
});
