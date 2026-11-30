import { BreakpointObserver } from '@angular/cdk/layout';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { NegocioActual } from '../../core/negocio/negocio-actual';
import { prepararNegocio } from '../../core/negocio/negocio-prueba';
import { Equipo } from './equipo';

describe('Equipo de la barbería (estado vacío)', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [Equipo],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: BreakpointObserver, useValue: { observe: () => of({ matches: true }) } },
        { provide: MatDialog, useValue: { open: vi.fn() } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    prepararNegocio('ADMIN');
  });

  afterEach(() => {
    http.verify();
  });

  it('muestra título, explicación y enlace a invitaciones cuando no hay integrantes visibles', () => {
    const fixture = TestBed.createComponent(Equipo);
    http.expectOne('/api/n/prueba/equipo').flush([]);
    fixture.detectChanges();

    const vacio = (fixture.nativeElement as HTMLElement).querySelector('app-estado-contenido');
    expect(vacio?.querySelector('.titulo')?.textContent).toBe('Aún no hay personas en el equipo');
    expect(vacio?.textContent).toContain(
      'Invite a encargados o barberos para que accedan con su propia cuenta.',
    );
    const enlace = vacio?.querySelector('a');
    expect(enlace?.textContent?.trim()).toBe('Invitar');
    expect(enlace?.getAttribute('href')).toBe('/n/prueba/invitaciones');
  });

  it('oculta la acción de invitar en el estado vacío cuando la barbería está en solo lectura', () => {
    TestBed.inject(NegocioActual).marcarSuspendido();
    const fixture = TestBed.createComponent(Equipo);
    http.expectOne('/api/n/prueba/equipo').flush([]);
    fixture.detectChanges();

    const vacio = (fixture.nativeElement as HTMLElement).querySelector('app-estado-contenido');
    expect(vacio?.querySelector('.titulo')?.textContent).toBe('Aún no hay personas en el equipo');
    expect(vacio?.querySelector('a')).toBeNull();
  });
});
