import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { EstadoContenido } from './estado-contenido';

@Component({
  imports: [EstadoContenido],
  template: `<app-estado-contenido
    [tipo]="tipo()"
    [titulo]="titulo()"
    [texto]="texto()"
    [reintento]="reintento()"
    (reintentar)="reintentos = reintentos + 1"
  >
    @if (mostrarAccion()) {
      <button type="button" class="accion-proyectada">Acción</button>
    }
  </app-estado-contenido>`,
})
class AnfitrionPrueba {
  readonly tipo = signal<'carga' | 'error' | 'vacio' | 'aviso'>('vacio');
  readonly titulo = signal('');
  readonly texto = signal('Explicación del estado.');
  readonly reintento = signal('');
  readonly mostrarAccion = signal(false);
  reintentos = 0;
}

describe('EstadoContenido', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [AnfitrionPrueba],
    });
  });

  it('conserva el marcado original cuando no se proporciona título', () => {
    const fixture = TestBed.createComponent(AnfitrionPrueba);
    fixture.detectChanges();

    const contenedor = (fixture.nativeElement as HTMLElement).querySelector('.vacio');
    expect(contenedor).not.toBeNull();
    expect(contenedor?.getAttribute('role')).toBe('status');
    expect(contenedor?.querySelector('.titulo')).toBeNull();
    const parrafos = contenedor?.querySelectorAll('p') ?? [];
    expect(parrafos).toHaveLength(1);
    expect(parrafos[0].textContent).toBe('Explicación del estado.');
  });

  it('muestra el título destacado encima del texto en vacio y aviso sin usar encabezados h*', () => {
    const fixture = TestBed.createComponent(AnfitrionPrueba);
    fixture.componentInstance.titulo.set('Aún no hay elementos');
    fixture.componentInstance.mostrarAccion.set(true);
    fixture.detectChanges();

    const raiz = fixture.nativeElement as HTMLElement;
    const vacio = raiz.querySelector('.vacio');
    expect(vacio?.getAttribute('role')).toBe('status');
    expect(vacio?.querySelectorAll('h1, h2, h3, h4, h5, h6')).toHaveLength(0);

    const parrafos = vacio?.querySelectorAll('p') ?? [];
    expect(parrafos).toHaveLength(2);
    expect(parrafos[0].classList.contains('titulo')).toBe(true);
    expect(parrafos[0].textContent).toBe('Aún no hay elementos');
    expect(parrafos[1].textContent).toBe('Explicación del estado.');
    expect(vacio?.querySelector('.accion-proyectada')?.textContent).toBe('Acción');

    fixture.componentInstance.tipo.set('aviso');
    fixture.componentInstance.titulo.set('Atención requerida');
    fixture.detectChanges();

    const aviso = raiz.querySelector('.aviso');
    expect(aviso?.getAttribute('role')).toBe('status');
    expect(aviso?.querySelector('.titulo')?.textContent).toBe('Atención requerida');

    fixture.componentInstance.tipo.set('error');
    fixture.componentInstance.reintento.set('Reintentar');
    fixture.detectChanges();

    const error = raiz.querySelector('.error');
    expect(error?.getAttribute('role')).toBe('alert');
    expect(error?.querySelector('.titulo')).toBeNull();
    error?.querySelector('button')?.click();
    expect(fixture.componentInstance.reintentos).toBe(1);
  });
});
