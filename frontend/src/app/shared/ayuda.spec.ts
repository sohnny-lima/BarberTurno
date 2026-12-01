import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { prepararNegocio, usuarioNegocio } from '../core/negocio/negocio-prueba';
import { SesionService } from '../core/auth/sesion-service';
import { NegocioActual } from '../core/negocio/negocio-actual';
import { PantallaAyuda } from '../core/ayuda/ayuda-textos';
import { Ayuda } from './ayuda';
import { CabeceraPagina } from './cabecera-pagina';

describe('Ayuda breve en línea', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    const negocio = prepararNegocio('ADMIN');
    negocio.actualizarSesion({ ...negocio.usuario()!, rolNegocio: 'PROPIETARIO' });
  });
  afterEach(() => TestBed.inject(HttpTestingController).verify());
  function crear(pantalla: PantallaAyuda = 'agenda') {
    const f = TestBed.createComponent(Ayuda);
    f.componentRef.setInput('pantalla', pantalla);
    f.detectChanges();
    return f;
  }
  it('abre y cierra sin persistir, con aria-controls y aria-expanded', () => {
    const f = crear();
    const boton = f.nativeElement.querySelector('button') as HTMLButtonElement;
    const panel = f.nativeElement.querySelector('section') as HTMLElement;
    expect(boton.textContent).toContain('Ayuda');
    expect(boton.getAttribute('aria-controls')).toBe(panel.id);
    expect(boton.getAttribute('aria-expanded')).toBe('false');
    expect(panel.hidden).toBe(true);
    boton.click();
    f.detectChanges();
    expect(boton.getAttribute('aria-expanded')).toBe('true');
    expect(panel.hidden).toBe(false);
    expect(panel.querySelectorAll('li')).toHaveLength(3);
    boton.click();
    f.detectChanges();
    expect(panel.hidden).toBe(true);
    f.destroy();
    expect(crear().componentInstance.abierta()).toBe(false);
  });
  it('Escape desde el enlace cierra y devuelve el foco al botón', () => {
    const f = crear();
    const boton = f.nativeElement.querySelector('button') as HTMLButtonElement;
    boton.click();
    f.detectChanges();
    const enlace = f.nativeElement.querySelector('a') as HTMLAnchorElement;
    enlace.focus();
    enlace.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    f.detectChanges();
    expect(f.componentInstance.abierta()).toBe(false);
    expect(document.activeElement).toBe(boton);
    expect(boton.getAttribute('aria-expanded')).toBe('false');
  });
  it('enlaza una sección visible para el rol y conserva el papel cliente', () => {
    const f = crear();
    expect(f.nativeElement.querySelector('a').getAttribute('href')).toBe('/n/prueba/clientes');
    const negocio = TestBed.inject(NegocioActual);
    negocio.seleccionar('prueba', 'CLIENTE');
    negocio.cargar().subscribe();
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/n/prueba/sesion').flush({ rol: 'CLIENTE' });
    http.expectOne('/api/n/prueba/negocio').flush({ nombre: 'Ficticia' });
    f.componentRef.setInput('pantalla', 'misCitas');
    f.detectChanges();
    expect(f.nativeElement.querySelector('a').getAttribute('href')).toBe(
      '/n/prueba/reservar?papel=cliente',
    );
  });
  it('Escape ya atendido por otra capa, o fuera de la ayuda, no la cierra ni mueve el foco', () => {
    const f = crear();
    const boton = f.nativeElement.querySelector('button') as HTMLButtonElement;
    boton.click();
    f.detectChanges();
    const externo = document.createElement('button');
    document.body.append(externo);
    externo.focus();
    externo.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    expect(document.activeElement).toBe(externo);
    const atendido = new KeyboardEvent('keydown', {
      key: 'Escape',
      bubbles: true,
      cancelable: true,
    });
    atendido.preventDefault();
    boton.dispatchEvent(atendido);
    f.detectChanges();
    expect(f.componentInstance.abierta()).toBe(true);
    expect(document.activeElement).toBe(externo);
    externo.remove();
  });
  it('sin ficha en esta barbería no enlaza a Mis citas; la plataforma ve la ayuda de Reservar', () => {
    const sesion = TestBed.inject(SesionService);
    const http = TestBed.inject(HttpTestingController);
    sesion.cargar().subscribe();
    http.expectOne('/api/auth/sesion').flush(usuarioNegocio('CLIENTE'));
    prepararNegocio(null);
    const f = crear('reservar');
    expect(f.componentInstance.rol()).toBe('CLIENTE');
    expect(f.nativeElement.querySelector('button')).not.toBeNull();
    expect(f.componentInstance.enlace()).toBeNull();
    sesion.cargar().subscribe();
    http
      .expectOne('/api/auth/sesion')
      .flush({ ...usuarioNegocio(null), rolPlataforma: 'ADMIN_PLATAFORMA' });
    f.detectChanges();
    expect(f.componentInstance.rol()).toBe('CLIENTE');
    expect(f.componentInstance.enlace()).toBeNull();
    expect(f.nativeElement.querySelector('button')).not.toBeNull();
    f.componentRef.setInput('pantalla', 'plataforma');
    f.detectChanges();
    expect(f.componentInstance.rol()).toBe('ADMIN_PLATAFORMA');
  });
  it('no ofrece ayuda de otra función y cierra al cambiar pantalla o rol', () => {
    const f = crear();
    f.componentInstance.abierta.set(true);
    f.componentRef.setInput('pantalla', 'clientes');
    f.detectChanges();
    expect(f.componentInstance.abierta()).toBe(false);
    f.componentInstance.abierta.set(true);
    const negocio = TestBed.inject(NegocioActual);
    negocio.actualizarSesion({ ...negocio.usuario()!, rol: 'BARBERO', rolNegocio: 'BARBERO' });
    f.detectChanges();
    expect(f.nativeElement.querySelector('button')).toBeNull();
  });
  it('genera controles únicos e integra opcionalmente la ayuda en la cabecera', () => {
    const a = crear(),
      b = crear();
    expect(a.componentInstance.panelId).not.toBe(b.componentInstance.panelId);
    const f = TestBed.createComponent(CabeceraPagina);
    f.componentRef.setInput('titulo', 'Clientes');
    f.detectChanges();
    expect(f.nativeElement.querySelector('bt-ayuda')).toBeNull();
    f.componentRef.setInput('ayuda', 'clientes');
    f.detectChanges();
    expect(f.nativeElement.querySelector('h1').textContent).toBe('Clientes');
    expect(f.nativeElement.querySelector('bt-ayuda button')).not.toBeNull();
  });
});
