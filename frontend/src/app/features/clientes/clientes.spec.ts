import { BreakpointObserver, BreakpointState } from '@angular/cdk/layout';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter, Router } from '@angular/router';
import { BehaviorSubject } from 'rxjs';
import { ClienteResumenDto } from '../../core/modelos/clientes';
import { prepararNegocio } from '../../core/negocio/negocio-prueba';
import { Clientes } from './clientes';

const clienteDemo: ClienteResumenDto = {
  id: 7,
  nombre: 'Luis Huamán',
  telefono: '999111222',
  activo: true,
  tieneCuenta: true,
  citas: 5,
  completadas: 3,
  inasistencias: 1,
  canceladas: 1,
  ultimaVisita: '2026-09-20T10:00:00-05:00',
  proximaCita: '2026-09-29T11:00:00-05:00',
};

describe('Lista de clientes', () => {
  let http: HttpTestingController;
  let cambios: BehaviorSubject<BreakpointState>;
  let queryParamsIniciales: Record<string, string>;

  beforeEach(() => {
    cambios = new BehaviorSubject<BreakpointState>({ matches: true, breakpoints: {} });
    queryParamsIniciales = {};
    TestBed.configureTestingModule({
      imports: [Clientes],
      providers: [
        provideRouter([]),
        { provide: BreakpointObserver, useValue: { observe: () => cambios } },
        {
          provide: ActivatedRoute,
          useValue: {
            get snapshot() {
              return { queryParamMap: convertToParamMap(queryParamsIniciales) };
            },
          },
        },
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    prepararNegocio('ADMIN');
  });

  afterEach(() => {
    vi.useRealTimers();
    http.verify();
  });

  function preparar(lista: ClienteResumenDto[] = [clienteDemo]) {
    const f = TestBed.createComponent(Clientes);
    const req = http.expectOne((r) => r.url === '/api/n/prueba/clientes');
    req.flush({
      contenido: lista,
      pagina: 0,
      tamano: 20,
      totalElementos: lista.length,
      totalPaginas: lista.length ? 1 : 0,
    });
    f.detectChanges();
    return f;
  }

  it('muestra tabla en escritorio y tarjetas en celular con enlace tel:, citas y fechas en Lima', () => {
    const f = preparar();
    const dom = f.nativeElement as HTMLElement;

    expect(dom.querySelectorAll('table')).toHaveLength(1);
    expect(Array.from(dom.querySelectorAll('thead th'), (c) => c.textContent?.trim())).toEqual([
      'Nombre',
      'Teléfono',
      'Citas',
      'Última visita',
      'Próxima cita',
      'Ficha',
    ]);
    const tel = dom.querySelector<HTMLAnchorElement>('a.telefono');
    expect(tel?.getAttribute('href')).toBe('tel:999111222');
    expect(tel?.textContent?.trim()).toBe('999 111 222');
    expect(dom.textContent).toContain('Luis Huamán');
    expect(dom.textContent).toContain('Cuenta web');
    expect(dom.textContent).toContain('20/09/2026');
    expect(dom.textContent).toContain('29/09/2026');

    cambios.next({ matches: false, breakpoints: {} });
    f.detectChanges();
    expect(dom.querySelectorAll('table')).toHaveLength(0);
    expect(dom.querySelectorAll('[role="listitem"]')).toHaveLength(1);
    expect(dom.querySelector('[role="listitem"] a.telefono')?.getAttribute('href')).toBe(
      'tel:999111222',
    );
  });

  it('al escribir en el campo (evento input del DOM) busca tras 300 ms', () => {
    vi.useFakeTimers();
    vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const f = preparar();
    const campo = (f.nativeElement as HTMLElement).querySelector(
      'input[type="search"]',
    ) as HTMLInputElement;
    campo.value = 'Luis';
    campo.dispatchEvent(new Event('input', { bubbles: true }));
    vi.advanceTimersByTime(350);
    const peticion = http.expectOne((r) => r.url === '/api/n/prueba/clientes');
    expect(peticion.request.params.get('q')).toBe('Luis');
    peticion.flush({ contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 });
  });

  it('espera 300 ms al escribir, ignora 1 carácter, conserva q y activos en la URL y cancela la petición anterior', () => {
    vi.useFakeTimers();
    const router = TestBed.inject(Router);
    const navegar = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    const f = preparar();

    f.componentInstance.busqueda.setValue('L');
    vi.advanceTimersByTime(350);
    http.expectNone('/api/n/prueba/clientes');

    f.componentInstance.busqueda.setValue('  Luis  ');
    vi.advanceTimersByTime(200);
    http.expectNone('/api/n/prueba/clientes');
    vi.advanceTimersByTime(100);

    const primera = http.expectOne((r) => r.url === '/api/n/prueba/clientes');
    expect(primera.request.params.get('q')).toBe('Luis');
    expect(primera.request.params.get('activos')).toBe('true');
    expect(navegar).toHaveBeenLastCalledWith(
      [],
      expect.objectContaining({
        queryParams: { q: 'Luis', activos: 'true' },
        replaceUrl: true,
      }),
    );

    f.componentInstance.cambiarActivos(false);
    expect(primera.cancelled).toBe(true);
    const segunda = http.expectOne((r) => r.url === '/api/n/prueba/clientes');
    expect(segunda.request.params.get('q')).toBe('Luis');
    expect(segunda.request.params.get('activos')).toBe('false');
    expect(navegar).toHaveBeenLastCalledWith(
      [],
      expect.objectContaining({
        queryParams: { q: 'Luis', activos: 'false' },
        replaceUrl: true,
      }),
    );
    segunda.flush({
      contenido: [{ ...clienteDemo, activo: false }],
      pagina: 0,
      tamano: 20,
      totalElementos: 1,
      totalPaginas: 1,
    });
    f.detectChanges();
    expect(f.nativeElement.textContent).toContain('Inactivo');
  });

  it('restaura q y activos desde los queryParams iniciales de la URL', () => {
    queryParamsIniciales = { q: 'Ana', activos: 'false' };
    const f = TestBed.createComponent(Clientes);
    const req = http.expectOne((r) => r.url === '/api/n/prueba/clientes');
    expect(req.request.params.get('q')).toBe('Ana');
    expect(req.request.params.get('activos')).toBe('false');
    req.flush({ contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 });
    f.detectChanges();
    expect(f.componentInstance.busqueda.value).toBe('Ana');
    expect(f.componentInstance.soloActivos()).toBe(false);
  });

  it('distingue el estado vacío «sin clientes» del estado «sin resultados» y permite limpiar la búsqueda sin duplicar peticiones', () => {
    vi.useFakeTimers();
    const navegar = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const f = preparar([]);
    const vacioInicial = (f.nativeElement as HTMLElement).querySelector('app-estado-contenido');
    expect(vacioInicial?.querySelector('.titulo')?.textContent).toBe('Aún no hay clientes');
    expect(vacioInicial?.textContent).toContain(
      'Aparecen aquí cuando reservan en su página o cuando usted registra una cita para ellos.',
    );
    const enlaceNuevaCita = vacioInicial?.querySelector('a');
    expect(enlaceNuevaCita?.textContent?.trim()).toBe('Nueva cita');
    expect(enlaceNuevaCita?.getAttribute('href')).toBe('/n/prueba/reservar');

    f.componentInstance.busqueda.setValue('Inexistente');
    f.componentInstance.buscar();
    http
      .expectOne((r) => r.url === '/api/n/prueba/clientes')
      .flush({ contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 });
    f.detectChanges();

    const vacioBusqueda = (f.nativeElement as HTMLElement).querySelector('app-estado-contenido');
    expect(vacioBusqueda?.querySelector('.titulo')?.textContent).toBe('Sin resultados');
    expect(vacioBusqueda?.textContent).toContain(
      'No hay clientes que coincidan con «Inexistente». Pruebe con otro nombre o teléfono.',
    );

    const botonLimpiar = vacioBusqueda?.querySelector('button') as HTMLButtonElement | null;
    expect(botonLimpiar?.textContent?.trim()).toBe('Limpiar búsqueda');
    botonLimpiar?.click();

    expect(f.componentInstance.busqueda.value).toBe('');
    expect(f.componentInstance.qAplicado()).toBe('');
    const recarga = http.expectOne((r) => r.url === '/api/n/prueba/clientes');
    expect(recarga.request.params.has('q')).toBe(false);
    expect(navegar).toHaveBeenLastCalledWith(
      [],
      expect.objectContaining({
        queryParams: { q: null, activos: 'true' },
        replaceUrl: true,
      }),
    );
    recarga.flush({
      contenido: [clienteDemo],
      pagina: 0,
      tamano: 20,
      totalElementos: 1,
      totalPaginas: 1,
    });
    vi.advanceTimersByTime(350);
    http.expectNone('/api/n/prueba/clientes');
    f.detectChanges();
    expect(f.nativeElement.textContent).toContain('Luis Huamán');
  });

  it('muestra error con botón Reintentar y pagina conservando los filtros', () => {
    const f = TestBed.createComponent(Clientes);
    f.detectChanges();
    expect(f.nativeElement.querySelector('[role="status"]')?.textContent).toContain(
      'Buscando clientes…',
    );
    http
      .expectOne((r) => r.url === '/api/n/prueba/clientes')
      .flush({}, { status: 503, statusText: 'Service Unavailable' });
    f.detectChanges();

    const alerta = f.nativeElement.querySelector('[role="alert"]') as HTMLElement;
    expect(alerta.textContent).toContain('No pudimos completar la solicitud. Intente nuevamente.');
    alerta.querySelector('button')?.click();

    http
      .expectOne((r) => r.url === '/api/n/prueba/clientes')
      .flush({
        contenido: [clienteDemo],
        pagina: 0,
        tamano: 20,
        totalElementos: 25,
        totalPaginas: 2,
      });
    f.detectChanges();
    expect(f.nativeElement.querySelector('[role="alert"]')).toBeNull();

    f.componentInstance.paginar({ pageIndex: 1, pageSize: 20, length: 25 });
    const reqPag = http.expectOne((r) => r.url === '/api/n/prueba/clientes');
    expect(reqPag.request.params.get('pagina')).toBe('1');
    expect(reqPag.request.params.get('tamano')).toBe('20');
    reqPag.flush({ contenido: [], pagina: 1, tamano: 20, totalElementos: 25, totalPaginas: 2 });
  });
});
