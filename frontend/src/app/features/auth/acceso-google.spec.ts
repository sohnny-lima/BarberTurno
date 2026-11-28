import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter, Router } from '@angular/router';
import { AccesoGoogle } from './acceso-google';
import { SesionService } from '../../core/auth/sesion-service';

function configurar(resultado: string, returnUrl: string | null = null) {
  TestBed.configureTestingModule({
    imports: [AccesoGoogle],
    providers: [
      provideRouter([]),
      provideHttpClient(),
      provideHttpClientTesting(),
      {
        provide: ActivatedRoute,
        useValue: {
          snapshot: {
            queryParamMap: convertToParamMap({
              resultado,
              ...(returnUrl ? { returnUrl } : {}),
            }),
          },
        },
      },
    ],
  });
}

describe('Resultado del acceso con Google', () => {
  let http: HttpTestingController;
  afterEach(() => http?.verify());

  it('ok recarga la sesión y navega al returnUrl', () => {
    configurar('ok', '/n/prueba/reservar');
    http = TestBed.inject(HttpTestingController);
    const navegar = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    const sesion = TestBed.inject(SesionService);
    const cargar = vi.spyOn(sesion, 'cargar');
    const fixture = TestBed.createComponent(AccesoGoogle);
    fixture.detectChanges();
    http.expectOne('/api/auth/sesion').flush({
      id: 1,
      nombre: 'Google',
      correo: 'google@ejemplo.test',
      rol: 'CLIENTE',
      debeCambiarPassword: false,
    });
    expect(cargar).toHaveBeenCalled();
    expect(navegar).toHaveBeenCalledWith('/n/prueba/reservar');
  });

  it('completar registra teléfono y privacidad y navega', () => {
    configurar('completar', '/n/prueba/reservar');
    http = TestBed.inject(HttpTestingController);
    const navegar = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    const fixture = TestBed.createComponent(AccesoGoogle);
    fixture.detectChanges();
    http.expectOne('/api/auth/google/pendiente').flush({
      tipo: 'REGISTRO',
      correo: 'google@ejemplo.test',
      nombre: 'Google',
    });
    fixture.detectChanges();
    fixture.componentInstance.completar.setValue({
      telefono: '999000000',
      aceptaPrivacidad: true,
    });
    fixture.componentInstance.registrarGoogle();
    const peticion = http.expectOne('/api/n/prueba/registro/google');
    expect(peticion.request.body).toEqual({
      telefono: '999000000',
      aceptaPrivacidad: true,
    });
    peticion.flush(
      {
        id: 2,
        nombre: 'Google',
        correo: 'google@ejemplo.test',
        rol: 'CLIENTE',
        debeCambiarPassword: false,
      },
      { status: 201, statusText: 'Created' },
    );
    expect(navegar).toHaveBeenCalledWith('/n/prueba/reservar');
  });

  it('vincular con contraseña muestra el error del servidor', () => {
    configurar('vincular');
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(AccesoGoogle);
    fixture.detectChanges();
    http.expectOne('/api/auth/google/pendiente').flush({
      tipo: 'VINCULAR_CONTRASENA',
      correo: 'existente@ejemplo.test',
      nombre: 'Existente',
    });
    fixture.detectChanges();
    fixture.componentInstance.vincular.controls.password.setValue('Incorrecta');
    fixture.componentInstance.vincularGoogle();
    http
      .expectOne('/api/auth/google/vincular')
      .flush({ detail: 'La contraseña no coincide.' }, { status: 401, statusText: 'Unauthorized' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('La contraseña no coincide.');
  });

  it('confirmar sin sesión redirige a ingresar', () => {
    configurar('confirmar-vinculo', '/perfil');
    http = TestBed.inject(HttpTestingController);
    const navegar = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    TestBed.createComponent(AccesoGoogle).detectChanges();
    expect(navegar).toHaveBeenCalledWith(['/ingresar'], { queryParams: { returnUrl: '/perfil' } });
  });

  it('muestra caducado ante pendiente 404', () => {
    configurar('vincular');
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(AccesoGoogle);
    fixture.detectChanges();
    http
      .expectOne('/api/auth/google/pendiente')
      .flush({}, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('caducó');
  });
});
