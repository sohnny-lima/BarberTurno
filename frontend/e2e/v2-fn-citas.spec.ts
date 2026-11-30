import { test, expect, sesionApi, escribir } from './fixture';

interface UsuarioDemo {
  id: number;
  nombre: string;
  correo: string;
}

interface BarberoDemo {
  id: number;
  activo: boolean;
}

interface ServicioDemo {
  id: number;
  activo: boolean;
}

interface FranjaDemo {
  inicio: string;
  barberoIds: number[];
}

async function prepararCitaDemo() {
  const api = await sesionApi('multirol@ejemplo.test');
  try {
    const usuariosRespuesta = await api.get('/api/n/barberturno/usuarios?rol=CLIENTE&tamano=100');
    const usuarios = (await usuariosRespuesta.json()) as { contenido: UsuarioDemo[] };
    const cliente = usuarios.contenido.find((usuario) => usuario.correo === 'ana@ejemplo.test');
    if (!cliente) throw new Error('No se encontró la ficha demo de Ana.');

    const servicios = (await (
      await api.get('/api/n/barberturno/servicios')
    ).json()) as ServicioDemo[];
    const servicio = servicios.find((item) => item.activo);
    if (!servicio) throw new Error('No hay servicios demo activos.');

    const barberos = (await (await api.get('/api/n/barberturno/barberos')).json()) as BarberoDemo[];
    if (!barberos.some((barbero) => barbero.activo))
      throw new Error('No hay barberos demo activos.');

    for (const fecha of ['2026-09-29', '2026-09-30', '2026-10-01', '2026-10-02']) {
      const disponibilidad = await api.get('/api/n/barberturno/disponibilidad', {
        params: { servicioId: servicio.id, fecha },
      });
      const franjas = (await disponibilidad.json()) as { franjas: FranjaDemo[] };
      for (const franja of franjas.franjas) {
        const barberoId = franja.barberoIds.find((id) =>
          barberos.some((barbero) => barbero.id === id && barbero.activo),
        );
        if (!barberoId) continue;
        const creada = await escribir(api, '/api/n/barberturno/reservas', {
          clienteId: cliente.id,
          barberoId,
          servicioId: servicio.id,
          inicio: franja.inicio,
        });
        const reserva = (await creada.json()) as {
          codigo: string;
          estado: 'PENDIENTE' | 'CONFIRMADA';
          cliente: { nombre: string };
        };
        return { codigo: reserva.codigo, estado: reserva.estado, nombre: reserva.cliente.nombre };
      }
    }
    throw new Error('No se encontró una franja demo para preparar la prueba de Citas.');
  } finally {
    await api.dispose();
  }
}

test('ADMIN busca una cita demo, filtra el estado y la cancela desde el detalle', async ({
  page,
}, testInfo) => {
  if (testInfo.project.name.includes('-360')) {
    await page.setViewportSize({ width: 390, height: 844 });
  }
  const cita = await prepararCitaDemo();

  await page.goto('/ingresar');
  await page.getByLabel('Correo', { exact: true }).fill('multirol@ejemplo.test');
  await page.getByLabel('Contraseña', { exact: true }).fill(process.env['BT_DEMO_PASSWORD']!);
  await page.getByRole('button', { name: 'Ingresar', exact: true }).click();
  await expect(page).not.toHaveURL(/\/ingresar(?:\?|$)/);
  if (/\/negocios(?:\?|$)/.test(page.url())) {
    await page.getByRole('button', { name: 'Entrar en BarberTurno', exact: true }).click();
  }
  await page.goto('/n/barberturno/citas');
  await expect(page.getByRole('heading', { name: 'Citas', exact: true })).toBeVisible();
  if (testInfo.project.name.includes('-360')) {
    await page.getByRole('button', { name: 'Mostrar filtros', exact: true }).click();
  }

  const busqueda = page.getByLabel('Buscar por cliente, teléfono o código', { exact: true });
  await busqueda.fill(cita.nombre);
  const respuestaBusqueda = page.waitForResponse(
    (respuesta) =>
      respuesta.url().includes('/api/n/barberturno/reservas') &&
      new URL(respuesta.url()).searchParams.get('q') === cita.nombre,
  );
  await respuestaBusqueda;
  const estado = cita.estado === 'PENDIENTE' ? 'Pendiente' : 'Confirmada';
  await page.getByRole('combobox', { name: 'Filtrar por estado', exact: true }).click();
  await page.getByRole('option', { name: estado, exact: true }).click();
  const fila = page.getByRole('button', {
    name: `Abrir cita ${cita.codigo}, ${cita.nombre}`,
    exact: true,
  });
  await expect(fila).toBeVisible();
  await fila.click();
  const detalle = page.getByRole('region', {
    name: `Detalle de la cita ${cita.codigo}`,
    exact: true,
  });
  await expect(detalle).toBeVisible();
  await detalle
    .getByRole('button', { name: `Más acciones para ${cita.codigo}`, exact: true })
    .click();
  await page.getByRole('menuitem', { name: 'Cancelar', exact: true }).click();
  const dialogo = page.getByRole('dialog', { name: `Cancelar ${cita.codigo}` });
  await dialogo.getByLabel('Motivo obligatorio').fill('Prueba de interfaz');
  await dialogo.getByRole('button', { name: 'Cancelar cita', exact: true }).click();
  await expect(dialogo).toHaveCount(0);
  await expect(page.getByText('La cita fue actualizada.')).toBeVisible();

  await page.getByRole('combobox', { name: 'Filtrar por estado', exact: true }).click();
  await page.getByRole('option', { name: 'Todos', exact: true }).click();
  await expect(
    page.getByRole('button', {
      name: `Abrir cita ${cita.codigo}, ${cita.nombre}`,
      exact: true,
    }),
  ).toBeVisible();
  // Cambiar un filtro cierra el detalle (por diseño): se vuelve a abrir para ver el estado nuevo.
  await page
    .getByRole('button', { name: `Abrir cita ${cita.codigo}, ${cita.nombre}`, exact: true })
    .click();
  await expect(page.locator('[data-detalle-cita] app-estado-reserva-chip')).toContainText(
    'Cancelada',
  );
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= document.documentElement.clientWidth,
    ),
  ).toBe(true);
});
