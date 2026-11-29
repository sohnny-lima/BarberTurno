import { readFile, readdir, stat } from 'node:fs/promises';
import { resolve } from 'node:path';
import { test, expect } from './fixture';

async function esperarTokenNuevo(directorio: string, anteriores: Set<string>) {
  const limite = Date.now() + 10_000;
  while (Date.now() < limite) {
    const archivos = (await readdir(directorio)).filter(
      (archivo) => archivo.endsWith('.txt') && !anteriores.has(archivo),
    );
    const ordenados = await Promise.all(
      archivos.map(async (archivo) => ({
        archivo,
        fecha: (await stat(resolve(directorio, archivo))).mtimeMs,
      })),
    );
    ordenados.sort((a, b) => b.fecha - a.fecha);
    for (const { archivo } of ordenados) {
      const contenido = await readFile(resolve(directorio, archivo), 'utf8');
      const token = /#([A-Za-z0-9_-]{43})/.exec(contenido)?.[1];
      if (token) return token;
    }
    await new Promise((continuar) => setTimeout(continuar, 100));
  }
  throw new Error('No apareció un mensaje nuevo en el buzón E2E.');
}

test('solicitar, restablecer, ingresar y rechazar el enlace usado', async ({ page }) => {
  const directorio = process.env['BT_CORREO_BUZON'];
  if (!directorio) throw new Error('La fixture debe propagar BT_CORREO_BUZON al proceso E2E.');
  const antes = new Set((await readdir(directorio)).filter((archivo) => archivo.endsWith('.txt')));

  await page.goto('/recuperar');
  await page.getByLabel('Correo').fill('cliente@ejemplo.test');
  await page.getByRole('button', { name: 'Enviar enlace' }).click();
  const mensajeNeutral =
    'Si ese correo tiene una cuenta, le enviamos un enlace para crear una contraseña nueva. Revise también el correo no deseado. El enlace vence en 30 minutos.';
  await expect(page.locator('main').getByRole('status')).toContainText(mensajeNeutral);

  const token = await esperarTokenNuevo(directorio, antes);
  await page.goto(`/restablecer#${token}`);
  await expect(page).toHaveURL(/\/restablecer$/);
  await expect(page.getByLabel('Nueva contraseña')).toBeVisible();
  await page.getByLabel('Nueva contraseña').fill('AccesoNuevo123');
  await page.getByLabel('Repetir contraseña').fill('AccesoNuevo123');
  await page.getByRole('button', { name: 'Guardar contraseña' }).click();
  await expect(page.locator('main').getByRole('status')).toContainText(
    'Su contraseña se cambió. Ingrese con la nueva.',
  );

  await page.goto('/ingresar');
  await page.getByLabel('Correo').fill('cliente@ejemplo.test');
  await page.getByLabel('Contraseña').fill('AccesoNuevo123');
  await page.getByRole('button', { name: 'Ingresar' }).click();
  await expect(page).not.toHaveURL(/\/ingresar$/);

  await page.goto(`/restablecer#${token}`);
  await expect(page.getByRole('alert')).toContainText('Este enlace ya no sirve. Pida uno nuevo.');

  await page.goto('/recuperar');
  await page.getByLabel('Correo').fill('ausente@ejemplo.test');
  await page.getByRole('button', { name: 'Enviar enlace' }).click();
  await expect(page.locator('main').getByRole('status')).toContainText(mensajeNeutral);
});
