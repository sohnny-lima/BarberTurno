import { BreakpointObserver } from '@angular/cdk/layout';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { of } from 'rxjs';
import { NegocioActual } from '../../core/negocio/negocio-actual';
import { prepararNegocio } from '../../core/negocio/negocio-prueba';
import { Barberos } from './barberos';

describe('Administración de barberos', () => {
  let http: HttpTestingController;
  const dialogos = { open: vi.fn() };

  beforeEach(() => {
    dialogos.open.mockReset().mockReturnValue({ afterClosed: () => of(false) });
    TestBed.configureTestingModule({
      imports: [Barberos],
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

  it('explica qué hacer cuando no hay barberos y permite abrir el alta', () => {
    const fixture = TestBed.createComponent(Barberos);
    http.expectOne('/api/n/prueba/barberos?incluirInactivos=false').flush([]);
    fixture.detectChanges();

    const vacio = (fixture.nativeElement as HTMLElement).querySelector('app-estado-contenido');
    expect(vacio?.querySelector('.titulo')?.textContent).toBe('No hay barberos activos');
    expect(vacio?.textContent).toContain(
      'Agregue a quienes atienden o revise los desactivados con «Mostrar inactivos». Cada barbero activo necesita un horario.',
    );

    const boton = vacio?.querySelector('button') as HTMLButtonElement | null;
    expect(boton?.textContent?.trim()).toBe('Nuevo barbero');
    boton?.click();
    expect(dialogos.open).toHaveBeenCalledTimes(1);
  });

  it('no muestra el botón de alta en el estado vacío cuando la barbería está en solo lectura', () => {
    TestBed.inject(NegocioActual).marcarSuspendido();
    const fixture = TestBed.createComponent(Barberos);
    http.expectOne('/api/n/prueba/barberos?incluirInactivos=false').flush([]);
    fixture.detectChanges();

    const vacio = (fixture.nativeElement as HTMLElement).querySelector('app-estado-contenido');
    expect(vacio?.querySelector('.titulo')?.textContent).toBe('No hay barberos activos');
    expect(vacio?.querySelector('button')).toBeNull();
  });

  it('con «Mostrar inactivos» y sin registros invita a crear el primero', () => {
    const fixture = TestBed.createComponent(Barberos);
    http.expectOne('/api/n/prueba/barberos?incluirInactivos=false').flush([]);
    fixture.componentInstance.cargar(true);
    http.expectOne('/api/n/prueba/barberos?incluirInactivos=true').flush([]);
    fixture.detectChanges();
    const vacio = (fixture.nativeElement as HTMLElement).querySelector('app-estado-contenido');
    expect(vacio?.querySelector('.titulo')?.textContent).toBe('Aún no hay barberos');
    expect(vacio?.textContent).toContain(
      'Agregue a quienes atienden. Cada barbero necesita un horario para que aparezcan horas libres.',
    );
  });
  it('recarga la lista si cambió la foto aunque el formulario se cancele', () => {
    const fixture = TestBed.createComponent(Barberos);
    http.expectOne('/api/n/prueba/barberos?incluirInactivos=false').flush([]);
    dialogos.open.mockReturnValue({
      afterClosed: () => of(false),
      componentInstance: { fotoCambiada: () => true },
    });
    fixture.componentInstance.editar({
      id: 2,
      nombre: 'Ficticio A',
      especialidad: 'Corte',
      activo: true,
    });
    http.expectOne('/api/n/prueba/barberos?incluirInactivos=false').flush([]);
  });
});
