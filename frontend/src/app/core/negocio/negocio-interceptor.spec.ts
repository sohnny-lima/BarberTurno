import { HttpClient, HttpContext, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { CONSULTA_PUBLICA_NEGOCIO } from './negocio-actual';
import { negocioInterceptor } from './negocio-interceptor';

describe('Interceptor de negocio para consulta pública', () => {
  let http: HttpClient;
  let peticiones: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([negocioInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpClient);
    peticiones = TestBed.inject(HttpTestingController);
  });

  afterEach(() => peticiones.verify());

  it('deja salir el GET exacto con token y sin cabecera de papel', () => {
    http
      .get('/api/n/sur/negocio', {
        context: new HttpContext().set(CONSULTA_PUBLICA_NEGOCIO, true),
        headers: { 'X-BT-Papel': 'CLIENTE' },
      })
      .subscribe();

    const peticion = peticiones.expectOne('/api/n/sur/negocio');
    expect(peticion.request.headers.has('X-BT-Papel')).toBe(false);
    peticion.flush({ slug: 'sur', nombre: 'Barbería Sur' });
  });

  it('no envía el GET si falta el token', () => {
    http.get('/api/n/sur/negocio').subscribe();

    peticiones.expectNone('/api/n/sur/negocio');
  });

  it.each([
    ['POST', '/api/n/sur/negocio'],
    ['GET', '/api/n/sur/reservas'],
  ] as const)('no envía %s %s aunque tenga el token', (metodo, url) => {
    const context = new HttpContext().set(CONSULTA_PUBLICA_NEGOCIO, true);
    const peticion =
      metodo === 'POST'
        ? http.post(url, {}, { context })
        : http.get(url, { context });
    peticion.subscribe();

    peticiones.expectNone(url);
  });
});
