import { BreakpointObserver, BreakpointState } from '@angular/cdk/layout';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialog, MatDialogRef } from '@angular/material/dialog';
import { ActivatedRoute, convertToParamMap, ParamMap, provideRouter } from '@angular/router';
import { BehaviorSubject, Subject } from 'rxjs';
import { ClienteDto } from '../../core/modelos/clientes';
import { ReservaDto } from '../../core/modelos/reservas';
import { prepararNegocio } from '../../core/negocio/negocio-prueba';
import { ClienteEditarDialogo } from './cliente-editar-dialogo';
import { ClienteFicha } from './cliente-ficha';

const fichaDemo: ClienteDto = {
  id: 7,
  nombre: 'Luis Huamán',
  telefono: '999111222',
  activo: true,
};

const reservasDemo: ReservaDto[] = [
  {
    id: 101,
    codigo: 'BT-101',
    cliente: { id: 3, fichaId: 7, nombre: 'Luis Huamán', telefono: '999111222' },
    barbero: { id: 1, nombre: 'Carlos' },
    servicio: { id: 1, nombre: 'Corte clásico' },
    inicio: '2026-09-27T10:00:00-05:00',
    fin: '2026-09-27T10:30:00-05:00',
    duracionMin: 30,
    precioRef: 25,
    estado: 'COMPLETADA',
    version: 1,
    permisos: { reprogramar: false, cancelar: false, transiciones: [] },
  },
  {
    id: 102,
    codigo: 'BT-102',
    cliente: { id: 3, fichaId: 7, nombre: 'Luis Huamán', telefono: '999111222' },
    barbero: { id: 2, nombre: 'Miguel' },
    servicio: { id: 2, nombre: 'Barba' },
    inicio: '2026-09-28T09:30:00-05:00',
    fin: '2026-09-28T09:50:00-05:00',
    duracionMin: 20,
    precioRef: 20,
    estado: 'NO_ASISTIO',
    version: 1,
    permisos: { reprogramar: false, cancelar: false, transiciones: [] },
  },
  {
    id: 103,
    codigo: 'BT-103',
    cliente: { id: 3, fichaId: 7, nombre: 'Luis Huamán', telefono: '999111222' },
    barbero: { id: 1, nombre: 'Carlos' },
    servicio: { id: 1, nombre: 'Corte clásico' },
    inicio: '2026-09-29T11:00:00-05:00',
    fin: '2026-09-29T11:30:00-05:00',
    duracionMin: 30,
    precioRef: 25,
    estado: 'CANCELADA',
    version: 1,
    permisos: { reprogramar: false, cancelar: false, transiciones: [] },
  },
];

describe('Ficha de cliente y edición local', () => {
  let http: HttpTestingController;
  let cambios: BehaviorSubject<BreakpointState>;
  let rutaParams: BehaviorSubject<ParamMap>;
  const dialogos = { open: vi.fn() };

  beforeEach(() => {
    cambios = new BehaviorSubject<BreakpointState>({ matches: true, breakpoints: {} });
    rutaParams = new BehaviorSubject<ParamMap>(convertToParamMap({ id: '7' }));
    dialogos.open.mockReset();
    TestBed.configureTestingModule({
      imports: [ClienteFicha],
      providers: [
        provideRouter([]),
        { provide: BreakpointObserver, useValue: { observe: () => cambios } },
        {
          provide: ActivatedRoute,
          useValue: {
            paramMap: rutaParams.asObservable(),
            get snapshot() {
              return { paramMap: rutaParams.value };
            },
          },
        },
        { provide: MatDialog, useValue: dialogos },
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    prepararNegocio('ADMIN');
  });

  afterEach(() => http.verify());

  it('presenta el editor con el permiso del DTO, guarda y conserva el aviso exacto', () => {
    const f = TestBed.createComponent(ClienteFicha);
    http
      .expectOne('/api/n/prueba/clientes/7')
      .flush({ ...fichaDemo, notaEquipo: 'Prefiere tijera', puedeAnotar: true });
    http
      .expectOne((r) => r.url === '/api/n/prueba/reservas')
      .flush({ contenido: [], totalElementos: 0 });
    f.detectChanges();
    expect(f.nativeElement.textContent).toContain(
      'Solo la ve el equipo de Barbería ficticia. Anote preferencias de servicio; no registre datos de salud ni otros datos sensibles.',
    );
    const campo = f.nativeElement.querySelector('textarea') as HTMLTextAreaElement;
    expect(campo.value).toBe('Prefiere tijera');
    campo.value = 'Sin productos';
    campo.dispatchEvent(new Event('input'));
    f.nativeElement.querySelector('app-nota-equipo button[type=submit]').click();
    http
      .expectOne('/api/n/prueba/clientes/7/nota')
      .flush({ ...fichaDemo, notaEquipo: 'Sin productos', puedeAnotar: true });
    f.detectChanges();
    expect(f.componentInstance.cliente()?.notaEquipo).toBe('Sin productos');
  });

  it('carga datos de la ficha, cifras KPI, enlace tel: y el historial filtrado por fichaId', () => {
    const f = TestBed.createComponent(ClienteFicha);
    http.expectOne('/api/n/prueba/clientes/7').flush(fichaDemo);
    const reqHist = http.expectOne((r) => r.url === '/api/n/prueba/reservas');
    expect(reqHist.request.params.get('fichaId')).toBe('7');
    expect(reqHist.request.params.get('desde')).toBe(f.componentInstance.desde);
    expect(reqHist.request.params.get('hasta')).toBe(f.componentInstance.hasta);
    reqHist.flush({
      contenido: reservasDemo,
      pagina: 0,
      tamano: 20,
      totalElementos: 3,
      totalPaginas: 1,
    });
    f.detectChanges();

    const dom = f.nativeElement as HTMLElement;
    expect(dom.querySelector('h1')?.textContent).toContain('Luis Huamán');
    const tel = dom.querySelector<HTMLAnchorElement>('a.telefono');
    expect(tel?.getAttribute('href')).toBe('tel:999111222');
    expect(tel?.textContent?.trim()).toBe('999 111 222');
    expect(f.componentInstance.estadisticas()).toEqual({
      citas: 3,
      completadas: 1,
      inasistencias: 1,
      canceladas: 1,
    });
    expect(dom.textContent).toContain('Nueva cita para este cliente');
    expect(dom.querySelectorAll('tbody tr')).toHaveLength(3);
    expect(dom.textContent).toContain('BT-101');
    expect(dom.textContent).toContain('S/ 25.00');

    cambios.next({ matches: false, breakpoints: {} });
    f.detectChanges();
    expect(dom.querySelectorAll('table')).toHaveLength(0);
    expect(dom.querySelectorAll('[role="listitem"]')).toHaveLength(3);
  });

  it('muestra «Cliente no encontrado» con «Volver a Clientes» ante 404 de otra barbería o id inexistente', () => {
    rutaParams.next(convertToParamMap({ id: '999' }));
    const f = TestBed.createComponent(ClienteFicha);
    http
      .expectOne('/api/n/prueba/clientes/999')
      .flush(
        { codigo: 'NO_ENCONTRADO', detail: 'No se encontró la ficha del cliente.' },
        { status: 404, statusText: 'Not Found' },
      );
    f.detectChanges();

    const dom = f.nativeElement as HTMLElement;
    expect(dom.querySelector('app-cabecera-pagina')).toBeNull();
    const estadoVacio = dom.querySelector('section.tarjeta.estado-vacio[role="status"]');
    expect(estadoVacio).not.toBeNull();
    expect(estadoVacio?.querySelector('svg[aria-hidden="true"]')).not.toBeNull();
    expect(estadoVacio?.querySelector('h1')?.textContent?.trim()).toBe('Cliente no encontrado');
    expect(estadoVacio?.querySelector('p')?.textContent?.trim()).toBe(
      'Puede que la ficha no exista o sea de otra barbería.',
    );
    const volver = estadoVacio?.querySelector<HTMLAnchorElement>('a[href="/n/prueba/clientes"]');
    expect(volver?.textContent?.trim()).toBe('Volver a Clientes');
  });

  it('abre el diálogo de edición y actualiza los datos locales de la ficha', () => {
    const cierre = new Subject<ClienteDto | undefined>();
    dialogos.open.mockReturnValue({ afterClosed: () => cierre });

    const f = TestBed.createComponent(ClienteFicha);
    http.expectOne('/api/n/prueba/clientes/7').flush(fichaDemo);
    http
      .expectOne((r) => r.url === '/api/n/prueba/reservas')
      .flush({ contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 });
    f.detectChanges();

    f.componentInstance.editar();
    expect(dialogos.open).toHaveBeenCalledWith(
      ClienteEditarDialogo,
      expect.objectContaining({ data: fichaDemo }),
    );

    cierre.next({ ...fichaDemo, nombre: 'Luis Editado', telefono: '988777666' });
    f.detectChanges();
    expect(f.nativeElement.querySelector('h1')?.textContent).toContain('Luis Editado');
    expect(f.nativeElement.querySelector('a.telefono')?.getAttribute('href')).toBe('tel:988777666');
  });

  it('permite reintentar tras un error en la ficha o en el historial', () => {
    const f = TestBed.createComponent(ClienteFicha);
    http
      .expectOne('/api/n/prueba/clientes/7')
      .flush({}, { status: 503, statusText: 'Service Unavailable' });
    f.detectChanges();

    const alertaFicha = f.nativeElement.querySelector('[role="alert"]') as HTMLElement;
    expect(alertaFicha.textContent).toContain('No pudimos completar la solicitud.');
    alertaFicha.querySelector('button')?.click();

    http.expectOne('/api/n/prueba/clientes/7').flush(fichaDemo);
    http
      .expectOne((r) => r.url === '/api/n/prueba/reservas')
      .flush({}, { status: 503, statusText: 'Service Unavailable' });
    f.detectChanges();

    const alertaHist = f.nativeElement.querySelector('[role="alert"]') as HTMLElement;
    expect(alertaHist.textContent).toContain('No pudimos completar la solicitud.');
    alertaHist.querySelector('button')?.click();

    http
      .expectOne((r) => r.url === '/api/n/prueba/reservas')
      .flush({ contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 });
    f.detectChanges();
    expect(f.nativeElement.textContent).toContain(
      'Este cliente no registra citas en el último año.',
    );
  });

  it('ClienteEditarDialogo valida y envía PATCH /api/n/prueba/clientes/:id', () => {
    const cerrar = vi.fn();
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      imports: [ClienteEditarDialogo],
      providers: [
        { provide: MAT_DIALOG_DATA, useValue: fichaDemo },
        { provide: MatDialogRef, useValue: { close: cerrar, disableClose: false } },
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    prepararNegocio('ADMIN');

    const dialogo = TestBed.createComponent(ClienteEditarDialogo);
    dialogo.detectChanges();

    dialogo.componentInstance.formulario.setValue({ nombre: '   ', telefono: 'abc' });
    dialogo.componentInstance.guardar();
    http.expectNone('/api/n/prueba/clientes/7');

    dialogo.componentInstance.formulario.setValue({
      nombre: '  Luis Huamán Actualizado  ',
      telefono: '987654321',
    });
    dialogo.componentInstance.guardar();
    const req = http.expectOne('/api/n/prueba/clientes/7');
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual({
      nombre: 'Luis Huamán Actualizado',
      telefono: '987654321',
    });
    const respuesta: ClienteDto = {
      id: 7,
      nombre: 'Luis Huamán Actualizado',
      telefono: '987654321',
      activo: true,
    };
    req.flush(respuesta);
    expect(cerrar).toHaveBeenCalledWith(respuesta);
  });
});
