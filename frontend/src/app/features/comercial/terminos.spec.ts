import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Terminos } from './terminos';

describe('Terminos', () => {
  it('renderizar_borradorDeTerminos_muestraAvisoLegalCicloDeSuscripcionSinContactoInventado', () => {
    TestBed.configureTestingModule({
      imports: [Terminos],
      providers: [provideRouter([])],
    });
    const fixture = TestBed.createComponent(Terminos);
    fixture.detectChanges();

    const elemento = fixture.nativeElement as HTMLElement;
    expect(elemento.querySelectorAll('h1')).toHaveLength(1);
    expect(elemento.querySelector('h1')?.textContent?.trim()).toBe('Términos del servicio');

    const aviso = elemento.querySelector('[role="status"]');
    expect(aviso?.textContent?.trim()).toBe('Borrador pendiente de revisión legal');

    const texto = elemento.textContent ?? '';
    expect(texto).toContain('7 días');
    expect(texto).toContain('sin ingresar tarjeta');
    expect(texto).toContain('cobro mensual manual');
    expect(texto).toContain('no desea renovar');
    expect(texto).toContain('solo lectura');
    expect(texto).toContain('No se realizan reembolsos por periodos parciales');
    expect(texto).toContain('Excel');
    expect(texto).toContain('Pronto publicaremos nuestros canales de atención');

    expect(elemento.querySelector('a[href="/para-barberias"]')).not.toBeNull();
    // El alta solo se ofrece desde /para-barberias, que consulta si el registro está abierto.
    expect(elemento.querySelector('a[href="/registro-negocio"]')).toBeNull();
    expect(elemento.querySelector('a[href="/privacidad"]')).not.toBeNull();
  });
});
