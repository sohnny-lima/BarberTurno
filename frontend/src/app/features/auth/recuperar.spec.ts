import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { Recuperar } from './recuperar';

describe('Recuperar acceso', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());
  const proveedores = (recuperacionCorreo: boolean) =>
    TestBed.inject(HttpTestingController)
      .match('/api/auth/proveedores')
      .forEach((p) => p.flush({ google: false, recuperacionCorreo }));

  it('prefill correo desde el query param y presenta siempre el mensaje neutral tras 202', () => {
    TestBed.configureTestingModule({
      imports: [Recuperar],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: { queryParamMap: convertToParamMap({ correo: 'cliente@ejemplo.test' }) },
          },
        },
      ],
    });
    const fixture = TestBed.createComponent(Recuperar);
    fixture.detectChanges();
    proveedores(true);
    fixture.detectChanges();
    expect(fixture.componentInstance.formulario.controls.correo.value).toBe('cliente@ejemplo.test');
    fixture.componentInstance.enviar();
    const solicitud = TestBed.inject(HttpTestingController).expectOne('/api/auth/recuperacion');
    expect(solicitud.request.body).toEqual({ correo: 'cliente@ejemplo.test' });
    solicitud.flush(null, { status: 202, statusText: 'Accepted' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain(
      'Si ese correo tiene una cuenta, le enviamos un enlace para crear una contraseña nueva. Revise también el correo no deseado. El enlace vence en 30 minutos.',
    );
    expect(fixture.nativeElement.querySelector('[role="status"]')).not.toBeNull();
  });

  it('no envía un correo con formato inválido', () => {
    TestBed.configureTestingModule({
      imports: [Recuperar],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    const fixture = TestBed.createComponent(Recuperar);
    fixture.detectChanges();
    proveedores(true);
    fixture.detectChanges();
    fixture.componentInstance.formulario.controls.correo.setValue('correo-invalido');
    fixture.componentInstance.enviar();
    TestBed.inject(HttpTestingController).expectNone('/api/auth/recuperacion');
    expect(fixture.componentInstance.formulario.invalid).toBe(true);
  });
  it('sin proveedor de correo explica que no está disponible y no muestra el formulario', () => {
    TestBed.configureTestingModule({
      imports: [Recuperar],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    const fixture = TestBed.createComponent(Recuperar);
    fixture.detectChanges();
    proveedores(false);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain(
      'La recuperación de contraseña por correo todavía no está disponible.',
    );
    expect(fixture.nativeElement.querySelector('form')).toBeNull();
  });
  it('mientras se consulta el servidor no muestra el formulario ni envía nada', () => {
    TestBed.configureTestingModule({
      imports: [Recuperar],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    const fixture = TestBed.createComponent(Recuperar);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('form')).toBeNull();
    expect(fixture.nativeElement.textContent).not.toContain('Le enviaremos un enlace');
    fixture.componentInstance.formulario.controls.correo.setValue('cliente@ejemplo.test');
    fixture.componentInstance.enviar();
    TestBed.inject(HttpTestingController).expectNone('/api/auth/recuperacion');
    proveedores(false);
  });
});
