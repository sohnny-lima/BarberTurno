import { BreakpointObserver } from '@angular/cdk/layout';
import { registerLocaleData } from '@angular/common';
import localeEsPe from '@angular/common/locales/es-PE';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, Router } from '@angular/router';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { BehaviorSubject, map, Subject } from 'rxjs';
import { prepararNegocio } from '../../core/negocio/negocio-prueba';
import { RESERVA_PRUEBA } from '../../shared/reserva-prueba';
import { Citas } from './citas';
import { ResultadoAgenda } from '../agenda/transicion-dialogo';

registerLocaleData(localeEsPe);

describe('Citas', () => {
  let http: HttpTestingController;
  let parametros: BehaviorSubject<ReturnType<typeof convertToParamMap>>;
  let ancho: BehaviorSubject<number>;
  const cerrado = new Subject<ResultadoAgenda | undefined>();
  const dialogo = { open: vi.fn() };
  const snack = { open: vi.fn() };
  let navegacion: Record<string, unknown> | undefined;
  const router = {
    url: '/n/prueba/citas',
    createUrlTree: vi.fn(
      (_comandos: unknown[], opciones: { queryParams: Record<string, unknown> }) => ({
        queryParams: opciones.queryParams,
      }),
    ),
    serializeUrl: vi.fn((arbol: { queryParams: Record<string, unknown> }) =>
      JSON.stringify(arbol.queryParams),
    ),
    navigate: vi.fn((_comandos: unknown[], opciones: { queryParams: Record<string, unknown> }) => {
      navegacion = opciones.queryParams;
      parametros.next(convertToParamMap(opciones.queryParams));
      return Promise.resolve(true);
    }),
  };

  beforeEach(() => {
    parametros = new BehaviorSubject(convertToParamMap({}));
    ancho = new BehaviorSubject(1440);
    dialogo.open.mockReset();
    dialogo.open.mockReturnValue({ afterClosed: () => cerrado });
    snack.open.mockReset();
    router.navigate.mockClear();
    router.createUrlTree.mockClear();
    router.serializeUrl.mockClear();
    navegacion = undefined;
    TestBed.configureTestingModule({
      imports: [Citas],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ActivatedRoute, useValue: { queryParamMap: parametros } },
        { provide: Router, useValue: router },
        {
          provide: BreakpointObserver,
          useValue: {
            observe: vi.fn((consultas: string | string[]) => {
              const lista = Array.isArray(consultas) ? consultas : [consultas];
              return ancho.pipe(
                map((anchoPx) => {
                  const breakpoints = Object.fromEntries(
                    lista.map((consulta) => {
                      const condiciones = [
                        ...consulta.matchAll(/\((min|max)-width:\s*([\d.]+)px\)/g),
                      ];
                      const coincide =
                        condiciones.length > 0 &&
                        condiciones.every(([, tipo, valor]) =>
                          tipo === 'min' ? anchoPx >= Number(valor) : anchoPx <= Number(valor),
                        );
                      return [consulta, coincide];
                    }),
                  );
                  return {
                    matches: Object.values(breakpoints).some(Boolean),
                    breakpoints,
                  };
                }),
              );
            }),
          },
        },
        { provide: MatDialog, useValue: dialogo },
        { provide: MatSnackBar, useValue: snack },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    prepararNegocio('ADMIN');
  });

  afterEach(() => {
    vi.useRealTimers();
    http.verify();
  });

  function cargarInicial(contenido = [RESERVA_PRUEBA]) {
    const fixture = TestBed.createComponent(Citas);
    const barberos = http.expectOne('/api/n/prueba/barberos?incluirInactivos=true');
    barberos.flush([
      { id: 3, nombre: 'Profesional ficticio', especialidad: 'Corte', activo: true },
    ]);
    const lista = http.expectOne((req) => req.url === '/api/n/prueba/reservas');
    lista.flush({
      contenido,
      pagina: 0,
      tamano: 20,
      totalElementos: contenido.length,
      totalPaginas: contenido.length ? 1 : 0,
    });
    fixture.detectChanges();
    return fixture;
  }

  it('sincroniza filtros en URL, vuelve a página cero y restaura la URL al volver', () => {
    const fixture = cargarInicial();
    const componente = fixture.componentInstance;
    componente.pagina.set(3);
    componente.formulario.controls.q.setValue('Ana');
    componente.formulario.controls.estado.setValue('CONFIRMADA');
    const solicitud = http.expectOne((req) => req.url === '/api/n/prueba/reservas');
    expect(solicitud.request.params.get('q')).toBe('Ana');
    expect(solicitud.request.params.get('estado')).toBe('CONFIRMADA');
    expect(solicitud.request.params.get('pagina')).toBe('0');
    expect(navegacion?.['q']).toBe('Ana');
    expect(navegacion?.['pagina']).toBe(0);
    solicitud.flush({
      contenido: [],
      pagina: 0,
      tamano: 20,
      totalElementos: 0,
      totalPaginas: 0,
    });

    parametros.next(
      convertToParamMap({
        desde: '2026-10-01',
        hasta: '2026-10-07',
        q: 'Cliente',
        estado: 'PENDIENTE',
        pagina: '2',
        tamano: '50',
      }),
    );
    const volver = http.expectOne((req) => req.url === '/api/n/prueba/reservas');
    expect(componente.formulario.controls.q.value).toBe('Cliente');
    expect(componente.formulario.controls.estado.value).toBe('PENDIENTE');
    expect(componente.pagina()).toBe(2);
    expect(componente.tamano()).toBe(50);
    expect(volver.request.params.get('pagina')).toBe('2');
    volver.flush({ contenido: [], pagina: 2, tamano: 50, totalElementos: 0, totalPaginas: 0 });
  });

  it('cancela la petición anterior al cambiar filtros', () => {
    const fixture = cargarInicial();
    const componente = fixture.componentInstance;
    componente.cargar();
    const anterior = http.expectOne((req) => req.url === '/api/n/prueba/reservas');
    componente.formulario.controls.estado.setValue('CONFIRMADA');
    expect(anterior.cancelled).toBe(true);
    const nueva = http.expectOne((req) => req.url === '/api/n/prueba/reservas');
    expect(nueva.request.params.get('estado')).toBe('CONFIRMADA');
    nueva.flush({ contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 });
  });

  it('espera 300 ms para aplicar la búsqueda y muestra vacíos distintos', () => {
    const fixture = cargarInicial([]);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('app-estado-contenido .titulo')?.textContent).toBe(
      'Sin citas en este rango',
    );
    expect(fixture.nativeElement.textContent).toContain('No hay citas en este rango.');
    vi.useFakeTimers();
    fixture.componentInstance.formulario.controls.q.setValue('Ana');
    vi.advanceTimersByTime(299);
    expect(router.navigate).not.toHaveBeenCalled();
    vi.advanceTimersByTime(1);
    expect(router.navigate).toHaveBeenCalled();
    const request = http.expectOne((req) => req.url === '/api/n/prueba/reservas');
    expect(request.request.params.get('q')).toBe('Ana');
    request.flush({ contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('app-estado-contenido .titulo')?.textContent).toBe(
      'Sin resultados',
    );
    expect(fixture.nativeElement.textContent).toContain('No hay citas para esta búsqueda.');
  });

  it.each([403, 500])('muestra error %s con acción de reintento', (status) => {
    const fixture = cargarInicial();
    const componente = fixture.componentInstance;
    componente.cargar();
    http
      .expectOne((req) => req.url === '/api/n/prueba/reservas')
      .flush({ detail: 'No disponible' }, { status, statusText: 'Error' });
    fixture.detectChanges();
    expect(componente.mensaje()).toBe(
      status === 403 ? 'No disponible' : 'No pudimos completar la solicitud. Intente nuevamente.',
    );
    expect(fixture.nativeElement.textContent).toContain('Reintentar');
    componente.reintentar();
    http
      .expectOne((req) => req.url === '/api/n/prueba/reservas')
      .flush({ contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 });
  });

  it('recarga y actualiza la fila y el detalle luego de una transición exitosa', () => {
    const pendiente = {
      ...RESERVA_PRUEBA,
      estado: 'PENDIENTE' as const,
      permisos: { cancelar: true, reprogramar: true, transiciones: ['CONFIRMADA' as const] },
    };
    const fixture = cargarInicial([pendiente]);
    const actualizado = { ...pendiente, estado: 'CONFIRMADA' as const, version: 8 };
    fixture.componentInstance.seleccionar(pendiente, {
      currentTarget: document.createElement('button'),
    } as unknown as Event);
    fixture.componentInstance.transicionar(pendiente, 'CONFIRMADA');
    cerrado.next('guardada');
    const recarga = http.expectOne((req) => req.url === '/api/n/prueba/reservas');
    recarga.flush({
      contenido: [actualizado],
      pagina: 0,
      tamano: 20,
      totalElementos: 1,
      totalPaginas: 1,
    });
    expect(fixture.componentInstance.filas()[0].estado).toBe('CONFIRMADA');
    expect(fixture.componentInstance.detalle()?.estado).toBe('CONFIRMADA');
  });

  it('abre y cierra el detalle con Escape y devuelve el foco a la fila', async () => {
    const fixture = cargarInicial();
    fixture.detectChanges();
    const fila = fixture.nativeElement.querySelector('[data-codigo]') as HTMLButtonElement;
    fila.focus();
    fila.click();
    fixture.detectChanges();
    await new Promise((resolver) => setTimeout(resolver));
    const cerrar = fixture.nativeElement.querySelector(
      '[data-cerrar-detalle]',
    ) as HTMLButtonElement;
    expect(cerrar).toBe(document.activeElement);
    fixture.nativeElement.dispatchEvent(
      new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }),
    );
    await Promise.resolve();
    fixture.detectChanges();
    expect(fixture.componentInstance.detalle()).toBeNull();
    expect(fila).toBe(document.activeElement);
  });

  it('usa hoja inferior a 1199 px y reserva espacio lateral desde 1200 px', () => {
    const fixture = cargarInicial();
    const componente = fixture.componentInstance;
    componente.seleccionar(RESERVA_PRUEBA, {
      currentTarget: document.createElement('button'),
    } as unknown as Event);

    ancho.next(1199);
    fixture.detectChanges();
    expect(fixture.nativeElement.classList.contains('con-detalle')).toBe(false);

    ancho.next(1200);
    fixture.detectChanges();
    expect(fixture.nativeElement.classList.contains('con-detalle')).toBe(true);
  });
});
