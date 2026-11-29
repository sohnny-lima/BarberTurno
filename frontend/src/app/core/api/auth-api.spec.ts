import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { prepararNegocio } from '../negocio/negocio-prueba';
import { AuthApi } from './auth-api';

describe('AuthApi recuperación de acceso', () => {
  let api: AuthApi;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), AuthApi],
    });
    prepararNegocio();
    http = TestBed.inject(HttpTestingController);
    api = TestBed.inject(AuthApi);
  });

  afterEach(() => http.verify());

  it('solicitarRecuperacion publica solo el correo y acepta 202 vacío', () => {
    let completado = false;
    api.solicitarRecuperacion('cliente@ejemplo.test').subscribe(() => (completado = true));
    const solicitud = http.expectOne('/api/auth/recuperacion');
    expect(solicitud.request.method).toBe('POST');
    expect(solicitud.request.body).toEqual({ correo: 'cliente@ejemplo.test' });
    solicitud.flush(null, { status: 202, statusText: 'Accepted' });
    expect(completado).toBe(true);
  });

  it('validarRecuperacion presenta el token al POST público exacto', () => {
    api.validarRecuperacion('A'.repeat(43)).subscribe();
    const solicitud = http.expectOne('/api/auth/recuperacion/validar');
    expect(solicitud.request.method).toBe('POST');
    expect(solicitud.request.body).toEqual({ token: 'A'.repeat(43) });
    solicitud.flush(null, { status: 204, statusText: 'No Content' });
  });

  it('confirmarRecuperacion entrega token y propuesta sin datos adicionales', () => {
    api.confirmarRecuperacion('B'.repeat(43), 'NuevaClave123').subscribe();
    const solicitud = http.expectOne('/api/auth/recuperacion/confirmar');
    expect(solicitud.request.method).toBe('POST');
    expect(solicitud.request.body).toEqual({
      token: 'B'.repeat(43),
      password: 'NuevaClave123',
    });
    solicitud.flush(null, { status: 204, statusText: 'No Content' });
  });
});
