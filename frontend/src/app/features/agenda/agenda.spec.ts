import { NegocioActual } from '../../core/negocio/negocio-actual';
import { prepararNegocio, usuarioNegocio } from '../../core/negocio/negocio-prueba';
import { provideHttpClient } from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { registerLocaleData } from '@angular/common';
import localeEsPe from '@angular/common/locales/es-PE';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { sumarDias } from '../../core/tiempo/semana-lima';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { BreakpointObserver } from '@angular/cdk/layout';
import { BehaviorSubject, map, Subject } from 'rxjs';
import { TituloPagina } from '../../shared/titulo-pagina';
import { SesionService } from '../../core/auth/sesion-service';
import { EstadoTransicion } from '../../core/modelos/reservas';
import { AvisosService } from '../../core/notificaciones/avisos-service';
import { fechaHoyLima } from '../../core/tiempo/instante-lima';
import { RESERVA_PRUEBA } from '../../shared/reserva-prueba';
import { Agenda } from './agenda';
import { AuditoriaDialogo } from './auditoria-dialogo';
import { CancelarDialogo } from '../mis-citas/cancelar-dialogo';
import { ReprogramarDialogo } from './reprogramar-dialogo';
import { ResultadoAgenda, TransicionDialogo } from './transicion-dialogo';

registerLocaleData(localeEsPe);

describe('Agenda operativa', () => {
  let http: HttpTestingController;
  const rol = signal<'ADMIN' | 'BARBERO'>('ADMIN');
  const actualizar = vi.fn();
  const snackbar = { open: vi.fn() };
  let resultado: Subject<ResultadoAgenda | undefined>;
  const open = vi.fn();
  let ancho: BehaviorSubject<number>;
  beforeEach(() => {
    ancho = new BehaviorSubject(360);
    rol.set('ADMIN');
    actualizar.mockClear();
    snackbar.open.mockClear();
    resultado = new Subject();
    open.mockReset();
    open.mockReturnValue({ afterClosed: () => resultado });
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: SesionService, useValue: { rol, usuario: signal({ barberoId: 3 }) } },
        { provide: AvisosService, useValue: { actualizar } },
        { provide: MatDialog, useValue: { open } },
        { provide: MatSnackBar, useValue: snackbar },
        {
          provide: BreakpointObserver,
          useValue: {
            observe: vi.fn((consulta: string) =>
              ancho.pipe(
                map((valor) => ({
                  // Interpreta la consulta real: (min-width: N) o (max-width: N).
                  matches: consulta.startsWith('(min-width')
                    ? valor >= parseFloat(consulta.slice(12))
                    : valor <= parseFloat(consulta.slice(12)),
                })),
              ),
            ),
          },
        },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    prepararNegocio();
  });
  afterEach(() => {
    http
      .match('/api/n/prueba/whatsapp/vinculo-profesional')
      .forEach((r) => r.flush({ vinculado: false, vinculadoEn: null }));
    http
      .match((r) => r.url.endsWith('/jornadas'))
      .filter((r) => !r.cancelled)
      .forEach((r) => r.flush([]));
    http
      .match((r) => r.url.includes('/bloqueos'))
      .filter((r) => !r.cancelled)
      .forEach((r) => r.flush([]));
    http.verify();
  });
  function crear() {
    TestBed.inject(NegocioActual).actualizarSesion(usuarioNegocio(rol()));
    const fixture = TestBed.createComponent(Agenda);
    if (rol() === 'ADMIN')
      http
        .expectOne('/api/n/prueba/barberos?incluirInactivos=true')
        .flush([{ id: 3, nombre: 'Profesional ficticio', activo: true }]);
    const inicial = http.expectOne((r) => r.url === '/api/n/prueba/reservas');
    expect(inicial.request.params.get('desde')).toBe(fechaHoyLima());
    expect(inicial.request.params.get('hasta')).toBe(fechaHoyLima());
    expect(inicial.request.params.get('tamano')).toBe('100');
    expect(inicial.request.params.has('barberoId')).toBe(false);
    inicial.flush({ contenido: [], pagina: 0, totalPaginas: 1 });
    return fixture;
  }
  function abrirDetalle(fixture: ComponentFixture<Agenda>) {
    fixture.detectChanges();
    const cita = fixture.nativeElement.querySelector('[data-codigo]') as HTMLButtonElement;
    expect(cita).not.toBeNull();
    cita.click();
    fixture.detectChanges();
    return fixture.nativeElement.querySelector('[data-detalle-cita]') as HTMLElement;
  }
  it('detalle presenta y guarda la nota autorizada con privacidad sin cambiar la reserva', () => {
    const f = crear();
    const cita = {
      ...RESERVA_PRUEBA,
      cliente: { ...RESERVA_PRUEBA.cliente, puedeAnotar: true, notaEquipo: 'Prefiere tijera' },
    };
    f.componentInstance.filas.set([cita]);
    f.componentInstance.detalle.set(cita);
    f.detectChanges();
    const detalle = f.nativeElement.querySelector('[data-detalle-cita]') as HTMLElement;
    expect(detalle.textContent).toContain(
      'Solo la ve el equipo de Barbería ficticia. Anote preferencias de servicio; no registre datos de salud ni otros datos sensibles.',
    );
    const campo = detalle.querySelector('textarea')!;
    campo.value = 'Sin productos';
    campo.dispatchEvent(new Event('input'));
    detalle.querySelector<HTMLButtonElement>('app-nota-equipo button[type=submit]')!.click();
    http
      .expectOne('/api/n/prueba/reservas/' + cita.id + '/nota-cliente')
      .flush({ id: cita.cliente.fichaId, notaEquipo: 'Sin productos', puedeAnotar: true });
    expect(f.componentInstance.detalle()?.cliente.notaEquipo).toBe('Sin productos');
    expect(f.componentInstance.filas()[0].version).toBe(cita.version);
  });
  it.each([
    [800, false],
    [1199, false],
    [1200, true],
    [1440, true],
  ])('a %i px, con el detalle abierto, la agenda deja sitio al panel: %s', (valor, sitio) => {
    ancho.next(valor);
    const fixture = crear();
    fixture.componentInstance.periodo.set({ desde: '2026-10-05', hasta: '2026-10-05' });
    fixture.componentInstance.filas.set([
      { ...RESERVA_PRUEBA, inicio: '2026-10-05T09:30:00-05:00' },
    ]);
    expect(abrirDetalle(fixture)).not.toBeNull();
    expect(fixture.nativeElement.classList.contains('con-detalle')).toBe(sitio);
  });
  it.each([360, 1440])('abre el detalle desde el bloque de cita, ancho=%s', (valor) => {
    ancho.next(valor);
    rol.set('BARBERO');
    const f = crear();
    f.componentInstance.periodo.set({ desde: '2026-10-05', hasta: '2026-10-05' });
    f.componentInstance.filas.set([
      {
        ...RESERVA_PRUEBA,
        inicio: '2026-10-05T09:30:00-05:00',
        servicio: { id: 1, nombre: 'Barba' },
        codigo: 'BT-101',
        cliente: { ...RESERVA_PRUEBA.cliente, telefono: '999000111' },
      },
    ]);
    const detalle = abrirDetalle(f);
    expect(detalle.textContent).toContain('Cita BT-101');
    expect(detalle.textContent).toContain('Barba');
    const enlace = detalle.querySelector<HTMLAnchorElement>('a[href^="tel:"]');
    expect(enlace?.getAttribute('href')).toBe('tel:999000111');
    expect(enlace?.textContent?.trim()).toBe('999 000 111');
  });
  it('destaca la primera transición en el orden existente y cuenta solo las citas cargadas', () => {
    const fixture = crear();
    const agenda = fixture.componentInstance;
    const reserva = {
      ...RESERVA_PRUEBA,
      permisos: {
        reprogramar: false,
        cancelar: false,
        transiciones: ['NO_ASISTIO', 'EN_ATENCION'] as EstadoTransicion[],
      },
    };
    agenda.filas.set([reserva, { ...RESERVA_PRUEBA, id: 102, estado: 'CANCELADA' }]);
    expect(agenda.primeraTransicion(reserva)).toBe('EN_ATENCION');
    expect(
      agenda.primeraTransicion({ ...reserva, permisos: { ...reserva.permisos, transiciones: [] } }),
    ).toBeUndefined();
    expect(agenda.conteos().map((grupo) => [grupo.estado, grupo.total])).toEqual([
      ['CONFIRMADA', 1],
      ['CANCELADA', 1],
    ]);
  });
  it('el BARBERO no tiene selector ni consulta el catálogo, aunque haya un filtro manipulado', () => {
    rol.set('BARBERO');
    const fixture = crear();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-selector-barbero]')).toBeNull();
    http.expectNone((r) => r.url === '/api/n/prueba/barberos');
    fixture.componentInstance.formulario.controls.barberoId.setValue(999);
    fixture.componentInstance.cargar();
    const peticion = http.expectOne((r) => r.url === '/api/n/prueba/reservas');
    expect(peticion.request.params.has('barberoId')).toBe(false);
    peticion.flush({ contenido: [], pagina: 0, totalPaginas: 1 });
  });
  it('ADMIN puede elegir Todos o un barbero', async () => {
    const fixture = crear();
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-selector-barbero]')).not.toBeNull();
    expect(fixture.nativeElement.textContent).toContain('Todos');
    fixture.componentInstance.formulario.controls.barberoId.setValue(3);
    fixture.componentInstance.cargar();
    const peticion = http.expectOne((r) => r.url === '/api/n/prueba/reservas');
    expect(peticion.request.params.get('barberoId')).toBe('3');
    peticion.flush({ contenido: [], pagina: 0, totalPaginas: 1 });
    expect(fixture.componentInstance.todos()).toBe(false);
  });
  it('lee todas las páginas, ordena por instante e id y agrupa en Lima al cruzar el año', () => {
    const fixture = crear();
    fixture.componentInstance.formulario.patchValue({ fecha: '2027-01-01', vista: 'semana' });
    fixture.componentInstance.cargar();
    const pagina0 = http.expectOne((r) => r.url === '/api/n/prueba/reservas');
    expect(pagina0.request.params.get('desde')).toBe('2026-12-28');
    expect(pagina0.request.params.get('hasta')).toBe('2027-01-03');
    const temprana = { ...RESERVA_PRUEBA, id: 1, inicio: '2026-12-31T10:00:00-05:00' };
    const tardia = { ...RESERVA_PRUEBA, id: 2, inicio: '2027-01-01T02:00:00Z' };
    pagina0.flush({ contenido: [tardia], pagina: 0, totalPaginas: 2, totalElementos: 101 });
    const pagina1 = http.expectOne((r) => r.url === '/api/n/prueba/reservas');
    expect(pagina1.request.params.get('pagina')).toBe('1');
    expect(pagina1.request.params.get('tamano')).toBe('100');
    pagina1.flush({ contenido: [temprana], pagina: 1, totalPaginas: 2 });
    expect(fixture.componentInstance.grupos()).toHaveLength(7);
    expect(fixture.componentInstance.grupos()[3].filas.map((r) => r.id)).toEqual([1, 2]);
    expect(fixture.componentInstance.filas().map((r) => r.id)).toEqual([1, 2]);
  });
  it.each([
    ['CONFIRMADA', 'Confirmar'],
    ['EN_ATENCION', 'Iniciar atención'],
    ['COMPLETADA', 'Completar'],
    ['NO_ASISTIO', 'No asistió'],
  ] as [EstadoTransicion, string][])(
    'solo muestra la transición autorizada %s',
    async (estado, nombre) => {
      const fixture = crear();
      fixture.componentInstance.periodo.set({ desde: '2026-10-05', hasta: '2026-10-05' });
      fixture.componentInstance.filas.set([
        {
          ...RESERVA_PRUEBA,
          inicio: '2026-10-05T09:30:00-05:00',
          permisos: { cancelar: false, reprogramar: false, transiciones: [estado] },
        },
      ]);
      const detalle = abrirDetalle(fixture);
      const textos = Array.from(detalle.querySelectorAll('app-agenda-acciones button')).map((b) =>
        (b as HTMLElement).textContent?.trim(),
      );
      expect(textos).toEqual(estado === 'NO_ASISTIO' ? [''] : [nombre, '']);
      detalle.querySelector('.mas')?.dispatchEvent(new MouseEvent('click', { bubbles: true }));
      await fixture.whenStable();
      const menu = Array.from(document.querySelectorAll('[role="menuitem"]')).map((b) =>
        b.textContent?.trim(),
      );
      expect(menu).toEqual(estado === 'NO_ASISTIO' ? [nombre, 'Ver cambios'] : ['Ver cambios']);
    },
  );
  it('BARBERO no ve ni abre cancelar/reprogramar; Ver cambios sigue disponible', async () => {
    rol.set('BARBERO');
    const fixture = crear();
    fixture.componentInstance.periodo.set({ desde: '2026-10-05', hasta: '2026-10-05' });
    fixture.componentInstance.filas.set([
      { ...RESERVA_PRUEBA, inicio: '2026-10-05T09:30:00-05:00' },
    ]);
    const detalle = abrirDetalle(fixture);
    detalle.querySelector('.mas')?.dispatchEvent(new MouseEvent('click', { bubbles: true }));
    await fixture.whenStable();
    const textos = detalle.textContent;
    expect(textos).not.toContain('Reprogramar');
    expect(textos).not.toContain('Cancelar');
    expect(document.querySelector('[role="menu"]')?.textContent).toContain('Ver cambios');
    expect(document.querySelector('[role="menu"]')?.textContent).not.toMatch(
      /Reprogramar|Cancelar/,
    );
    fixture.componentInstance.cancelar(RESERVA_PRUEBA);
    fixture.componentInstance.reprogramar(RESERVA_PRUEBA);
    expect(open).not.toHaveBeenCalled();
  });
  it('ADMIN abre cancelación con motivo obligatorio y reprogramación con catálogo', () => {
    const fixture = crear();
    fixture.componentInstance.cancelar(RESERVA_PRUEBA);
    expect(open).toHaveBeenCalledWith(
      CancelarDialogo,
      expect.objectContaining({ data: { ...RESERVA_PRUEBA, motivoObligatorio: true } }),
    );
    fixture.componentInstance.reprogramar(RESERVA_PRUEBA);
    expect(open).toHaveBeenCalledWith(
      ReprogramarDialogo,
      expect.objectContaining({
        data: { reserva: RESERVA_PRUEBA, barberos: fixture.componentInstance.barberos() },
      }),
    );
    fixture.componentInstance.verCambios(RESERVA_PRUEBA);
    expect(open).toHaveBeenCalledWith(
      AuditoriaDialogo,
      expect.objectContaining({ data: RESERVA_PRUEBA }),
    );
  });
  it('confirmación lleva DTO y destino, un 409 recarga la agenda y avisa', () => {
    const fixture = crear();
    const reserva = {
      ...RESERVA_PRUEBA,
      permisos: {
        ...RESERVA_PRUEBA.permisos,
        transiciones: ['EN_ATENCION' as const],
      },
    };
    fixture.componentInstance.transicionar(reserva, 'EN_ATENCION');
    expect(open).toHaveBeenCalledWith(
      TransicionDialogo,
      expect.objectContaining({ data: { reserva, estado: 'EN_ATENCION' } }),
    );
    resultado.next('actualizada');
    http
      .expectOne((r) => r.url === '/api/n/prueba/reservas')
      .flush({
        contenido: [],
        pagina: 0,
        totalPaginas: 1,
      });
    expect(snackbar.open).toHaveBeenCalledWith(expect.stringContaining('Recargamos'), 'Cerrar', {
      duration: 6000,
    });
    expect(actualizar).toHaveBeenCalledOnce();
  });
  it('no abre una transición ausente del permiso ni recarga al descartar', () => {
    const fixture = crear();
    fixture.componentInstance.transicionar(RESERVA_PRUEBA, 'EN_ATENCION');
    expect(open).not.toHaveBeenCalled();
    fixture.componentInstance.cancelar(RESERVA_PRUEBA);
    resultado.next(undefined);
    http.expectNone((r) => r.url === '/api/n/prueba/reservas');
  });
  it('cancela las páginas anteriores al cambiar filtros', () => {
    const fixture = crear();
    fixture.componentInstance.cargar();
    const anterior = http.expectOne((r) => r.url === '/api/n/prueba/reservas');
    fixture.componentInstance.formulario.controls.fecha.setValue('2026-10-05');
    fixture.componentInstance.cargar();
    expect(anterior.cancelled).toBe(true);
    http
      .expectOne((r) => r.url === '/api/n/prueba/reservas')
      .flush({
        contenido: [],
        pagina: 0,
        totalPaginas: 1,
      });
  });
  it('fecha inválida no consulta ni lanza error', () => {
    const fixture = crear();
    fixture.componentInstance.formulario.controls.fecha.setValue('2026-02-31');
    fixture.componentInstance.cargar();
    expect(fixture.componentInstance.formulario.invalid).toBe(true);
    http.expectNone((r) => r.url === '/api/n/prueba/reservas');
  });
  it('un fallo muestra detail y permite reintentar el filtro', () => {
    const fixture = crear();
    fixture.componentInstance.cargar();
    http
      .expectOne((r) => r.url === '/api/n/prueba/reservas')
      .flush({ detail: 'Rango inválido' }, { status: 400, statusText: 'Bad Request' });
    expect(fixture.componentInstance.mensaje()).toBe('Rango inválido');
    expect(fixture.componentInstance.cargando()).toBe(false);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="alert"]').textContent).toContain(
      'Rango inválido',
    );
    const reintentar = Array.from(fixture.nativeElement.querySelectorAll('button')).find(
      (b) => (b as HTMLElement).textContent?.trim() === 'Reintentar',
    ) as HTMLButtonElement;
    reintentar.click();
    http
      .expectOne(
        (r) => r.url === '/api/n/prueba/reservas' && r.params.get('desde') === fechaHoyLima(),
      )
      .flush({ contenido: [], pagina: 0, totalPaginas: 1 });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="alert"]')).toBeNull();
    // Un aria-label en <p> se ignora: el contexto va como texto visualmente oculto.
    const resumen = fixture.nativeElement.querySelector('.resumen-conteos');
    expect(resumen.hasAttribute('aria-label')).toBe(false);
    expect(resumen.textContent.trim()).toBe('Resumen de citas: 0 citas.');
  });
  it('resume estados en minúsculas con plurales y conjunción', () => {
    const agenda = crear().componentInstance;
    expect(agenda.resumen()).toBe('0 citas.');
    agenda.filas.set([
      { ...RESERVA_PRUEBA, estado: 'EN_ATENCION' },
      { ...RESERVA_PRUEBA, id: 2, estado: 'PENDIENTE' },
      ...[3, 4, 5].map((id) => ({ ...RESERVA_PRUEBA, id })),
    ]);
    expect(agenda.resumen()).toBe('5 citas: 1 en atención, 1 pendiente y 3 confirmadas.');
    agenda.filas.set([{ ...RESERVA_PRUEBA, estado: 'NO_ASISTIO' }]);
    expect(agenda.resumen()).toBe('1 cita: 1 no asistió.');
    agenda.filas.update((filas) => [...filas, { ...filas[0], id: 2 }]);
    expect(agenda.resumen()).toBe('2 citas: 2 no asistieron.');
  });
  it('agrupa solo días vacíos consecutivos y conserva el nombre accesible del rango', () => {
    const fixture = crear();
    fixture.componentInstance.formulario.controls.vista.setValue('semana');
    fixture.componentInstance.periodo.set({ desde: '2026-09-28', hasta: '2026-10-04' });
    fixture.componentInstance.filas.set([
      { ...RESERVA_PRUEBA, inicio: '2026-09-28T09:30:00-05:00' },
      { ...RESERVA_PRUEBA, id: 2, inicio: '2026-10-01T10:00:00-05:00' },
    ]);
    fixture.detectChanges();
    expect(fixture.componentInstance.grupos()).toHaveLength(7);
    expect(fixture.componentInstance.bloques().map((b) => b.dias.length)).toEqual([1, 2, 1, 3]);
    expect(fixture.componentInstance.diasVacios(fixture.componentInstance.bloques()[1].dias)).toBe(
      'mar 29 y mié 30',
    );
    expect(fixture.componentInstance.diasVacios(fixture.componentInstance.bloques()[3].dias)).toBe(
      'vie 2 al dom 4',
    );
    const grupoMovil = fixture.nativeElement.querySelector('.dias-vacios');
    expect(grupoMovil.textContent).toContain('mar 29 y mié 30 · sin citas');
    expect(grupoMovil.getAttribute('aria-label')).toBe('Agenda del 2026-09-29 al 2026-09-30');
  });
  it.each([360, 768, 1199, 1200, 1440])('presenta la vista adaptable a %i px', (valor) => {
    ancho.next(valor);
    const fixture = crear();
    fixture.componentInstance.periodo.set({ desde: '2026-10-05', hasta: '2026-10-05' });
    fixture.componentInstance.filas.set([
      { ...RESERVA_PRUEBA, inicio: '2026-10-05T09:30:00-05:00' },
    ]);
    fixture.detectChanges();
    expect(TestBed.inject(BreakpointObserver).observe).toHaveBeenCalledWith('(min-width: 1200px)');
    expect(fixture.nativeElement.querySelector('.cita-movil') !== null).toBe(valor < 768);
    expect(fixture.nativeElement.querySelector('.agenda-dia') !== null).toBe(valor >= 768);
    fixture.componentInstance.formulario.controls.vista.setValue('semana');
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.agenda-semana') !== null).toBe(valor >= 768);
    expect(fixture.nativeElement.querySelector('.dia-movil') !== null).toBe(valor < 768);
  });
  it.each([false, true])(
    'ADMIN distribuye reprogramar y otras acciones sin duplicarlas: escritorio=%s',
    async (escritorio) => {
      ancho.next(escritorio ? 1440 : 360);
      const fixture = crear();
      fixture.componentInstance.periodo.set({ desde: '2026-10-05', hasta: '2026-10-05' });
      fixture.componentInstance.filas.set([
        {
          ...RESERVA_PRUEBA,
          inicio: '2026-10-05T09:30:00-05:00',
          permisos: { ...RESERVA_PRUEBA.permisos, transiciones: ['EN_ATENCION', 'NO_ASISTIO'] },
        },
      ]);
      const detalle = abrirDetalle(fixture);
      const botones = Array.from(detalle.querySelectorAll('app-agenda-acciones button')).map((b) =>
        (b as HTMLElement).textContent?.trim(),
      );
      // El panel de detalle tiene sitio en cualquier ancho: principal y Reprogramar como botones.
      expect(botones).toEqual(['Iniciar atención', 'Reprogramar', '']);
      const mas = detalle.querySelector('.mas') as HTMLButtonElement;
      expect(mas.getAttribute('aria-label')).toBe('Más acciones para BT-101');
      mas.click();
      await fixture.whenStable();
      const items = Array.from(document.querySelectorAll('[role="menuitem"]'));
      expect(items.map((n) => n.textContent?.trim())).toEqual([
        'No asistió',
        'Cancelar',
        'Ver cambios',
      ]);
      (items.at(-1) as HTMLButtonElement).click();
      expect(open).toHaveBeenCalledWith(
        AuditoriaDialogo,
        expect.objectContaining({ data: expect.objectContaining({ codigo: 'BT-101' }) }),
      );
    },
  );
  it('en la semana, el detalle ofrece la principal como botón y el teléfono con destino original', async () => {
    const fixture = crear();
    fixture.componentInstance.formulario.controls.vista.setValue('semana');
    fixture.componentInstance.periodo.set({ desde: '2026-10-05', hasta: '2026-10-11' });
    fixture.componentInstance.filas.set([
      {
        ...RESERVA_PRUEBA,
        inicio: '2026-10-05T09:30:00-05:00',
        cliente: { ...RESERVA_PRUEBA.cliente, telefono: '987412036' },
        permisos: { cancelar: false, reprogramar: false, transiciones: ['CONFIRMADA'] },
      },
    ]);
    const detalle = abrirDetalle(fixture);
    const enlace = detalle.querySelector('a[href^="tel:"]') as HTMLAnchorElement;
    expect(enlace.textContent.trim()).toBe('987 412 036');
    expect(enlace.getAttribute('href')).toBe('tel:987412036');
    const confirmar = Array.from(detalle.querySelectorAll('app-agenda-acciones button')).find(
      (b) => b.textContent?.trim() === 'Confirmar',
    ) as HTMLButtonElement;
    expect(confirmar).toBeDefined();
    detalle.querySelector('.mas')?.dispatchEvent(new MouseEvent('click', { bubbles: true }));
    await fixture.whenStable();
    // La principal no se duplica en el menú.
    expect(
      Array.from(document.querySelectorAll('[role="menuitem"]')).map((n) => n.textContent?.trim()),
    ).not.toContain('Confirmar');
    (document.querySelector('[role="menuitem"]') as HTMLElement | null)?.dispatchEvent(
      new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }),
    );
    confirmar.click();
    expect(open).toHaveBeenCalledWith(
      TransicionDialogo,
      expect.objectContaining({ data: expect.objectContaining({ estado: 'CONFIRMADA' }) }),
    );
  });
  it('muestra la línea Ahora en la cuadrícula del día actual', () => {
    ancho.next(1440);
    const fixture = crear();
    fixture.componentInstance.filas.set([
      {
        ...RESERVA_PRUEBA,
        inicio: fechaHoyLima() + 'T23:50:00-05:00',
        fin: fechaHoyLima() + 'T23:59:00-05:00',
      },
    ]);
    fixture.detectChanges();
    expect(
      fixture.nativeElement.querySelector('.ahora-cuadricula [role="status"]').textContent,
    ).toContain('Ahora');
  });
  it('muestra la línea Ahora aun sin citas hoy en escritorio', () => {
    ancho.next(1440);
    const fixture = crear();
    fixture.componentInstance.filas.set([]);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.ahora-cuadricula [role="status"]')).not.toBeNull();
  });
  it('muestra Siguiente en el celular y abre su detalle', () => {
    ancho.next(360);
    const ahora = vi
      .spyOn(Date, 'now')
      .mockReturnValue(Date.parse(fechaHoyLima() + 'T09:00:00-05:00'));
    try {
      const fixture = crear();
      fixture.componentInstance.filas.set([
        {
          ...RESERVA_PRUEBA,
          inicio: fechaHoyLima() + 'T09:30:00-05:00',
          fin: fechaHoyLima() + 'T10:00:00-05:00',
        },
      ]);
      fixture.detectChanges();
      const siguiente = fixture.nativeElement.querySelector(
        '.tarjeta-siguiente',
      ) as HTMLButtonElement;
      expect(siguiente.textContent).toContain('Siguiente');
      siguiente.click();
      fixture.detectChanges();
      expect(fixture.nativeElement.querySelector('[data-detalle-cita]')).not.toBeNull();
    } finally {
      ahora.mockRestore();
    }
  });
  it.each(['jornadas', 'bloqueos'])(
    'mantiene las citas y avisa si falla la carga de %s',
    (tipo) => {
      const fixture = crear();
      const jornadas = http.expectOne((r) => r.url.endsWith('/jornadas'));
      const bloqueos = http.expectOne((r) => r.url.endsWith('/bloqueos'));
      const fallo = tipo === 'jornadas' ? jornadas : bloqueos;
      const correcto = tipo === 'jornadas' ? bloqueos : jornadas;
      correcto.flush([]);
      fallo.flush({ detail: 'No disponible' }, { status: 404, statusText: 'Not Found' });
      fixture.componentInstance.filas.set([
        {
          ...RESERVA_PRUEBA,
          inicio: fechaHoyLima() + 'T09:30:00-05:00',
          fin: fechaHoyLima() + 'T10:00:00-05:00',
        },
      ]);
      fixture.detectChanges();
      expect(fixture.nativeElement.querySelector('[data-codigo]')).not.toBeNull();
      expect(fixture.nativeElement.querySelector('[role="status"].aviso')).not.toBeNull();
    },
  );
  it('pide jornadas y bloqueos aunque las citas lleguen antes que el catálogo de barberos (g152)', () => {
    rol.set('ADMIN');
    TestBed.inject(NegocioActual).actualizarSesion(usuarioNegocio('ADMIN'));
    TestBed.createComponent(Agenda);
    const catalogo = http.expectOne('/api/n/prueba/barberos?incluirInactivos=true');
    http
      .expectOne((r) => r.url === '/api/n/prueba/reservas')
      .flush({ contenido: [], pagina: 0, totalPaginas: 1 });
    expect(http.match((r) => r.url.endsWith('/jornadas'))).toHaveLength(0);
    catalogo.flush([{ id: 3, nombre: 'Profesional ficticio', activo: true }]);
    expect(http.match((r) => r.url === '/api/n/prueba/barberos/3/jornadas')).toHaveLength(1);
    expect(http.match((r) => r.url === '/api/n/prueba/barberos/3/bloqueos')).toHaveLength(1);
  });
  it('cancela jornadas y bloqueos pendientes al recargar (g152)', () => {
    const fixture = crear();
    const jornadas = http.expectOne((r) => r.url.endsWith('/jornadas'));
    const bloqueos = http.expectOne((r) => r.url.endsWith('/bloqueos'));
    fixture.componentInstance.cargar();
    expect(jornadas.cancelled).toBe(true);
    expect(bloqueos.cancelled).toBe(true);
    http
      .expectOne((r) => r.url === '/api/n/prueba/reservas')
      .flush({ contenido: [], pagina: 0, totalPaginas: 1 });
  });
  it('muestra un bloqueo de varios días acotado a las horas visibles y con su motivo (g152)', () => {
    ancho.next(1440);
    const fixture = crear();
    const hoy = fechaHoyLima();
    http.expectOne((r) => r.url.endsWith('/jornadas')).flush([]);
    http
      .expectOne((r) => r.url.endsWith('/bloqueos'))
      .flush([
        {
          id: 9,
          barberoId: 3,
          inicio: sumarDias(hoy, -1) + 'T00:00:00-05:00',
          fin: sumarDias(hoy, 1) + 'T00:00:00-05:00',
          motivo: 'Vacaciones',
        },
      ]);
    fixture.detectChanges();
    const bloqueo = fixture.nativeElement.querySelector('.bloqueo') as HTMLElement;
    expect(bloqueo.textContent).toContain('Vacaciones');
    // Rango por defecto 08:00–20:00: el bloqueo de todo el día empieza arriba y ocupa la vista.
    expect(bloqueo.style.top).toBe('0px');
    expect(bloqueo.style.height).toBe((20 - 8) * 60 * 1.6 + 'px');
  });
  it('la columna de cada día de la semana mide lo mismo que el rango horario (g152)', () => {
    ancho.next(1440);
    const fixture = crear();
    fixture.componentInstance.formulario.controls.vista.setValue('semana');
    fixture.componentInstance.periodo.set({ desde: '2026-10-05', hasta: '2026-10-11' });
    fixture.componentInstance.filas.set([
      { ...RESERVA_PRUEBA, inicio: '2026-10-05T18:00:00-05:00', fin: '2026-10-05T18:30:00-05:00' },
    ]);
    fixture.detectChanges();
    const columnas = fixture.nativeElement.querySelectorAll('.columna-semana');
    expect(columnas).toHaveLength(7);
    const alto = (20 - 8) * 60 * 1.6;
    expect((columnas[0] as HTMLElement).style.height).toBe(alto + 'px');
    const bloque = columnas[0].querySelector('[data-codigo]') as HTMLElement;
    expect(parseFloat(bloque.style.top) + parseFloat(bloque.style.height)).toBeLessThanOrEqual(
      alto,
    );
  });
  it('lleva el foco al botón Cerrar al abrir el detalle y Esc sin detalle no mueve el foco (g152)', async () => {
    const fixture = crear();
    fixture.componentInstance.periodo.set({ desde: '2026-10-05', hasta: '2026-10-05' });
    fixture.componentInstance.filas.set([
      { ...RESERVA_PRUEBA, inicio: '2026-10-05T09:30:00-05:00' },
    ]);
    fixture.detectChanges();
    const origen = fixture.nativeElement.querySelector('[data-codigo]') as HTMLButtonElement;
    origen.click();
    fixture.detectChanges();
    await new Promise((listo) => setTimeout(listo));
    expect((document.activeElement as HTMLElement).hasAttribute('data-cerrar-detalle')).toBe(true);
    (document.activeElement as HTMLElement).click();
    fixture.detectChanges();
    await fixture.whenStable();
    expect(document.activeElement).toBe(origen);
    const otro = fixture.nativeElement.querySelector('input[type="date"]') as HTMLInputElement;
    otro.focus();
    fixture.nativeElement.dispatchEvent(
      new KeyboardEvent('keydown', { key: 'Escape', bubbles: true, cancelable: true }),
    );
    await fixture.whenStable();
    expect(document.activeElement).toBe(otro);
  });
  it('las columnas siguen el filtro aplicado: A, luego B, luego Todos (Codex 172)', () => {
    TestBed.inject(NegocioActual).actualizarSesion(usuarioNegocio('ADMIN'));
    const f = TestBed.createComponent(Agenda);
    http.expectOne('/api/n/prueba/barberos?incluirInactivos=true').flush([
      { id: 3, nombre: 'Ana', activo: true },
      { id: 4, nombre: 'Beto', activo: true },
    ]);
    http
      .expectOne((r) => r.url === '/api/n/prueba/reservas')
      .flush({ contenido: [], pagina: 0, totalPaginas: 1 });
    const nombres = () => f.componentInstance.barberosVisibles().map((b) => b.nombre);
    expect(nombres()).toEqual(['Ana', 'Beto']);
    for (const [id, esperado] of [
      [3, ['Ana']],
      [4, ['Beto']],
      [null, ['Ana', 'Beto']],
    ] as const) {
      f.componentInstance.formulario.controls.barberoId.setValue(id);
      f.componentInstance.cargar();
      http
        .expectOne((r) => r.url === '/api/n/prueba/reservas')
        .flush({ contenido: [], pagina: 0, totalPaginas: 1 });
      expect(nombres()).toEqual(esperado);
    }
  });
  it('cierra el detalle con Esc y devuelve el foco al bloque de cita', async () => {
    const fixture = crear();
    fixture.componentInstance.periodo.set({ desde: '2026-10-05', hasta: '2026-10-05' });
    fixture.componentInstance.filas.set([
      { ...RESERVA_PRUEBA, inicio: '2026-10-05T09:30:00-05:00' },
    ]);
    fixture.detectChanges();
    const origen = fixture.nativeElement.querySelector('[data-codigo]') as HTMLButtonElement;
    origen.focus();
    origen.click();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-detalle-cita]')).not.toBeNull();
    fixture.nativeElement.dispatchEvent(
      new KeyboardEvent('keydown', { key: 'Escape', bubbles: true, cancelable: true }),
    );
    fixture.detectChanges();
    await fixture.whenStable();
    expect(fixture.nativeElement.querySelector('[data-detalle-cita]')).toBeNull();
    expect(document.activeElement).toBe(origen);
  });
  it('carga con esqueletos, anuncio oculto y título único; libera la acción de la barra al destruir', () => {
    const fixture = crear();
    fixture.componentInstance.cargar();
    fixture.detectChanges();
    expect(
      fixture.nativeElement.querySelector('app-reserva-esqueleto [role="status"]').textContent,
    ).toContain('Cargando agenda…');
    expect(
      fixture.nativeElement.querySelector('app-reserva-esqueleto [aria-hidden="true"]'),
    ).not.toBeNull();
    expect(fixture.nativeElement.querySelectorAll('h1')).toHaveLength(1);
    const titulo = TestBed.inject(TituloPagina);
    expect(titulo.texto()).toBe('Agenda');
    http
      .expectOne((r) => r.url === '/api/n/prueba/reservas')
      .flush({ contenido: [], pagina: 0, totalPaginas: 1 });
    titulo.actualizarAgenda()?.ejecutar();
    http
      .expectOne((r) => r.url === '/api/n/prueba/reservas')
      .flush({ contenido: [], pagina: 0, totalPaginas: 1 });
    fixture.destroy();
    expect(titulo.texto()).toBeNull();
    expect(titulo.actualizarAgenda()).toBeNull();
  });
});
