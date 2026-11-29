import { MARCA } from '../../core/marca/marca';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter, Router } from '@angular/router';
import { Registro } from './registro';

describe('Formulario de registro', () => {
  let fixture: ComponentFixture<Registro>;
  let pagina: Registro;
  let http: HttpTestingController;
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Registro],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: { queryParamMap: convertToParamMap({ returnUrl: '/n/prueba/reservar' }) },
          },
        },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(Registro);
    pagina = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);
    vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    fixture.detectChanges();
  });
  afterEach(() => {
    http
      .match((r) => r.url.endsWith('/negocio'))
      .forEach((peticion) => peticion.flush({ slug: 'prueba', nombre: 'BarberTurno Centro' }));
    http.match('/api/auth/proveedores').forEach((peticion) => peticion.flush({ google: false }));
    http.verify();
    sessionStorage.clear();
  });
  function rellenar() {
    pagina.formulario.setValue({
      nombre: 'Cliente ficticio',
      correo: 'registro@ejemplo.test',
      telefono: '999000000',
      password: 'Ficticia12345',
      confirmacion: 'Ficticia12345',
      aceptaPrivacidad: true,
    });
  }
  it('muestra el nombre público de la barbería de retorno', () => {
    expect(fixture.nativeElement.textContent).toContain('Reservando en prueba');
    http
      .expectOne((r) => r.url === '/api/n/prueba/negocio')
      .flush({ slug: 'prueba', nombre: 'BarberTurno Centro' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Reservando en BarberTurno Centro');
  });
  it('conserva el nombre corto cuando falla la consulta pública', () => {
    http
      .expectOne((r) => r.url === '/api/n/prueba/negocio')
      .flush({ detail: 'No encontrado.' }, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Reservando en prueba');
    expect(fixture.nativeElement.querySelector('[role=alert]')).toBeNull();
  });
  it('muestra la ayuda de contraseña conforme a RN-25', () => {
    const ayuda = fixture.nativeElement.querySelector('.ayuda') as HTMLElement;
    expect(ayuda.textContent?.trim()).toBe(
      'De 8 a 72 caracteres, máximo 72 bytes, con letra y dígito.',
    );
  });
  it('mantiene un único título visible en móvil, la ayuda asociada y el enlace normal de privacidad', () => {
    expect(fixture.nativeElement.querySelectorAll('h1')).toHaveLength(1);
    expect(fixture.nativeElement.querySelector('.titulo-movil')).toBeNull();
    const enlace = fixture.nativeElement.querySelector('.privacidad a');
    expect(enlace.textContent.trim()).toBe(
      'Leer el aviso de privacidad (Ley 29733; abre otra pestaña)',
    );
    expect(enlace.getAttribute('target')).toBe('_blank');
    expect(enlace.getAttribute('rel')).toBe('noopener');
    expect(enlace.hasAttribute('mat-button')).toBe(false);
    expect(
      fixture.nativeElement
        .querySelector('[formControlName=password]')
        .getAttribute('aria-describedby'),
    ).toContain('ayuda-password');
    expect(fixture.nativeElement.querySelector('.marca-barberturno').textContent.trim()).toBe(
      MARCA.nombre,
    );
  });
  it('exige consentimiento antes de enviar', () => {
    rellenar();
    pagina.formulario.controls.aceptaPrivacidad.setValue(false);
    pagina.enviar();
    expect(pagina.formulario.controls.aceptaPrivacidad.hasError('required')).toBe(true);
    http.expectNone('/api/n/prueba/registro');
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Debe aceptar el aviso de privacidad.');
  });
  it('exige confirmación coincidente y asocia el error al campo', () => {
    rellenar();
    pagina.formulario.controls.confirmacion.setValue('Otra123456');
    pagina.enviar();
    expect(pagina.formulario.hasError('confirmacion')).toBe(true);
    http.expectNone('/api/n/prueba/registro');
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('#error-confirmacion')?.textContent).toContain(
      'Las contraseñas deben coincidir.',
    );
    expect(
      fixture.nativeElement
        .querySelector('[formControlName=confirmacion]')
        .getAttribute('aria-describedby'),
    ).toContain('error-confirmacion');
  });
  it('muestra errores del servidor por campo y permite corregirlos', async () => {
    rellenar();
    pagina.enviar();
    http.expectOne('/api/n/prueba/registro').flush(
      {
        detail: 'Revise los datos.',
        errores: [
          { campo: 'telefono', mensaje: 'Debe tener nueve dígitos.' },
          { campo: 'password', mensaje: 'Debe incluir una mayúscula.' },
          { campo: 'password', mensaje: 'Debe incluir un número.' },
        ],
      },
      { status: 400, statusText: 'Bad Request' },
    );
    fixture.detectChanges();
    await fixture.whenStable();
    expect(pagina.formulario.controls.telefono.getError('servidor')).toBe(
      'Debe tener nueve dígitos.',
    );
    expect(fixture.nativeElement.querySelectorAll('mat-error').length).toBeGreaterThanOrEqual(2);
    expect(fixture.nativeElement.textContent).toContain(
      'Debe incluir una mayúscula. Debe incluir un número.',
    );
    pagina.formulario.controls.telefono.setValue('999000001');
    pagina.formulario.controls.password.setValue('Corregida12345');
    pagina.formulario.controls.confirmacion.setValue('Corregida12345');
    expect(pagina.formulario.valid).toBe(true);
    expect(pagina.cargando()).toBe(false);
  });
  it('envía solo el DTO, evita doble envío y navega tras el 201', () => {
    const borrador = JSON.stringify({
      slug: 'prueba',
      papel: 'PERSONAL',
      servicioId: 1,
      preferencia: null,
      fecha: '2026-11-29',
      inicio: '2026-11-29T10:00:00-05:00',
      barberoId: 2,
    });
    sessionStorage.setItem('barberturno.reserva', borrador);
    rellenar();
    pagina.enviar();
    pagina.enviar();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('button[type=submit]').disabled).toBe(true);
    const peticion = http.expectOne('/api/n/prueba/registro');
    expect(peticion.request.body).not.toHaveProperty('confirmacion');
    expect(peticion.request.body.aceptaPrivacidad).toBe(true);
    peticion.flush(
      {
        id: 1,
        nombre: 'Cliente ficticio',
        correo: 'registro@ejemplo.test',
        rol: 'CLIENTE',
        debeCambiarPassword: false,
      },
      { status: 201, statusText: 'Created' },
    );
    expect(TestBed.inject(Router).navigateByUrl).toHaveBeenCalledWith('/n/prueba/reservar');
    expect(sessionStorage.getItem('barberturno.reserva')).toBe(borrador);
    expect(pagina.cargando()).toBe(false);
  });
  it('correo duplicado aparece junto al correo', () => {
    rellenar();
    pagina.enviar();
    http
      .expectOne('/api/n/prueba/registro')
      .flush(
        { codigo: 'CORREO_DUPLICADO', detail: 'El correo ya está registrado.' },
        { status: 409, statusText: 'Conflict' },
      );
    expect(pagina.formulario.controls.correo.getError('servidor')).toBe(
      'El correo ya está registrado.',
    );
  });
});

describe('Registro sin barbería explícita', () => {
  afterEach(() => {
    const http = TestBed.inject(HttpTestingController);
    http
      .match((r) => r.url.endsWith('/negocio'))
      .forEach((peticion) => peticion.flush({ slug: 'prueba', nombre: 'BarberTurno Centro' }));
    http.match('/api/auth/proveedores').forEach((peticion) => peticion.flush({ google: false }));
    http.verify();
    localStorage.clear();
  });
  it.each([
    null,
    '/negocios',
    '//sitio-ajeno/n/sur/reservar',
    'https://ejemplo.test/n/sur/reservar',
  ])('no usa una barbería implícita con retorno %s', (returnUrl) => {
    TestBed.configureTestingModule({
      imports: [Registro],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: { queryParamMap: convertToParamMap(returnUrl ? { returnUrl } : {}) },
          },
        },
      ],
    });
    const fixture = TestBed.createComponent(Registro);
    fixture.detectChanges();
    fixture.componentInstance.enviar();
    expect(fixture.nativeElement.querySelector('form')).toBeNull();
    expect(fixture.nativeElement.textContent).toContain(
      'Las cuentas se crean desde la página de su barbería.',
    );
    expect(fixture.nativeElement.textContent).toContain(
      '¿Tiene una invitación? Abra el enlace que le enviaron.',
    );
    TestBed.inject(HttpTestingController).expectNone((r) => r.url.endsWith('/negocio'));
    TestBed.inject(HttpTestingController).expectNone(() => true);
  });
  it('ofrece la última barbería y valida un slug o enlace sin buscar un directorio', () => {
    localStorage.setItem('barberturno.ultima-barberia', 'sur');
    TestBed.configureTestingModule({
      imports: [Registro],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { queryParamMap: convertToParamMap({}) } },
        },
      ],
    });
    const router = TestBed.inject(Router);
    const navegar = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    const fixture = TestBed.createComponent(Registro);
    fixture.detectChanges();
    const pagina = fixture.componentInstance;
    expect(fixture.nativeElement.textContent).toContain('Ir a sur');
    expect(fixture.nativeElement.querySelector('mat-label').textContent).toContain(
      'Enlace o nombre de la barbería',
    );
    const abrir = Array.from<HTMLButtonElement>(
      fixture.nativeElement.querySelectorAll('button'),
    ).find((boton) => boton.textContent.includes('Abrir barbería')) as HTMLButtonElement;
    expect(abrir.disabled).toBe(true);
    pagina.barberia.setValue('Nombre Invalido');
    fixture.detectChanges();
    expect(abrir.disabled).toBe(true);
    pagina.barberia.setValue('https://ejemplo.test/n/sur/reservar');
    fixture.detectChanges();
    expect(abrir.disabled).toBe(false);
    abrir.click();
    expect(navegar).toHaveBeenCalledWith(['/n', 'sur', 'reservar']);
  });
});

describe('Retorno del registro a la barbería', () => {
  afterEach(() => {
    const http = TestBed.inject(HttpTestingController);
    http
      .match((r) => r.url.endsWith('/negocio'))
      .forEach((peticion) => peticion.flush({ slug: 'prueba', nombre: 'BarberTurno Centro' }));
    http.match('/api/auth/proveedores').forEach((peticion) => peticion.flush({ google: false }));
    http.verify();
    sessionStorage.clear();
  });
  it('usa el papel del returnUrl y conserva el borrador al seleccionarlo', () => {
    sessionStorage.setItem(
      'barberturno.reserva',
      JSON.stringify({
        slug: 'prueba',
        papel: 'CLIENTE',
        servicioId: 1,
        preferencia: null,
        fecha: '2026-11-29',
        inicio: '2026-11-29T10:00:00-05:00',
        barberoId: 2,
      }),
    );
    TestBed.configureTestingModule({
      imports: [Registro],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: {
              queryParamMap: convertToParamMap({
                returnUrl: '/n/prueba/reservar?papel=cliente',
              }),
            },
          },
        },
      ],
    });
    const router = TestBed.inject(Router);
    const navegar = vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
    const fixture = TestBed.createComponent(Registro);
    fixture.detectChanges();
    const pagina = fixture.componentInstance;
    expect(pagina.papelRegistro).toBe('CLIENTE');
    expect(TestBed.inject(Router).serializeUrl(pagina.urlVolverReserva!)).toBe(
      '/n/prueba/reservar?papel=cliente',
    );
    const volver = fixture.nativeElement.querySelector('a') as HTMLAnchorElement;
    expect(volver.getAttribute('href')).toBe('/n/prueba/reservar?papel=cliente');
    pagina.formulario.setValue({
      nombre: 'Cliente ficticio',
      correo: 'registro-cliente@ejemplo.test',
      telefono: '999000000',
      password: 'Ficticia12345',
      confirmacion: 'Ficticia12345',
      aceptaPrivacidad: true,
    });
    pagina.enviar();
    TestBed.inject(HttpTestingController).expectOne('/api/n/prueba/registro').flush(
      {
        id: 2,
        nombre: 'Cliente ficticio',
        correo: 'registro-cliente@ejemplo.test',
        rol: 'CLIENTE',
        debeCambiarPassword: false,
      },
      { status: 201, statusText: 'Created' },
    );
    expect(navegar).toHaveBeenCalledWith('/n/prueba/reservar?papel=cliente');
    expect(sessionStorage.getItem('barberturno.reserva')).not.toBeNull();
  });
  it('prioriza el cambio obligatorio de contraseña sobre el returnUrl', () => {
    TestBed.configureTestingModule({
      imports: [Registro],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: {
              queryParamMap: convertToParamMap({ returnUrl: '/n/prueba/reservar' }),
            },
          },
        },
      ],
    });
    const navegar = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    const fixture = TestBed.createComponent(Registro);
    fixture.detectChanges();
    const pagina = fixture.componentInstance;
    pagina.formulario.setValue({
      nombre: 'Cliente ficticio',
      correo: 'registro-cliente@ejemplo.test',
      telefono: '999000000',
      password: 'Ficticia12345',
      confirmacion: 'Ficticia12345',
      aceptaPrivacidad: true,
    });
    pagina.enviar();
    TestBed.inject(HttpTestingController).expectOne('/api/n/prueba/registro').flush(
      {
        id: 2,
        nombre: 'Cliente ficticio',
        correo: 'registro-cliente@ejemplo.test',
        rol: 'CLIENTE',
        debeCambiarPassword: true,
      },
      { status: 201, statusText: 'Created' },
    );
    expect(navegar).toHaveBeenCalledWith('/cambiar-password');
  });
});
