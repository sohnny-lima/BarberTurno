import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { Restablecer } from './restablecer';

describe('Restablecer contraseña', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('valida el fragmento, lo borra de la barra y presenta el éxito al confirmar', () => {
    TestBed.configureTestingModule({
      imports: [Restablecer],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { fragment: 'C'.repeat(43) } } },
      ],
    });
    const fixture = TestBed.createComponent(Restablecer);
    fixture.detectChanges();
    expect(window.location.hash).toBe('');
    const validacion = TestBed.inject(HttpTestingController).expectOne(
      '/api/auth/recuperacion/validar',
    );
    expect(validacion.request.body).toEqual({ token: 'C'.repeat(43) });
    validacion.flush(null, { status: 204, statusText: 'No Content' });
    fixture.detectChanges();
    fixture.componentInstance.formulario.setValue({
      password: 'NuevaClave123',
      confirmacion: 'NuevaClave123',
    });
    fixture.componentInstance.enviar();
    const confirmar = TestBed.inject(HttpTestingController).expectOne(
      '/api/auth/recuperacion/confirmar',
    );
    expect(confirmar.request.body).toEqual({
      token: 'C'.repeat(43),
      password: 'NuevaClave123',
    });
    confirmar.flush(null, { status: 204, statusText: 'No Content' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain(
      'Su contraseña se cambió. Ingrese con la nueva.',
    );
    expect(fixture.nativeElement.querySelector('a[href="/ingresar"]')).not.toBeNull();
  });

  it('muestra el mensaje exacto y no presenta el formulario para un enlace inválido', () => {
    TestBed.configureTestingModule({
      imports: [Restablecer],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { fragment: 'D'.repeat(43) } } },
      ],
    });
    const fixture = TestBed.createComponent(Restablecer);
    fixture.detectChanges();
    TestBed.inject(HttpTestingController)
      .expectOne('/api/auth/recuperacion/validar')
      .flush({ codigo: 'ENLACE_NO_VALIDO' }, { status: 400, statusText: 'Bad Request' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Este enlace ya no sirve. Pida uno nuevo.');
    expect(fixture.nativeElement.querySelector('form')).toBeNull();
    expect(fixture.nativeElement.querySelector('a[href="/recuperar"]')).not.toBeNull();
  });

  it('no consulta cuando el fragmento está vacío', () => {
    TestBed.configureTestingModule({
      imports: [Restablecer],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { fragment: null } } },
      ],
    });
    const fixture = TestBed.createComponent(Restablecer);
    fixture.detectChanges();
    TestBed.inject(HttpTestingController).expectNone('/api/auth/recuperacion/validar');
    expect(fixture.nativeElement.textContent).toContain('Este enlace ya no sirve. Pida uno nuevo.');
  });

  it('no consulta cuando el fragmento no tiene formato de token', () => {
    TestBed.configureTestingModule({
      imports: [Restablecer],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { fragment: 'token-corto' } } },
      ],
    });
    const fixture = TestBed.createComponent(Restablecer);
    fixture.detectChanges();
    TestBed.inject(HttpTestingController).expectNone('/api/auth/recuperacion/validar');
    expect(fixture.nativeElement.textContent).toContain('Este enlace ya no sirve. Pida uno nuevo.');
  });

  it('no presenta un fallo de red como un enlace vencido', () => {
    TestBed.configureTestingModule({
      imports: [Restablecer],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { fragment: 'E'.repeat(43) } } },
      ],
    });
    const fixture = TestBed.createComponent(Restablecer);
    fixture.detectChanges();
    TestBed.inject(HttpTestingController)
      .expectOne('/api/auth/recuperacion/validar')
      .flush({ detail: 'Error interno.' }, { status: 500, statusText: 'Server Error' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain(
      'No pudimos comprobar el enlace. Intente nuevamente.',
    );
    expect(fixture.nativeElement.textContent).not.toContain('Este enlace ya no sirve.');
  });
});
