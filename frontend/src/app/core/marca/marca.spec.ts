import { TestBed } from '@angular/core/testing';
import { MARCA } from './marca';
import { MarcaProvisional } from './marca-provisional';

describe('MARCA y MarcaProvisional', () => {
  it('MARCA_configuracionCentral_defineTurnofinoProvisionalSinCanalesInventados', () => {
    expect(MARCA.nombre).toBe('Turnofino');
    expect(MARCA.nombreCorto).toBe('Turnofino');
    expect(MARCA.provisional).toBe(true);
    expect(MARCA.eslogan).toBe('Reservas y turnos para barberías');
    expect(MARCA.descripcion.length).toBeGreaterThan(10);
    expect(MARCA.correoContacto).toBeNull();
    expect(MARCA.whatsappContacto).toBeNull();
  });

  it('MarcaProvisional_cuandoProvisionalEsTrue_muestraEtiquetaDelSistemaA', () => {
    TestBed.configureTestingModule({
      imports: [MarcaProvisional],
    });
    const fixture = TestBed.createComponent(MarcaProvisional);
    fixture.detectChanges();

    const etiqueta = fixture.nativeElement.querySelector('.marca-provisional') as HTMLElement | null;
    expect(etiqueta).not.toBeNull();
    expect(etiqueta?.classList.contains('etiqueta')).toBe(true);
    expect(etiqueta?.textContent?.trim()).toBe('Nombre provisional');
  });

  it('MarcaProvisional_cuandoProvisionalEsFalse_noRenderizaEtiqueta', () => {
    TestBed.configureTestingModule({
      imports: [MarcaProvisional],
    });
    const fixture = TestBed.createComponent(MarcaProvisional);
    fixture.componentRef.setInput('provisional', false);
    fixture.detectChanges();

    const etiqueta = fixture.nativeElement.querySelector('.marca-provisional');
    expect(etiqueta).toBeNull();
    expect(fixture.nativeElement.textContent?.trim()).toBe('');
  });
});
