import { AYUDA_TEXTOS, PantallaAyuda, textoAyuda } from './ayuda-textos';

describe('Catálogo de ayuda por pantalla y rol', () => {
  it('contiene de dos a cuatro indicaciones y no anuncia funciones fuera del alcance', () => {
    const prohibido =
      /\bGoogle\b|\bcorreo\b|pag[oa]s? en línea|\bcobro|\bcaja\b|comisi|inventario|recordatorio|\bIA\b|inteligencia artificial|próximamente|automátic|autom[aá]tic/iu;
    for (const [pantalla, variantes] of Object.entries(AYUDA_TEXTOS)) {
      for (const [rol, texto] of Object.entries(variantes)) {
        expect(texto.puntos.length, `${pantalla}/${rol}`).toBeGreaterThanOrEqual(2);
        expect(texto.puntos.length, `${pantalla}/${rol}`).toBeLessThanOrEqual(4);
        expect(JSON.stringify(texto), `${pantalla}/${rol}`).not.toMatch(prohibido);
      }
    }
  });
  it('no ofrece instrucciones de gestión al cliente o al barbero', () => {
    for (const pantalla of [
      'clientes',
      'equipo',
      'configuracion',
      'plataforma',
    ] as PantallaAyuda[]) {
      expect(textoAyuda(pantalla, 'CLIENTE')).toBeNull();
      expect(textoAyuda(pantalla, 'BARBERO')).toBeNull();
    }
    expect(textoAyuda('configuracion', 'ENCARGADO')).toBeNull();
    expect(textoAyuda('agenda', 'BARBERO')?.enlace).toBeUndefined();
    expect(textoAyuda('suscripcion', 'ENCARGADO')?.puntos.join(' ')).not.toContain('No renovar');
  });
  it('al visitante de una invitación le indica Ingresar o Crear cuenta, no Aceptar', () => {
    const visitante = textoAyuda('invitacion', 'VISITANTE')!.puntos.join(' ');
    expect(visitante).toContain('Crear cuenta');
    expect(visitante).not.toContain('Aceptar invitación');
  });
});
