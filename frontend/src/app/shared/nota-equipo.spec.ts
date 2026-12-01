import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { prepararNegocio } from '../core/negocio/negocio-prueba';
import { NegocioActual } from '../core/negocio/negocio-actual';
import { NotaEquipo } from './nota-equipo';

describe('Editor de preferencias del equipo', () => {
  let http: HttpTestingController;
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    prepararNegocio('ADMIN');
  });
  afterEach(() => http.verify());
  function crear(origen: 'ficha' | 'reserva' = 'ficha') {
    const f = TestBed.createComponent(NotaEquipo);
    f.componentRef.setInput('datos', { notaEquipo: 'Prefiere tijera', puedeAnotar: true });
    f.componentRef.setInput('id', 7);
    f.componentRef.setInput('origen', origen);
    f.detectChanges();
    return f;
  }
  it.each(['ficha', 'reserva'] as const)(
    'guarda desde %s, informa privacidad, contador y carga',
    (origen) => {
      const f = crear(origen);
      expect(f.nativeElement.textContent).toContain(
        'Solo la ve el equipo de Barbería ficticia. Anote preferencias de servicio; no registre datos de salud ni otros datos sensibles.',
      );
      expect(f.nativeElement.textContent).toContain('15/500');
      const emitida = vi.fn();
      f.componentInstance.guardada.subscribe(emitida);
      f.componentInstance.formulario.controls.texto.setValue('Sin productos');
      f.componentInstance.guardar();
      f.componentInstance.guardar();
      f.detectChanges();
      expect(f.nativeElement.querySelector('button[type=submit]').disabled).toBe(true);
      const ruta =
        origen === 'ficha'
          ? '/api/n/prueba/clientes/7/nota'
          : '/api/n/prueba/reservas/7/nota-cliente';
      const r = http.expectOne(ruta);
      expect(r.request.method).toBe('PUT');
      expect(r.request.body).toEqual({ texto: 'Sin productos' });
      const respuesta = {
        id: 7,
        nombre: 'Ficticio',
        activo: true,
        telefono: null,
        notaEquipo: 'Sin productos',
        puedeAnotar: true,
      };
      r.flush(respuesta);
      expect(emitida).toHaveBeenCalledWith(respuesta);
      f.componentRef.setInput('datos', respuesta);
      f.detectChanges();
      expect(f.componentInstance.guardado()).toBe(true);
      expect(f.nativeElement.textContent).toContain('Nota guardada.');
      f.componentInstance.formulario.controls.texto.setValue('Borrador');
      f.componentInstance.cancelar();
      expect(f.componentInstance.formulario.controls.texto.value).toBe('Sin productos');
    },
  );
  it('rechaza exceso, conserva borrador con error y permite borrar con texto vacío', () => {
    const f = crear();
    f.componentInstance.formulario.controls.texto.setValue('x'.repeat(501));
    f.componentInstance.guardar();
    http.expectNone('/api/n/prueba/clientes/7/nota');
    f.componentInstance.formulario.controls.texto.setValue('');
    f.componentInstance.guardar();
    http
      .expectOne('/api/n/prueba/clientes/7/nota')
      .flush({ detail: 'No se pudo guardar.' }, { status: 409, statusText: 'Conflict' });
    f.detectChanges();
    expect(f.nativeElement.querySelector('[role=alert]').textContent).toBe('No se pudo guardar.');
    expect(f.componentInstance.formulario.controls.texto.value).toBe('');
  });
  it('solo lectura conserva nota y aviso sin formulario', () => {
    TestBed.inject(NegocioActual).marcarSuspendido();
    const f = crear();
    expect(f.nativeElement.querySelector('textarea')).toBeNull();
    expect(f.nativeElement.textContent).toContain('Prefiere tijera');
    f.componentInstance.guardar();
    http.expectNone('/api/n/prueba/clientes/7/nota');
  });
  it('cambiar de ficha cancela la escritura en vuelo', () => {
    const f = crear();
    f.componentInstance.guardar();
    const r = http.expectOne('/api/n/prueba/clientes/7/nota');
    f.componentRef.setInput('id', 8);
    f.componentRef.setInput('datos', { notaEquipo: 'Otra', puedeAnotar: true });
    f.detectChanges();
    expect(r.cancelled).toBe(true);
    expect(f.componentInstance.formulario.controls.texto.value).toBe('Otra');
  });
  it('guardar en la cita A y seleccionar la B retira el mensaje de éxito', () => {
    const f = crear('reserva');
    f.componentInstance.guardar();
    http.expectOne('/api/n/prueba/reservas/7/nota-cliente').flush({ id: 7 });
    f.detectChanges();
    expect(f.nativeElement.textContent).toContain('Nota guardada.');
    f.componentRef.setInput('id', 8);
    f.componentRef.setInput('datos', { notaEquipo: 'Otra', puedeAnotar: true });
    f.detectChanges();
    expect(f.nativeElement.textContent).not.toContain('Nota guardada.');
  });
  it('cambiar solo los datos del mismo recurso no cancela la petición', () => {
    const f = crear();
    f.componentInstance.guardar();
    const r = http.expectOne('/api/n/prueba/clientes/7/nota');
    f.componentRef.setInput('datos', { notaEquipo: 'Sincronizada', puedeAnotar: true });
    f.detectChanges();
    expect(r.cancelled).toBe(false);
    expect(f.componentInstance.formulario.controls.texto.value).toBe('Sincronizada');
    r.flush({ id: 7 });
  });
  it('cambiar el origen con el mismo id cancela y limpia el estado', () => {
    const f = crear();
    f.componentInstance.guardar();
    const r = http.expectOne('/api/n/prueba/clientes/7/nota');
    f.componentInstance.error.set('Error anterior');
    f.componentRef.setInput('origen', 'reserva');
    f.detectChanges();
    expect(r.cancelled).toBe(true);
    expect(f.componentInstance.error()).toBe('');
    expect(f.componentInstance.guardado()).toBe(false);
  });
});
