import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { Subject } from 'rxjs';
import { usuarioNegocio, prepararNegocio } from '../../core/negocio/negocio-prueba';
import { ConfirmarEstadoDatos } from '../../shared/confirmar-estado-dialogo';
import { SuPlan } from './su-plan';

const planPrueba = {
  plan: 'PLUS' as const,
  modalidad: 'PRUEBA' as const,
  estado: 'EN_PRUEBA' as const,
  operativa: true,
  pruebaFin: '2026-12-03T05:00:00Z',
  cancelada: false,
  diasRestantes: 3,
  limiteBarberos: 5,
  funciones: ['AGENDA', 'EQUIPO'],
};

describe('SuPlan', () => {
  let http: HttpTestingController;
  let cierre: Subject<unknown>;
  const dialogos = { open: vi.fn() };

  beforeEach(() => {
    cierre = new Subject();
    dialogos.open.mockReset().mockReturnValue({ afterClosed: () => cierre });
    TestBed.configureTestingModule({
      imports: [SuPlan],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: MatDialog, useValue: dialogos },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const negocio = prepararNegocio();
    negocio.actualizarSesion({ ...usuarioNegocio('ADMIN'), rolNegocio: 'PROPIETARIO' });
  });
  afterEach(() => http.verify());

  it('presenta días, fecha de Lima, límite y funciones que devuelve la API', () => {
    const fixture = TestBed.createComponent(SuPlan);
    http.expectOne('/api/n/prueba/suscripcion').flush(planPrueba);
    fixture.detectChanges();
    const texto = fixture.nativeElement.textContent as string;
    expect(texto).toContain('Prueba gratis: quedan 3 días');
    expect(texto).toContain('03/12/2026');
    expect(texto).toContain('Límite de barberos activos: 5');
    expect(texto).toContain('Agenda');
    expect(texto).toContain('Equipo e invitaciones');
    expect(texto).toContain('Cómo pagar');
  });

  it('solicita confirmación antes de cancelar y recarga el estado confirmado por el servidor', () => {
    const fixture = TestBed.createComponent(SuPlan);
    http.expectOne('/api/n/prueba/suscripcion').flush(planPrueba);
    fixture.componentInstance.cancelar();
    expect(dialogos.open).toHaveBeenCalledTimes(1);
    const datos = dialogos.open.mock.calls[0][1].data as ConfirmarEstadoDatos;
    expect(datos.titulo).toBe('No renovar el plan');
    datos.cambiar().subscribe();
    http
      .expectOne('/api/n/prueba/suscripcion/cancelacion')
      .flush(null, { status: 204, statusText: 'No Content' });
    cierre.next(true);
    cierre.complete();
    http
      .expectOne('/api/n/prueba/suscripcion')
      .flush({ ...planPrueba, cancelada: true });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('No se renovará; activa hasta el');
    expect(fixture.nativeElement.querySelector('button')?.textContent ?? '').not.toContain('No renovar');
  });

  it('da un mensaje específico cuando el servidor deniega el acceso', () => {
    const fixture = TestBed.createComponent(SuPlan);
    http.expectOne('/api/n/prueba/suscripcion').flush(
      { detail: 'No tiene permisos.' },
      { status: 403, statusText: 'Forbidden' },
    );
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain(
      'Su rol no puede consultar esta suscripción',
    );
  });
  it('en gracia y sin renovación muestra la fecha de fin de la gracia, no la del periodo vencido', () => {
    const fixture = TestBed.createComponent(SuPlan);
    http.expectOne('/api/n/prueba/suscripcion').flush({
      ...planPrueba,
      modalidad: 'PAGADA',
      estado: 'EN_GRACIA',
      pruebaFin: undefined,
      periodoFin: '2026-11-28T05:00:00Z',
      graciaFin: '2026-12-01T05:00:00Z',
      cancelada: true,
    });
    fixture.detectChanges();
    const texto = fixture.nativeElement.textContent as string;
    expect(texto).toContain('No se renovará; periodo de gracia hasta el');
    expect(texto).toContain('01/12/2026');
    expect(texto).not.toContain('28/11/2026');
  });
});
