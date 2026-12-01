import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { NegocioActual } from '../core/negocio/negocio-actual';
import { prepararNegocio } from '../core/negocio/negocio-prueba';
import { ContactoWhatsApp, enlaceWhatsApp } from './contacto-whatsapp';

describe('Contacto público por WhatsApp', () => {
  it('codifica el saludo y el nombre sin enviar mensajes', () => {
    expect(enlaceWhatsApp('999111222', 'Elegant & Kusi')).toBe(
      'https://wa.me/51999111222?text=' + encodeURIComponent('Hola, Elegant & Kusi. '),
    );
  });
  it('incluye código, fecha y hora de Lima aunque el instante use otro desfase', () => {
    const enlace = enlaceWhatsApp('999111222', 'Elegant', {
      codigo: 'BT-42',
      inicio: '2026-12-01T02:15:00Z',
    });
    expect(enlace).toBe(
      'https://wa.me/51999111222?text=' +
        encodeURIComponent(
          'Hola, Elegant. Le escribo por mi cita BT-42 del 30/11/2026 a las 21:15.',
        ),
    );
  });
  it.each([null, undefined, ''])('no produce enlace sin número (%s)', (numero) => {
    expect(enlaceWhatsApp(numero, 'Elegant')).toBeNull();
  });
  it.each(['899111222', '99911122', '9991112222', '+51999111222', '999abc222', ' 999111222'])(
    'rechaza el número inválido %s',
    (numero) => {
      expect(enlaceWhatsApp(numero, 'Elegant')).toBeNull();
    },
  );
  it('no deja botón sin contacto y presenta un enlace seguro cuando el servidor lo informa', () => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    prepararNegocio('CLIENTE');
    const f = TestBed.createComponent(ContactoWhatsApp);
    f.detectChanges();
    expect(f.nativeElement.querySelector('a')).toBeNull();
    TestBed.inject(NegocioActual).cargar().subscribe();
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/n/prueba/sesion').flush(null);
    http
      .expectOne('/api/n/prueba/negocio')
      .flush({ nombre: 'Elegant', whatsappPublico: '999111222' });
    f.detectChanges();
    const enlace = f.nativeElement.querySelector('a') as HTMLAnchorElement;
    expect(enlace.textContent).toContain('Escribir por WhatsApp');
    expect(enlace.querySelector('.sr-only')?.textContent).toBe('(se abre en otra pestaña)');
    expect(enlace.querySelector('svg')?.getAttribute('aria-hidden')).toBe('true');
    expect(enlace.target).toBe('_blank');
    expect(enlace.rel).toBe('noopener noreferrer');
    expect(enlace.href).toBe(enlaceWhatsApp('999111222', 'Elegant'));
    http.verify();
  });
});
