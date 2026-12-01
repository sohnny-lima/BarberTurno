/// <reference types="node" />

import { TestBed } from '@angular/core/testing';
import { readdirSync, readFileSync } from 'node:fs';
import { join } from 'node:path';
import { cwd } from 'node:process';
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

  it('textos_marcaYPlantillasComerciales_noContienenVariantesRetiradas', () => {
    const directorio = join(cwd(), 'src/app/features/comercial');
    const plantillas = readdirSync(directorio, { recursive: true, encoding: 'utf8' })
      .filter((archivo) => archivo.endsWith('.html'))
      .map((archivo) => readFileSync(join(directorio, archivo), 'utf8'));

    expect(plantillas.length).toBeGreaterThan(0);
    for (const texto of [JSON.stringify(MARCA), ...plantillas]) {
      expect(texto).not.toMatch(/Organiza tu|Su barbería, en orden|tus clientes/i);
    }
  });

  it('texto_marcaCoincideConLaDescripcionOpenGraphDelDocumento', () => {
    const html = readFileSync(join(cwd(), 'src/index.html'), 'utf8');
    const documento = new DOMParser().parseFromString(html, 'text/html');

    expect(
      documento.querySelector('meta[property="og:description"]')?.getAttribute('content'),
    ).toBe(MARCA.texto);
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
