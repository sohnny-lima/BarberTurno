import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { prepararNegocio } from '../../core/negocio/negocio-prueba';
import { SuscripcionApi } from '../../core/api/suscripcion-api';

describe('SuscripcionApi', () => {
  let http: HttpTestingController;
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    prepararNegocio();
  });
  afterEach(() => http.verify());

  it('consulta y cancela la suscripción dentro del ámbito del negocio', () => {
    const api = TestBed.inject(SuscripcionApi);
    api.consultar().subscribe();
    const consulta = http.expectOne('/api/n/prueba/suscripcion');
    expect(consulta.request.method).toBe('GET');
    consulta.flush({ estado: 'PILOTO' });
    api.cancelar().subscribe();
    const cancelacion = http.expectOne('/api/n/prueba/suscripcion/cancelacion');
    expect(cancelacion.request.method).toBe('POST');
    expect(cancelacion.request.body).toBeNull();
    cancelacion.flush(null, { status: 204, statusText: 'No Content' });
  });

  it('usa las rutas y cuerpos documentados para administración de plataforma', () => {
    const api = TestBed.inject(SuscripcionApi);
    api.consultarPlataforma(21).subscribe();
    http.expectOne('/api/plataforma/negocios/21/suscripcion').flush({ pagos: [] });
    api.iniciarPrueba(21).subscribe();
    const prueba = http.expectOne('/api/plataforma/negocios/21/suscripcion/prueba');
    expect(prueba.request.method).toBe('POST');
    expect(prueba.request.body).toBeNull();
    prueba.flush({ estado: 'EN_PRUEBA' });
    api.cambiarPlan(21, 'PRO').subscribe();
    const cambio = http.expectOne('/api/plataforma/negocios/21/suscripcion');
    expect(cambio.request.method).toBe('PATCH');
    expect(cambio.request.body).toEqual({ plan: 'PRO' });
    cambio.flush({ plan: 'PRO' });
    const pago = { plan: 'PLUS' as const, meses: 2, medio: 'YAPE' as const, referencia: 'op-123' };
    api.registrarPago(21, pago).subscribe();
    const registro = http.expectOne('/api/plataforma/negocios/21/suscripcion/pagos');
    expect(registro.request.method).toBe('POST');
    expect(registro.request.body).toEqual(pago);
    registro.flush({ estado: 'ACTIVA' });
  });
});
