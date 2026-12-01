import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { MARCA } from '../../core/marca/marca';
import { CatalogoPlanesDto } from '../../core/modelos/planes';
import { ParaBarberias } from './para-barberias';

const CATALOGO_ABIERTO: CatalogoPlanesDto = {
  registroAbierto: true,
  diasPrueba: 7,
  planes: [
    {
      codigo: 'PLUS',
      nombre: 'Plus',
      precioCentimos: 4000,
      moneda: 'PEN',
      limiteBarberos: 5,
      funciones: ['RESERVAS_WEB', 'AGENDA', 'CLIENTES', 'REPORTES', 'EXPORTAR_EXCEL', 'EQUIPO'],
    },
    {
      codigo: 'PRO',
      nombre: 'Pro',
      precioCentimos: 7990,
      moneda: 'PEN',
      limiteBarberos: 15,
      funciones: [
        'RESERVAS_WEB',
        'AGENDA',
        'CLIENTES',
        'REPORTES',
        'EXPORTAR_EXCEL',
        'EQUIPO',
        'WHATSAPP',
      ],
    },
  ],
};

describe('ParaBarberias', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [ParaBarberias],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
  });

  it('cargarPlanes_catalogoAbierto_renderizaCabeceraAnclasCapturasTablaPreguntasYContacto', () => {
    const fixture = TestBed.createComponent(ParaBarberias);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Cargando planes y precios…');

    http.expectOne('/api/planes').flush(CATALOGO_ABIERTO);
    fixture.detectChanges();

    const elemento = fixture.nativeElement as HTMLElement;
    expect(elemento.querySelectorAll('h1')).toHaveLength(1);
    expect(elemento.textContent).toContain('BarberIA');
    expect(elemento.querySelector('.presentacion .etiqueta')?.textContent?.trim()).toBe(
      MARCA.eslogan,
    );
    expect(elemento.textContent).toContain(
      'Organice su agenda, administre su equipo y permita que sus clientes reserven en línea.',
    );
    const sinEslogan = elemento.cloneNode(true) as HTMLElement;
    sinEslogan.querySelector('.presentacion .etiqueta')?.remove();
    expect(sinEslogan.textContent).not.toMatch(/\b(tu|tus|te)\b/i);
    expect(elemento.querySelector('h1')?.textContent?.trim()).toBe('Más citas. Menos desorden.');
    expect(elemento.textContent).not.toContain('Nombre provisional');

    // Enlaces de cabecera y anclas obligatorias.
    expect(elemento.querySelector('a[href="/"]')?.textContent?.trim()).toBe('Busco una barbería');
    expect(elemento.querySelector('a[href="/ingresar"]')?.textContent?.trim()).toBe('Ingresar');
    expect(elemento.querySelector('a[href="/registro-negocio"]')?.textContent?.trim()).toBe(
      'Empezar prueba gratis',
    );
    for (const id of ['funciones', 'demostracion', 'precios', 'preguntas', 'contacto']) {
      expect(elemento.querySelector(`#${id}`)).not.toBeNull();
      expect(elemento.querySelector(`a[href="#${id}"]`)).not.toBeNull();
    }

    // Demostración: 8 capturas reales con lazy, width, height y nota de datos ficticios.
    const imagenes = Array.from(elemento.querySelectorAll<HTMLImageElement>('#demostracion img'));
    expect(imagenes).toHaveLength(8);
    for (const img of imagenes) {
      expect(img.getAttribute('loading')).toBe('lazy');
      expect(Number(img.getAttribute('width'))).toBeGreaterThan(0);
      expect(Number(img.getAttribute('height'))).toBeGreaterThan(0);
      expect((img.getAttribute('alt') ?? '').length).toBeGreaterThan(10);
    }
    expect(elemento.querySelector('#demostracion')?.textContent).toContain(
      'Capturas reales con datos ficticios de demostración',
    );

    // Tabla de precios accesible con caption, scope, precios en soles y Pro sin botón de compra.
    const tabla = elemento.querySelector('#precios table') as HTMLTableElement;
    expect(tabla).not.toBeNull();
    expect(tabla.querySelector('caption')?.textContent?.trim().length).toBeGreaterThan(5);
    expect(tabla.querySelectorAll('th[scope="col"]').length).toBe(4);
    expect(tabla.querySelectorAll('th[scope="row"]').length).toBeGreaterThanOrEqual(14);
    expect(tabla.textContent).toContain('S/0');
    expect(tabla.textContent).toContain('7 días sin tarjeta');
    expect(tabla.textContent).toMatch(/S\/\s*40[.,]00/);
    expect(tabla.textContent).toMatch(/S\/\s*79[.,]90/);
    expect(tabla.textContent).toContain('Hasta 5');
    expect(tabla.textContent).toContain('Hasta 15');
    expect(tabla.textContent).toContain('Próximamente');
    expect(tabla.textContent).toContain('Disponible pronto');

    const celdaAccionPro = tabla.querySelector('.fila-acciones-plan td[data-plan="PRO"]');
    expect(celdaAccionPro?.querySelector('a, button')).toBeNull();
    expect(celdaAccionPro?.textContent?.trim()).toBe('Disponible pronto');

    // Contacto sin canales configurados y pie legal.
    expect(elemento.querySelector('#contacto')?.textContent).toContain(
      'Pronto publicaremos nuestros canales de atención',
    );
    expect(elemento.querySelector('a[href="/terminos"]')?.textContent?.trim()).toBe('Términos');
    expect(elemento.querySelector('a[href="/privacidad"]')?.textContent?.trim()).toBe('Privacidad');
  });

  it('cargarPlanes_registroCerrado_sustituyeBotonDePruebaPorAviso', () => {
    const fixture = TestBed.createComponent(ParaBarberias);
    fixture.detectChanges();

    http.expectOne('/api/planes').flush({
      ...CATALOGO_ABIERTO,
      registroAbierto: false,
    });
    fixture.detectChanges();

    const elemento = fixture.nativeElement as HTMLElement;
    expect(elemento.textContent).toContain('El alta de nuevas barberías abrirá pronto');
    expect(elemento.querySelector('a[href="/registro-negocio"]')).toBeNull();
  });

  it('registro_mientrasCargaOConError_noOfreceElAltaNiAfirmaQueEstaCerrada', () => {
    const fixture = TestBed.createComponent(ParaBarberias);
    fixture.detectChanges();

    const elemento = fixture.nativeElement as HTMLElement;
    expect(elemento.querySelector('a[href="/registro-negocio"]')).toBeNull();
    expect(elemento.textContent).not.toContain('El alta de nuevas barberías abrirá pronto');

    http
      .expectOne('/api/planes')
      .flush({ detail: 'Error temporal' }, { status: 503, statusText: 'Service Unavailable' });
    fixture.detectChanges();

    expect(elemento.querySelector('a[href="/registro-negocio"]')).toBeNull();
  });

  it('cargarPlanes_errorDeRed_muestraEstadoErrorYPermiteReintentar', () => {
    const fixture = TestBed.createComponent(ParaBarberias);
    fixture.detectChanges();

    http
      .expectOne('/api/planes')
      .flush({ detail: 'Error temporal' }, { status: 503, statusText: 'Service Unavailable' });
    fixture.detectChanges();

    const elemento = fixture.nativeElement as HTMLElement;
    expect(elemento.querySelector('#precios [role="alert"]')?.textContent).toContain(
      'No pudimos cargar los planes y precios.',
    );

    const botonReintentar = Array.from(
      elemento.querySelectorAll<HTMLButtonElement>('#precios button'),
    ).find((b) => b.textContent?.includes('Reintentar'));
    expect(botonReintentar).toBeDefined();
    botonReintentar!.click();
    fixture.detectChanges();

    http.expectOne('/api/planes').flush(CATALOGO_ABIERTO);
    fixture.detectChanges();

    expect(elemento.querySelector('#precios table')).not.toBeNull();
  });

  it('seleccionarPlanMovil_controlSegmentado_cambiaColumnaActivaEnMovil', () => {
    const fixture = TestBed.createComponent(ParaBarberias);
    fixture.detectChanges();
    http.expectOne('/api/planes').flush(CATALOGO_ABIERTO);
    fixture.detectChanges();

    const elemento = fixture.nativeElement as HTMLElement;
    const botones = Array.from(
      elemento.querySelectorAll<HTMLButtonElement>('.selector-plan-movil button'),
    );
    expect(botones).toHaveLength(3);

    botones[2].click();
    fixture.detectChanges();
    expect(fixture.componentInstance.planMovil()).toBe('PRO');
    expect(botones[2].getAttribute('aria-pressed')).toBe('true');
    expect(
      elemento.querySelector('th[data-plan="PRO"]')?.classList.contains('plan-activo-movil'),
    ).toBe(true);
  });
});
