import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { prepararNegocio } from '../../core/negocio/negocio-prueba';
import { AvisoSuscripcion } from './aviso-suscripcion';

describe('AvisoSuscripcion', () => {
  let http: HttpTestingController;
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [AvisoSuscripcion],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('consulta una vez para ADMIN y muestra el enlace al plan al acercarse el vencimiento', () => {
    prepararNegocio('ADMIN');
    const fixture = TestBed.createComponent(AvisoSuscripcion);
    fixture.detectChanges();
    http.expectOne('/api/n/prueba/suscripcion').flush({
      estado: 'EN_PRUEBA',
      diasRestantes: 3,
    });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Su prueba termina en 3 días.');
    expect(fixture.nativeElement.querySelector('a').textContent).toContain('Su plan');
    expect(fixture.nativeElement.querySelector('a').getAttribute('href')).toBe('/n/prueba/plan');
  });

  it('no consulta para un barbero ni presenta una banda', () => {
    prepararNegocio('BARBERO');
    const fixture = TestBed.createComponent(AvisoSuscripcion);
    fixture.detectChanges();
    http.expectNone('/api/n/prueba/suscripcion');
    expect(fixture.nativeElement.textContent.trim()).toBe('');
  });

  it('presenta vencimiento como riesgo y oculta los estados que no requieren aviso', () => {
    prepararNegocio('ADMIN');
    const fixture = TestBed.createComponent(AvisoSuscripcion);
    fixture.detectChanges();
    http.expectOne('/api/n/prueba/suscripcion').flush({ estado: 'VENCIDA' });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.riesgo')).not.toBeNull();
    expect(fixture.nativeElement.textContent).toContain('El panel está en solo lectura');
  });
  it('avisa de una mensualidad pagada que vence en tres días o menos, y no antes', () => {
    prepararNegocio('ADMIN');
    const fixture = TestBed.createComponent(AvisoSuscripcion);
    fixture.detectChanges();
    http.expectOne('/api/n/prueba/suscripcion').flush({ estado: 'ACTIVA', diasRestantes: 2 });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Su mensualidad vence en 2 días');
    expect(fixture.nativeElement.querySelector('.riesgo')).toBeNull();
  });
  it('no avisa de una mensualidad con más de tres días', () => {
    prepararNegocio('ADMIN');
    const fixture = TestBed.createComponent(AvisoSuscripcion);
    fixture.detectChanges();
    http.expectOne('/api/n/prueba/suscripcion').flush({ estado: 'ACTIVA', diasRestantes: 10 });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent.trim()).toBe('');
  });
});
