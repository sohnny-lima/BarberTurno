import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { prepararNegocio } from '../core/negocio/negocio-prueba';
import { iniciales } from './iniciales';
import { Retrato } from './retrato';

describe('Retrato del profesional', () => {
  const version = '0123456789abcdef';
  function preparar(foto?: string) {
    TestBed.configureTestingModule({
      imports: [Retrato],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    prepararNegocio();
    const fixture = TestBed.createComponent(Retrato);
    fixture.componentRef.setInput('barbero', { id: 2, nombre: 'Ficticio Uno Dos', foto });
    fixture.detectChanges();
    return fixture;
  }
  const raiz = (f: ReturnType<typeof preparar>) => f.nativeElement as HTMLElement;

  it('muestra la foto de la barbería actual con su versión y sin anunciarla', () => {
    const f = preparar(version);
    const imagen = raiz(f).querySelector('img')!;
    expect(imagen.getAttribute('src')).toBe(`/api/n/prueba/barberos/2/foto?v=${version}`);
    expect(imagen.getAttribute('alt')).toBe('');
    expect(raiz(f).getAttribute('aria-hidden')).toBe('true');
    expect(raiz(f).classList).toContain('con-foto');
  });

  it('usa las iniciales si no hay foto o si no carga, y reintenta con otra versión', () => {
    const f = preparar();
    expect(raiz(f).textContent?.trim()).toBe('FU');
    expect(raiz(f).querySelector('img')).toBeNull();
    f.componentRef.setInput('barbero', { id: 2, nombre: 'Ficticio Uno', foto: version });
    f.detectChanges();
    raiz(f).querySelector('img')!.dispatchEvent(new Event('error'));
    f.detectChanges();
    expect(raiz(f).textContent?.trim()).toBe('FU');
    expect(raiz(f).classList).not.toContain('con-foto');
    f.componentRef.setInput('barbero', { id: 2, nombre: 'Ficticio Uno', foto: 'fedcba9876543210' });
    f.detectChanges();
    expect(raiz(f).querySelector('img')).not.toBeNull();
  });

  it('forma las iniciales con espacios sobrantes y letras no latinas', () => {
    expect(iniciales('  ána   maría lópez ')).toBe('ÁM');
    expect(iniciales('𝒜na')).toBe('𝒜');
    expect(iniciales('')).toBe('');
  });
});
