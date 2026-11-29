import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { InicioPublico } from './inicio-publico';

describe('InicioPublico', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      imports: [InicioPublico],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    localStorage.clear();
  });

  it('muestra un único h1, atributos del campo, pasos de explicación, enlaces y una sola acción principal sin última barbería', () => {
    const fixture = TestBed.createComponent(InicioPublico);
    fixture.detectChanges();
    const elemento = fixture.nativeElement as HTMLElement;

    http.expectNone(() => true);
    expect(elemento.querySelector('.tarjeta-retorno')).toBeNull();

    const encabezadosH1 = elemento.querySelectorAll('h1');
    expect(encabezadosH1).toHaveLength(1);
    expect(encabezadosH1[0].textContent?.trim()).toBe('Encontrar su barbería');
    expect(elemento.querySelector('.titulo-movil')).toBeNull();

    const etiqueta = elemento.querySelector('mat-label');
    expect(etiqueta?.textContent?.trim()).toBe('Enlace o nombre de la barbería');

    const campo = elemento.querySelector('input[matInput]') as HTMLInputElement;
    expect(campo.getAttribute('autocomplete')).toBe('off');
    expect(campo.getAttribute('enterkeyhint')).toBe('go');

    const principales = elemento.querySelectorAll('[mat-flat-button]');
    expect(principales).toHaveLength(1);
    expect(principales[0].textContent?.trim()).toBe('Buscar');

    expect(elemento.querySelector('a[href="/ingresar"]')?.textContent?.trim()).toBe('Ingresar');
    expect(elemento.querySelector('a[href="/registro"]')?.textContent?.trim()).toBe('Crear cuenta');
    expect(elemento.querySelector('a[href="/privacidad"]')?.textContent?.trim()).toBe('Privacidad');

    // Angular elimina el espacio entre los dos span: se leen por separado el número y el texto.
    const textosPasos = Array.from(elemento.querySelectorAll('.pasos li')).map(
      (li) =>
        li.querySelector('[aria-hidden="true"]')?.textContent?.trim() +
        ' ' +
        li.querySelector('span:not([aria-hidden])')?.textContent?.trim(),
    );
    expect(textosPasos).toEqual([
      '1 Pida el enlace a su barbería',
      '2 Elija servicio, barbero y hora',
      '3 Reciba la confirmación',
    ]);
  });

  it('muestra la tarjeta de retorno cuando existe ultima-barberia y la consulta pública responde, pasando Buscar a secundaria', () => {
    localStorage.setItem('barberturno.ultima-barberia', 'sur');
    const fixture = TestBed.createComponent(InicioPublico);
    fixture.detectChanges();

    http
      .expectOne((r) => r.url === '/api/n/sur/negocio')
      .flush({ slug: 'sur', nombre: 'Barbería Sur' });
    fixture.detectChanges();

    const elemento = fixture.nativeElement as HTMLElement;
    const retorno = elemento.querySelector('.tarjeta-retorno') as HTMLElement;
    expect(retorno).not.toBeNull();
    expect(retorno.textContent).toContain('Barbería Sur');

    const enlaceVolver = retorno.querySelector('a[mat-flat-button]') as HTMLAnchorElement;
    expect(enlaceVolver.textContent?.trim()).toBe('Volver a Barbería Sur');
    expect(enlaceVolver.getAttribute('href')).toBe('/n/sur/reservar');

    const principales = elemento.querySelectorAll('[mat-flat-button]');
    expect(principales).toHaveLength(1);
    expect(principales[0]).toBe(enlaceVolver);

    const botonBuscar = elemento.querySelector('button[type="submit"]') as HTMLButtonElement;
    expect(botonBuscar.hasAttribute('mat-stroked-button')).toBe(true);
  });

  it('el envío del formulario no recarga la página (evento nativo cancelado)', () => {
    const fixture = TestBed.createComponent(InicioPublico);
    fixture.detectChanges();
    const formulario = fixture.nativeElement.querySelector('form') as HTMLFormElement;
    const evento = new Event('submit', { cancelable: true });
    formulario.dispatchEvent(evento);
    expect(evento.defaultPrevented).toBe(true);
  });

  it('oculta la tarjeta de retorno si la consulta de ultima-barberia falla', () => {
    localStorage.setItem('barberturno.ultima-barberia', 'sur');
    const fixture = TestBed.createComponent(InicioPublico);
    fixture.detectChanges();

    http
      .expectOne((r) => r.url === '/api/n/sur/negocio')
      .flush({ detail: 'No encontrado.' }, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();

    const elemento = fixture.nativeElement as HTMLElement;
    expect(elemento.querySelector('.tarjeta-retorno')).toBeNull();
    expect(elemento.querySelectorAll('[mat-flat-button]')).toHaveLength(1);
    expect(elemento.querySelector('[role="alert"]')).toBeNull();
  });

  it('consulta la barbería por nombre corto o enlace, muestra estado de carga, guarda ultima-barberia y navega a reservar', () => {
    const router = TestBed.inject(Router);
    const navegar = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    const fixture = TestBed.createComponent(InicioPublico);
    fixture.detectChanges();
    const pagina = fixture.componentInstance;

    pagina.barberia.setValue('https://ejemplo.test/n/barberturno/reservar');
    pagina.buscar();
    fixture.detectChanges();

    const boton = fixture.nativeElement.querySelector('button[type="submit"]') as HTMLButtonElement;
    expect(pagina.buscando()).toBe(true);
    expect(boton.disabled).toBe(true);
    expect(boton.textContent?.trim()).toBe('Buscando…');
    expect(fixture.nativeElement.querySelector('form').getAttribute('aria-busy')).toBe('true');

    // Un clic en el botón desactivado no dispara un segundo envío en la interfaz.
    boton.click();
    const peticion = http.expectOne((r) => r.url === '/api/n/barberturno/negocio');
    peticion.flush({ slug: 'barberturno', nombre: 'BarberTurno' });
    fixture.detectChanges();

    expect(pagina.buscando()).toBe(false);
    expect(boton.disabled).toBe(false);
    expect(localStorage.getItem('barberturno.ultima-barberia')).toBe('barberturno');
    expect(navegar).toHaveBeenCalledWith(['/n', 'barberturno', 'reservar']);
  });

  it('cancela la consulta en vuelo si se vuelve a enviar otra búsqueda', () => {
    const router = TestBed.inject(Router);
    const navegar = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    const fixture = TestBed.createComponent(InicioPublico);
    fixture.detectChanges();
    const pagina = fixture.componentInstance;

    pagina.barberia.setValue('sur');
    pagina.buscar();
    const primera = http.expectOne((r) => r.url === '/api/n/sur/negocio');
    expect(primera.cancelled).toBe(false);

    pagina.barberia.setValue('barberturno');
    pagina.buscar();
    expect(primera.cancelled).toBe(true);
    expect(pagina.buscando()).toBe(true);

    const segunda = http.expectOne((r) => r.url === '/api/n/barberturno/negocio');
    segunda.flush({ slug: 'barberturno', nombre: 'BarberTurno' });

    expect(pagina.buscando()).toBe(false);
    expect(navegar).toHaveBeenCalledExactlyOnceWith(['/n', 'barberturno', 'reservar']);
  });

  it('muestra el error en el campo cuando la barbería no existe (404) o el texto no es un enlace válido', () => {
    const router = TestBed.inject(Router);
    const navegar = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    const fixture = TestBed.createComponent(InicioPublico);
    fixture.detectChanges();
    const pagina = fixture.componentInstance;

    pagina.barberia.setValue('Texto sin formato valido');
    pagina.buscar();
    fixture.detectChanges();

    http.expectNone(() => true);
    expect(fixture.nativeElement.querySelector('mat-error')?.textContent?.trim()).toBe(
      'No encontramos esa barbería. Revise el enlace que le dieron.',
    );

    pagina.barberia.setValue('no-existe');
    pagina.buscar();
    http
      .expectOne((r) => r.url === '/api/n/no-existe/negocio')
      .flush({ detail: 'No encontrado.' }, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();

    expect(pagina.barberia.hasError('noEncontrada')).toBe(true);
    expect(fixture.nativeElement.querySelector('mat-error')?.textContent?.trim()).toBe(
      'No encontramos esa barbería. Revise el enlace que le dieron.',
    );
    expect(navegar).not.toHaveBeenCalled();
  });

  it('muestra error de consulta ante un fallo de red o del servidor', () => {
    const fixture = TestBed.createComponent(InicioPublico);
    fixture.detectChanges();
    const pagina = fixture.componentInstance;

    pagina.barberia.setValue('barberturno');
    pagina.buscar();
    http
      .expectOne((r) => r.url === '/api/n/barberturno/negocio')
      .flush({ detail: 'Error temporal.' }, { status: 503, statusText: 'Service Unavailable' });
    fixture.detectChanges();

    expect(pagina.buscando()).toBe(false);
    expect(pagina.barberia.hasError('red')).toBe(true);
    expect(fixture.nativeElement.querySelector('mat-error')?.textContent?.trim()).toBe(
      'No pudimos consultar la barbería. Intente nuevamente.',
    );
  });
});
