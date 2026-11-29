import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { SesionService } from '../../core/auth/sesion-service';
import { proponerSlugDesdeNombre, RegistroNegocio } from './registro-negocio';

describe('RegistroNegocio', () => {
  let fixture: ComponentFixture<RegistroNegocio>;
  let pagina: RegistroNegocio;
  let http: HttpTestingController;
  let router: Router;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [RegistroNegocio],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();

    fixture = TestBed.createComponent(RegistroNegocio);
    pagina = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    vi.spyOn(router, 'navigate').mockResolvedValue(true);
    fixture.detectChanges();
  });

  afterEach(() => {
    http.verify();
  });

  function rellenarValido() {
    pagina.formulario.controls.nombreNegocio.setValue('Barbería El Sillón');
    pagina.formulario.controls.nombre.setValue('Dueño Ficticio');
    pagina.formulario.controls.correo.setValue('dueno@ejemplo.test');
    pagina.formulario.controls.telefono.setValue('999111222');
    pagina.formulario.controls.password.setValue('ClaveFicticia123');
    pagina.formulario.controls.aceptaTerminos.setValue(true);
  }

  it('proponerSlugDesdeNombre_conTildesEspaciosYMayusculas_generaSlugCanonico', () => {
    expect(proponerSlugDesdeNombre('Barbería Kusi & Salón')).toBe('barberia-kusi-salon');
    expect(proponerSlugDesdeNombre('  El Corte Clásico 2026  ')).toBe('el-corte-clasico-2026');
  });

  it('nombreNegocio_alEscribir_proponeSlugAutomaticamenteYRespetaEdicionManual', () => {
    pagina.formulario.controls.nombreNegocio.setValue('Barbería San Cristóbal');
    fixture.detectChanges();

    expect(pagina.formulario.controls.slug.value).toBe('barberia-san-cristobal');
    expect(fixture.nativeElement.textContent).toContain(
      'Vista previa: /n/barberia-san-cristobal',
    );

    // Si el dueño edita el slug manualmente, ya no se sobrescribe al cambiar el nombre.
    pagina.formulario.controls.slug.setValue('san-cristobal-centro');
    pagina.formulario.controls.nombreNegocio.setValue('Barbería San Cristóbal Renovada');
    fixture.detectChanges();

    expect(pagina.formulario.controls.slug.value).toBe('san-cristobal-centro');
    expect(fixture.nativeElement.textContent).toContain('Vista previa: /n/san-cristobal-centro');
  });

  it('enviar_datosValidosConTelefonoOpcionalVacio_recargaSesionYNavegaAPrimerosPasos', () => {
    rellenarValido();
    pagina.formulario.controls.telefono.setValue('');
    pagina.enviar();
    pagina.enviar(); // Evita doble envío mientras está cargando.

    const peticionAlta = http.expectOne('/api/registro-negocio');
    expect(peticionAlta.request.method).toBe('POST');
    expect(peticionAlta.request.body).toEqual({
      nombreNegocio: 'Barbería El Sillón',
      slug: 'barberia-el-sillon',
      nombre: 'Dueño Ficticio',
      correo: 'dueno@ejemplo.test',
      password: 'ClaveFicticia123',
      aceptaTerminos: true,
    });

    peticionAlta.flush(
      {
        slug: 'barberia-el-sillon',
        nombre: 'Barbería El Sillón',
        pruebaFin: '2026-10-05T14:00:00Z',
      },
      { status: 201, statusText: 'Created' },
    );

    const peticionSesion = http.expectOne('/api/auth/sesion');
    peticionSesion.flush({
      id: 45,
      nombre: 'Dueño Ficticio',
      correo: 'dueno@ejemplo.test',
      rol: 'ADMIN',
      rolNegocio: 'PROPIETARIO',
      debeCambiarPassword: false,
    });

    expect(TestBed.inject(SesionService).autenticado()).toBe(true);
    expect(router.navigate).toHaveBeenCalledWith(['/n', 'barberia-el-sillon', 'primeros-pasos']);
    expect(pagina.cargando()).toBe(false);
  });

  it('enviar_error409SlugDuplicado_muestraErrorEnCampoDireccionWeb', () => {
    rellenarValido();
    pagina.enviar();

    http.expectOne('/api/registro-negocio').flush(
      {
        codigo: 'SLUG_DUPLICADO',
        detail: 'La dirección web ya pertenece a otra barbería.',
      },
      { status: 409, statusText: 'Conflict' },
    );
    fixture.detectChanges();

    expect(pagina.formulario.controls.slug.getError('servidor')).toBe(
      'La dirección web ya pertenece a otra barbería.',
    );
    expect(fixture.nativeElement.textContent).toContain(
      'La dirección web ya pertenece a otra barbería.',
    );
  });

  it('enviar_error409CorreoDuplicado_muestraMensajeConEnlaceAIngresar', () => {
    rellenarValido();
    pagina.enviar();

    http.expectOne('/api/registro-negocio').flush(
      {
        codigo: 'CORREO_DUPLICADO',
        detail: 'Este correo ya tiene una cuenta registrada.',
      },
      { status: 409, statusText: 'Conflict' },
    );
    fixture.detectChanges();

    expect(pagina.correoDuplicado()).toBe(true);
    expect(pagina.formulario.controls.correo.getError('servidor')).toBe(
      'Este correo ya tiene una cuenta registrada.',
    );
    const enlaceIngresar = fixture.nativeElement.querySelector(
      'app-estado-contenido a[href="/ingresar"]',
    ) as HTMLAnchorElement | null;
    expect(enlaceIngresar).not.toBeNull();
    expect(enlaceIngresar?.textContent?.trim()).toBe('Ingresar con mi cuenta');
  });

  it.each([
    ['REGISTRO_CERRADO', 'El registro público está cerrado temporalmente.'],
    ['PRUEBA_YA_USADA', 'Esta cuenta ya utilizó su periodo de prueba gratis.'],
  ])('enviar_error409_%s_muestraMensajeDeConflicto', (codigo, detail) => {
    rellenarValido();
    pagina.enviar();

    http
      .expectOne('/api/registro-negocio')
      .flush({ codigo, detail }, { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[role="alert"]')?.textContent).toContain(detail);
  });

  it('enviar_error400Validacion_asignaErroresACamposCorrespondientes', () => {
    rellenarValido();
    pagina.enviar();

    http.expectOne('/api/registro-negocio').flush(
      {
        codigo: 'VALIDACION',
        detail: 'Revise los campos indicados.',
        errores: [
          { campo: 'password', mensaje: 'Debe incluir al menos una letra y un dígito.' },
          { campo: 'slug', mensaje: 'Dirección reservada.' },
        ],
      },
      { status: 400, statusText: 'Bad Request' },
    );
    fixture.detectChanges();

    expect(pagina.formulario.controls.password.getError('servidor')).toBe(
      'Debe incluir al menos una letra y un dígito.',
    );
    expect(pagina.formulario.controls.slug.getError('servidor')).toBe('Dirección reservada.');
  });
});
