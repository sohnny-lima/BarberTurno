import { TestBed } from '@angular/core/testing';
import { MARCA } from './marca';
import { MarcaProvisional } from './marca-provisional';

describe('MARCA y MarcaProvisional', () => {
  it('MARCA_configuracionCentral_defineBarberIADefinitivaSinCanalesInventados', () => {
    expect(MARCA.nombre).toBe('BarberIA');
    expect(MARCA.nombreCorto).toBe('BarberIA');
    expect(MARCA.provisional).toBe(false);
    expect(MARCA.eslogan).toBe('Tu barbería, en orden.');
    expect(MARCA.texto).toBe(
      'Organice su agenda, administre su equipo y permita que sus clientes reserven en línea.',
    );
    expect(MARCA.titular).toBe('Más citas. Menos desorden.');
    expect(MARCA.descripcion.length).toBeGreaterThan(10);
    expect(MARCA.correoContacto).toBeNull();
    expect(MARCA.whatsappContacto).toBeNull();
  });

  it('MarcaProvisional_cuandoProvisionalEsTrue_muestraEtiquetaDelSistemaA', () => {
    TestBed.configureTestingModule({
      imports: [MarcaProvisional],
    });
    const fixture = TestBed.createComponent(MarcaProvisional);
    fixture.componentRef.setInput('provisional', true);
    fixture.detectChanges();

    const etiqueta = fixture.nativeElement.querySelector(
      '.marca-provisional',
    ) as HTMLElement | null;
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
