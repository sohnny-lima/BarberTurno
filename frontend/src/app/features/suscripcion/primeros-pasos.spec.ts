import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { prepararNegocio } from '../../core/negocio/negocio-prueba';
import { PrimerosPasos } from './primeros-pasos';

describe('PrimerosPasos', () => {
  let http: HttpTestingController;
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [PrimerosPasos],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    http = TestBed.inject(HttpTestingController);
    prepararNegocio();
  });
  afterEach(() => http.verify());

  it('marca como listos solo los pasos confirmados por servicios, horarios, equipo y página pública', () => {
    const fixture = TestBed.createComponent(PrimerosPasos);
    http
      .expectOne('/api/n/prueba/servicios?incluirInactivos=false')
      .flush([{ id: 1, nombre: 'Corte ficticio', activo: true }]);
    http.expectOne('/api/n/prueba/barberos?incluirInactivos=true').flush([
      { id: 17, nombre: 'Barbero ficticio', activo: true },
      { id: 18, nombre: 'Barbero inactivo', activo: false },
    ]);
    http.expectOne('/api/n/prueba/negocio').flush({
      slug: 'prueba',
      nombre: 'Barbería ficticia',
      horizonteDias: 30,
      anticipacionCambioClienteMin: 120,
      limiteReservasActivas: 3,
      confirmacionManual: false,
    });
    http.expectOne('/api/n/prueba/suscripcion').flush({
      estado: 'EN_PRUEBA',
      diasRestantes: 6,
    });
    http
      .expectOne('/api/n/prueba/barberos/17/jornadas')
      .flush([{ diaSemana: 1, horaInicio: '09:00', horaFin: '18:00' }]);
    fixture.detectChanges();
    expect(fixture.componentInstance.serviciosListos()).toBe(true);
    expect(fixture.componentInstance.barberosListos()).toBe(true);
    expect(fixture.componentInstance.horariosListos()).toBe(true);
    expect(fixture.componentInstance.enlaceListo()).toBe(true);
    expect(fixture.nativeElement.textContent).toContain('Su prueba gratis continúa por 6 días.');
    expect(fixture.nativeElement.querySelector('a[href$="/n/prueba"]')).not.toBeNull();
    expect(fixture.nativeElement.textContent).toContain('Administrar horarios');
  });

  it.each([
    { caso: 'sin servicios activos', servicioActivo: false, barberoActivo: true, jornadas: 1 },
    { caso: 'sin barberos activos', servicioActivo: true, barberoActivo: false, jornadas: 1 },
    { caso: 'sin horarios', servicioActivo: true, barberoActivo: true, jornadas: 0 },
  ])('no da por listo el enlace  (V2-CIERRE)', ({ servicioActivo, barberoActivo, jornadas }) => {
    const fixture = TestBed.createComponent(PrimerosPasos);
    http
      .expectOne('/api/n/prueba/servicios?incluirInactivos=false')
      .flush([{ id: 1, nombre: 'Corte ficticio', activo: servicioActivo }]);
    http
      .expectOne('/api/n/prueba/barberos?incluirInactivos=true')
      .flush([{ id: 17, nombre: 'Barbero ficticio', activo: barberoActivo }]);
    http.expectOne('/api/n/prueba/negocio').flush({ slug: 'prueba', nombre: 'Barbería ficticia' });
    http.expectOne('/api/n/prueba/suscripcion').flush({ estado: 'PILOTO' });
    if (barberoActivo) {
      http
        .expectOne('/api/n/prueba/barberos/17/jornadas')
        .flush(jornadas ? [{ diaSemana: 1, horaInicio: '09:00', horaFin: '18:00' }] : []);
    }
    fixture.detectChanges();
    expect(fixture.componentInstance.enlaceListo()).toBe(false);
  });

  it('conserva pasos pendientes cuando las respuestas confirman listas vacías', () => {
    const fixture = TestBed.createComponent(PrimerosPasos);
    http.expectOne('/api/n/prueba/servicios?incluirInactivos=false').flush([]);
    http.expectOne('/api/n/prueba/barberos?incluirInactivos=true').flush([]);
    http.expectOne('/api/n/prueba/negocio').flush({
      slug: 'prueba',
      nombre: 'Barbería ficticia',
      horizonteDias: 30,
      anticipacionCambioClienteMin: 120,
      limiteReservasActivas: 3,
      confirmacionManual: false,
    });
    http.expectOne('/api/n/prueba/suscripcion').flush({ estado: 'PILOTO' });
    fixture.detectChanges();
    expect(fixture.componentInstance.serviciosListos()).toBe(false);
    expect(fixture.componentInstance.barberosListos()).toBe(false);
    expect(fixture.componentInstance.horariosListos()).toBe(false);
    // V2-CIERRE: sin servicios, barberos ni horarios la página pública aún no recibe reservas.
    expect(fixture.componentInstance.enlaceListo()).toBe(false);
    expect(fixture.nativeElement.textContent).toContain(
      'Disponible cuando tenga servicios, barberos y horarios.',
    );
    const pasos = [...fixture.nativeElement.querySelectorAll('ol h3')].map((h: Element) =>
      h.textContent?.trim(),
    );
    expect(pasos).toEqual([
      'Configure sus servicios',
      'Agregue barberos',
      'Defina los horarios',
      'Comparta su página de reservas',
    ]);
  });
});
