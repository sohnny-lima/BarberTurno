import { BreakpointObserver } from '@angular/cdk/layout';
import { registerLocaleData } from '@angular/common';
import localeEsPe from '@angular/common/locales/es-PE';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { of } from 'rxjs';
import { NegocioActual } from '../../core/negocio/negocio-actual';
import { prepararNegocio } from '../../core/negocio/negocio-prueba';
import { Servicios } from './servicios';

registerLocaleData(localeEsPe);

describe('Administración de servicios', () => {
  let http: HttpTestingController;
  const dialogos = { open: vi.fn() };

  beforeEach(() => {
    dialogos.open.mockReset().mockReturnValue({ afterClosed: () => of(false) });
    TestBed.configureTestingModule({
      imports: [Servicios],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: BreakpointObserver, useValue: { observe: () => of({ matches: true }) } },
        { provide: MatDialog, useValue: dialogos },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    prepararNegocio('ADMIN');
  });

  afterEach(() => {
    http.verify();
  });

  it('explica cómo empezar cuando no hay servicios y abre el diálogo de alta', () => {
    const fixture = TestBed.createComponent(Servicios);
    http.expectOne('/api/n/prueba/servicios?incluirInactivos=false').flush([]);
    fixture.detectChanges();

    const vacio = (fixture.nativeElement as HTMLElement).querySelector('app-estado-contenido');
    expect(vacio?.querySelector('.titulo')?.textContent).toBe('No hay servicios activos');
    expect(vacio?.textContent).toContain(
      'Cree un servicio o revise los desactivados con «Mostrar inactivos». Sus clientes solo pueden reservar servicios activos.',
    );

    const boton = vacio?.querySelector('button') as HTMLButtonElement | null;
    expect(boton?.textContent?.trim()).toBe('Nuevo servicio');
    boton?.click();
    expect(dialogos.open).toHaveBeenCalledTimes(1);
  });

  it('oculta el botón de acción del estado vacío cuando la barbería está en solo lectura', () => {
    TestBed.inject(NegocioActual).marcarSuspendido();
    const fixture = TestBed.createComponent(Servicios);
    http.expectOne('/api/n/prueba/servicios?incluirInactivos=false').flush([]);
    fixture.detectChanges();

    const vacio = (fixture.nativeElement as HTMLElement).querySelector('app-estado-contenido');
    expect(vacio?.querySelector('.titulo')?.textContent).toBe('No hay servicios activos');
    expect(vacio?.querySelector('button')).toBeNull();
  });

  it('con «Mostrar inactivos» y sin registros invita a crear el primero', () => {
    const fixture = TestBed.createComponent(Servicios);
    http.expectOne('/api/n/prueba/servicios?incluirInactivos=false').flush([]);
    fixture.componentInstance.cargar(true);
    http.expectOne('/api/n/prueba/servicios?incluirInactivos=true').flush([]);
    fixture.detectChanges();
    const vacio = (fixture.nativeElement as HTMLElement).querySelector('app-estado-contenido');
    expect(vacio?.querySelector('.titulo')?.textContent).toBe('Aún no hay servicios');
    expect(vacio?.textContent).toContain(
      'Cree su primer servicio con su precio y duración. Sus clientes solo pueden reservar servicios activos.',
    );
  });
});
