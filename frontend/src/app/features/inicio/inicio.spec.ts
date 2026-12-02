import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RolPersonal } from '../../core/modelos/negocios';
import { NegocioActual } from '../../core/negocio/negocio-actual';
import { prepararNegocio, usuarioNegocio } from '../../core/negocio/negocio-prueba';
import { ReservaDto } from '../../core/modelos/reservas';
import { fechaHoyLima } from '../../core/tiempo/instante-lima';
import { RESERVA_PRUEBA } from '../../shared/reserva-prueba';
import { Inicio } from './inicio';
import { TituloPagina } from '../../shared/titulo-pagina';

describe('Inicio del panel de administración', () => {
  let http: HttpTestingController;
  const hoy = fechaHoyLima();

  function asignarRolNegocio(rolNegocio: RolPersonal | null) {
    const negocio = TestBed.inject(NegocioActual);
    negocio.actualizarSesion({ ...negocio.usuario()!, rolNegocio });
  }

  const citaPendiente: ReservaDto = {
    ...RESERVA_PRUEBA,
    id: 201,
    codigo: 'BT-201',
    cliente: { id: 10, fichaId: 10, nombre: 'Juan Pérez', telefono: '987654321' },
    servicio: { id: 1, nombre: 'Corte clásico' },
    barbero: { id: 3, nombre: 'Carlos Barbero' },
    inicio: `${hoy}T10:00:00-05:00`,
    fin: `${hoy}T10:30:00-05:00`,
    estado: 'PENDIENTE',
  };

  const citaCompletada: ReservaDto = {
    ...RESERVA_PRUEBA,
    id: 202,
    codigo: 'BT-202',
    cliente: { id: 11, fichaId: 11, nombre: 'Pedro Gómez', telefono: null },
    servicio: { id: 2, nombre: 'Barba completa' },
    barbero: { id: 3, nombre: 'Carlos Barbero' },
    inicio: `${hoy}T11:00:00-05:00`,
    fin: `${hoy}T11:30:00-05:00`,
    estado: 'COMPLETADA',
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [Inicio],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    prepararNegocio('ADMIN');
  });

  afterEach(() => {
    http.verify();
  });

  it('calcula los conteos y muestra la lista de lo que sigue con citas pendientes y completadas', () => {
    const fixture = TestBed.createComponent(Inicio);
    fixture.detectChanges();

    const peticionAgenda = http.expectOne(
      (r) =>
        r.url === '/api/n/prueba/reservas' &&
        r.params.get('desde') === hoy &&
        r.params.get('hasta') === hoy,
    );
    peticionAgenda.flush({
      contenido: [citaPendiente, citaCompletada],
      pagina: 0,
      totalPaginas: 1,
    });

    const peticionServicios = http.expectOne((r) => r.url === '/api/n/prueba/servicios');
    peticionServicios.flush([
      { id: 1, nombre: 'Corte clásico', activo: true, duracionMin: 30, precio: 30 },
    ]);

    fixture.detectChanges();

    const nativo = fixture.nativeElement as HTMLElement;

    // Título de frase
    expect(nativo.querySelector('h1')?.textContent).toContain('2 citas hoy, 1 por confirmar');
    expect(TestBed.inject(TituloPagina).texto()).toBe('Inicio');
    // La frase del día sigue visible en celular: la cabecera no la reduce al título de la barra.
    expect(nativo.querySelector('.titulo-movil')).toBeNull();

    // Cuatro tarjetas de cifras
    const tarjetasKpi = nativo.querySelectorAll('.tarjeta-kpi');
    expect(tarjetasKpi).toHaveLength(4);

    const textoKpis = [...tarjetasKpi].map((t) => ({
      titulo: t.querySelector('.kpi-titulo')?.textContent?.trim(),
      cifra: t.querySelector('.cifra')?.textContent?.trim(),
      detalle: t.querySelector('.kpi-detalle')?.textContent?.trim(),
    }));

    expect(textoKpis).toEqual([
      {
        titulo: 'Citas hoy',
        cifra: '2',
        detalle: 'Todas las registradas para hoy',
      },
      {
        titulo: 'Por confirmar',
        cifra: '1',
        detalle: 'En estado pendiente',
      },
      {
        titulo: 'En atención',
        cifra: '0',
        detalle: 'Atendiéndose en este momento',
      },
      {
        titulo: 'Completadas',
        cifra: '1',
        detalle: 'Atenciones terminadas hoy',
      },
    ]);

    // Requiere atención visible
    const avisoAtencion = nativo.querySelector('.requiere-atencion');
    expect(avisoAtencion).not.toBeNull();
    expect(avisoAtencion?.textContent).toContain('1 cita espera confirmación');
    expect(avisoAtencion?.querySelector('a')?.getAttribute('href')).toBe('/n/prueba/agenda');

    // Lo que sigue: incluye la cita pendiente pero omite la cita completada
    const filasCitas = nativo.querySelectorAll('.fila-cita');
    expect(filasCitas).toHaveLength(1);
    expect(filasCitas[0].textContent).toContain('Juan Pérez');
    expect(filasCitas[0].textContent).toContain('Corte clásico');
    expect(filasCitas[0].textContent).toContain('Carlos Barbero');
    expect(filasCitas[0].textContent).toContain('Pendiente');
    expect(nativo.querySelector('.lista-citas')?.textContent).not.toContain('Pedro Gómez');

    // Barbería con servicios activos: no muestra la tarjeta "Para empezar"
    expect(nativo.querySelector('.tarjeta-para-empezar')).toBeNull();
  });

  it('muestra el estado vacío cuando no hay citas para hoy con acción para nueva cita', () => {
    const fixture = TestBed.createComponent(Inicio);
    fixture.detectChanges();

    const peticionAgenda = http.expectOne((r) => r.url === '/api/n/prueba/reservas');
    peticionAgenda.flush({
      contenido: [],
      pagina: 0,
      totalPaginas: 1,
    });

    const peticionServicios = http.expectOne((r) => r.url === '/api/n/prueba/servicios');
    peticionServicios.flush([
      { id: 1, nombre: 'Corte', activo: true, duracionMin: 30, precio: 25 },
    ]);

    fixture.detectChanges();

    const nativo = fixture.nativeElement as HTMLElement;

    expect(nativo.querySelector('h1')?.textContent).toContain('0 citas hoy, 0 por confirmar');
    expect(nativo.querySelector('.requiere-atencion')).toBeNull();
    expect(nativo.querySelector('.columnas-inferiores')?.classList.contains('sin-pendientes')).toBe(
      true,
    );

    // Estado vacío visible
    const estadoVacio = nativo.querySelector('.lo-que-sigue app-estado-contenido');
    expect(estadoVacio?.textContent).toContain('No hay citas para hoy.');
    const enlaceNuevaCita = estadoVacio?.querySelector('a');
    expect(enlaceNuevaCita?.textContent).toContain('Nueva cita');
    expect(enlaceNuevaCita?.getAttribute('href')).toBe('/n/prueba/reservar');
  });

  it('muestra el estado de error y permite reintentar la carga', () => {
    const fixture = TestBed.createComponent(Inicio);
    fixture.detectChanges();

    const peticionAgenda = http.expectOne((r) => r.url === '/api/n/prueba/reservas');
    peticionAgenda.flush(
      { mensaje: 'Error al consultar la agenda del servidor.' },
      { status: 500, statusText: 'Server Error' },
    );

    const peticionServicios = http.expectOne((r) => r.url === '/api/n/prueba/servicios');
    peticionServicios.flush([]);

    fixture.detectChanges();

    const nativo = fixture.nativeElement as HTMLElement;
    const estadoError = nativo.querySelector('app-estado-contenido[tipo="error"]');
    expect(estadoError).not.toBeNull();
    expect(estadoError?.textContent).toContain('Error al consultar la agenda del servidor.');

    const botonReintentar = estadoError?.querySelector('button') as HTMLButtonElement;
    expect(botonReintentar).not.toBeNull();
    expect(botonReintentar.textContent).toContain('Reintentar');

    botonReintentar.click();
    fixture.detectChanges();

    const reintentoAgenda = http.expectOne((r) => r.url === '/api/n/prueba/reservas');
    reintentoAgenda.flush({
      contenido: [citaPendiente],
      pagina: 0,
      totalPaginas: 1,
    });

    fixture.detectChanges();

    expect(nativo.querySelector('app-estado-contenido[tipo="error"]')).toBeNull();
    expect(nativo.querySelector('h1')?.textContent).toContain('1 cita hoy, 1 por confirmar');
  });

  it('muestra la tarjeta Para empezar con tres pasos enlazados en una barbería sin servicios activos', () => {
    const fixture = TestBed.createComponent(Inicio);
    fixture.detectChanges();

    http
      .expectOne((r) => r.url === '/api/n/prueba/reservas')
      .flush({
        contenido: [],
        pagina: 0,
        totalPaginas: 1,
      });

    // Sin servicios activos
    http.expectOne((r) => r.url === '/api/n/prueba/servicios').flush([]);

    fixture.detectChanges();

    const nativo = fixture.nativeElement as HTMLElement;
    const tarjetaEmpezar = nativo.querySelector('.tarjeta-para-empezar');
    expect(tarjetaEmpezar).not.toBeNull();
    expect(tarjetaEmpezar?.querySelector('h2')?.textContent).toBe('Para empezar');

    const enlaces = tarjetaEmpezar?.querySelectorAll('a');
    // V2-CIERRE: los horarios exigen un barbero activo, así que los barberos van antes.
    expect(enlaces).toHaveLength(4);
    expect(enlaces?.[0].textContent).toContain('1. Crear servicios');
    expect(enlaces?.[0].getAttribute('href')).toBe('/n/prueba/admin/servicios');

    expect(enlaces?.[1].textContent).toContain('2. Agregar barberos');
    expect(enlaces?.[1].getAttribute('href')).toBe('/n/prueba/admin/barberos');

    expect(enlaces?.[2].textContent).toContain('3. Definir horarios');
    expect(enlaces?.[2].getAttribute('href')).toBe('/n/prueba/admin/horarios');

    expect(enlaces?.[3].textContent).toContain('4. Compartir su página');
    expect(enlaces?.[3].getAttribute('href')).toBe('/n/prueba/reservar');
  });

  it('no bloquea la pantalla si la consulta de servicios falla', () => {
    const fixture = TestBed.createComponent(Inicio);
    fixture.detectChanges();

    http
      .expectOne((r) => r.url === '/api/n/prueba/reservas')
      .flush({
        contenido: [citaPendiente],
        pagina: 0,
        totalPaginas: 1,
      });

    http
      .expectOne((r) => r.url === '/api/n/prueba/servicios')
      .flush({ mensaje: 'Fallo al listar servicios' }, { status: 500, statusText: 'Error' });

    fixture.detectChanges();

    const nativo = fixture.nativeElement as HTMLElement;
    expect(nativo.querySelector('.tarjeta-para-empezar')).toBeNull();
    expect(nativo.querySelector('h1')?.textContent).toContain('1 cita hoy, 1 por confirmar');
    expect(nativo.querySelector('app-estado-contenido[tipo="error"]')).toBeNull();
  });

  it('muestra Su página de reservas con el slug, copia al portapapeles y anuncia éxito o fallo', async () => {
    asignarRolNegocio('PROPIETARIO');
    const escribir = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(globalThis.navigator, 'clipboard', {
      value: { writeText: escribir },
      configurable: true,
    });

    const fixture = TestBed.createComponent(Inicio);
    fixture.detectChanges();

    http
      .expectOne((r) => r.url === '/api/n/prueba/reservas')
      .flush({
        contenido: [],
        pagina: 0,
        totalPaginas: 1,
      });
    http.expectOne((r) => r.url === '/api/n/prueba/servicios').flush([]);
    fixture.detectChanges();

    const nativo = fixture.nativeElement as HTMLElement;
    const bloquePagina = nativo.querySelector('.pagina-reservas');
    expect(bloquePagina).not.toBeNull();

    const enlaceEsperado = `${globalThis.location.origin}/n/prueba`;
    expect(bloquePagina?.querySelector('[data-enlace-publico]')?.textContent?.trim()).toBe(
      enlaceEsperado,
    );

    const enlaceAbrir = bloquePagina?.querySelector('a');
    expect(enlaceAbrir?.textContent?.trim()).toBe('Abrir página');
    expect(enlaceAbrir?.getAttribute('href')).toBe('/n/prueba/reservar');

    const botonCopiar = bloquePagina?.querySelector('button') as HTMLButtonElement;
    expect(botonCopiar.textContent?.trim()).toBe('Copiar enlace');
    botonCopiar.click();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(escribir).toHaveBeenCalledWith(enlaceEsperado);
    expect(bloquePagina?.querySelector('[role="status"]')?.textContent?.trim()).toBe(
      'Enlace copiado.',
    );

    escribir.mockRejectedValueOnce(new Error('Sin permiso'));
    botonCopiar.click();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(bloquePagina?.querySelector('[role="status"]')?.textContent?.trim()).toBe(
      'No se pudo copiar. Seleccione y copie el enlace manualmente.',
    );
  });

  it('adapta los accesos rápidos y Su página de reservas según los permisos del rol', () => {
    asignarRolNegocio('PROPIETARIO');
    const fixture = TestBed.createComponent(Inicio);
    fixture.detectChanges();

    http
      .expectOne((r) => r.url === '/api/n/prueba/reservas')
      .flush({
        contenido: [],
        pagina: 0,
        totalPaginas: 1,
      });
    http.expectOne((r) => r.url === '/api/n/prueba/servicios').flush([]);
    fixture.detectChanges();

    const nativo = fixture.nativeElement as HTMLElement;
    const titulosAcceso = () =>
      [...nativo.querySelectorAll('.accesos-rapidos .acceso-titulo')].map((el) =>
        el.textContent?.trim(),
      );

    expect(nativo.querySelector('.pagina-reservas')).not.toBeNull();
    expect(titulosAcceso()).toEqual([
      'Servicios',
      'Barberos',
      'Horarios',
      'Clientes',
      'Reportes',
      'Primeros pasos',
    ]);

    // Un ADMIN sin rolNegocio de propietario/encargado solo ve las secciones generales de ADMIN
    asignarRolNegocio(null);
    fixture.detectChanges();
    expect(nativo.querySelector('.pagina-reservas')).toBeNull();
    expect(titulosAcceso()).toEqual(['Servicios', 'Barberos', 'Horarios', 'Reportes']);

    // Un rol sin permiso de administración (BARBERO) no ve ni página de reservas ni accesos rápidos
    TestBed.inject(NegocioActual).actualizarSesion(usuarioNegocio('BARBERO'));
    fixture.detectChanges();
    expect(nativo.querySelector('.pagina-reservas')).toBeNull();
    expect(nativo.querySelector('.accesos-rapidos')).toBeNull();
  });
});
