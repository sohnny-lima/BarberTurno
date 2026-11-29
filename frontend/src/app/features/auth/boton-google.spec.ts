import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { BotonGoogle } from './boton-google';

describe('Botón reutilizable de Google', () => {
  let http: HttpTestingController;
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [BotonGoogle],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('queda oculto si el proveedor está deshabilitado', () => {
    const fixture = TestBed.createComponent(BotonGoogle);
    fixture.detectChanges();
    http.expectOne('/api/auth/proveedores').flush({ google: false });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('a')).toBeNull();
    expect(fixture.nativeElement.querySelector('.separador-google')).toBeNull();
  });

  it('queda oculto si falla la consulta', () => {
    const fixture = TestBed.createComponent(BotonGoogle);
    fixture.detectChanges();
    http.expectOne('/api/auth/proveedores').flush({}, { status: 503, statusText: 'Unavailable' });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('a')).toBeNull();
    expect(fixture.nativeElement.querySelector('.separador-google')).toBeNull();
  });

  it('en un navegador interno avisa en lugar del enlace, solo si Google está habilitado', () => {
    vi.spyOn(navigator, 'userAgent', 'get').mockReturnValue('Mozilla/5.0 Instagram 300.0');
    const fixture = TestBed.createComponent(BotonGoogle);
    fixture.detectChanges();
    http.expectOne('/api/auth/proveedores').flush({ google: true });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('a')).toBeNull();
    expect(fixture.nativeElement.textContent).toContain('abra este enlace en Chrome');
    expect(fixture.nativeElement.querySelector('.separador-google')).toBeNull();
    vi.restoreAllMocks();
  });

  it('incluye el returnUrl codificado en el enlace', () => {
    const fixture = TestBed.createComponent(BotonGoogle);
    fixture.componentInstance.returnUrl = '/n/prueba/reservar?reprogramar=7';
    fixture.detectChanges();
    http.expectOne('/api/auth/proveedores').flush({ google: true });
    fixture.detectChanges();
    const enlace = fixture.nativeElement.querySelector('a') as HTMLAnchorElement;
    expect(fixture.nativeElement.querySelector('.separador-google')?.textContent).toContain(
      'o con su correo',
    );
    expect(enlace.getAttribute('href')).toBe(
      '/oauth2/authorization/google?returnUrl=%2Fn%2Fprueba%2Freservar%3Freprogramar%3D7',
    );
  });

  it('descarta returnUrl absoluto y comienza con una ruta interna', () => {
    const fixture = TestBed.createComponent(BotonGoogle);
    fixture.componentInstance.returnUrl = '//sitio-ajeno/prueba';
    fixture.detectChanges();
    http.expectOne('/api/auth/proveedores').flush({ google: true });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('a').getAttribute('href')).toContain('returnUrl');
  });
});
