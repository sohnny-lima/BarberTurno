import { TestBed } from '@angular/core/testing';
import { Telon, TelonService } from './telon';

describe('Telón', () => {
  const original = window.matchMedia;
  function reducirMovimiento(reducir: boolean) {
    window.matchMedia = vi.fn().mockReturnValue({ matches: reducir });
  }
  afterEach(() => {
    window.matchMedia = original;
  });
  function preparar() {
    const fixture = TestBed.createComponent(Telon);
    return { fixture, servicio: TestBed.inject(TelonService), raiz: fixture.nativeElement };
  }

  it('se muestra oculto para lectores de pantalla y se retira al terminar', () => {
    reducirMovimiento(false);
    const { fixture, servicio, raiz } = preparar();
    servicio.mostrar('¡Cita reservada!', true);
    fixture.detectChanges();
    const telon = raiz.querySelector('.telon') as HTMLElement;
    expect(telon.textContent).toContain('¡Cita reservada!');
    expect(telon.getAttribute('aria-hidden')).toBe('true');
    expect(telon.querySelector('svg')).not.toBeNull();
    telon.querySelector('p')!.dispatchEvent(new Event('animationend', { bubbles: true }));
    fixture.detectChanges();
    expect(raiz.querySelector('.telon')).not.toBeNull();
    telon.dispatchEvent(new Event('animationend'));
    fixture.detectChanges();
    expect(raiz.querySelector('.telon')).toBeNull();
  });

  it('una escena nueva sustituye a la anterior y no la retira el final de aquella', () => {
    reducirMovimiento(false);
    const { fixture, servicio, raiz } = preparar();
    servicio.mostrar('Primera');
    const primera = servicio.escena()!.id;
    servicio.mostrar('Segunda');
    servicio.terminar(primera);
    fixture.detectChanges();
    expect(raiz.querySelectorAll('.telon')).toHaveLength(1);
    expect(raiz.textContent).toContain('Segunda');
  });

  it('no aparece si la persona pide reducir el movimiento', () => {
    reducirMovimiento(true);
    const { fixture, servicio, raiz } = preparar();
    servicio.mostrar('¡Vamos con Ficticio!');
    fixture.detectChanges();
    expect(raiz.querySelector('.telon')).toBeNull();
  });
});
